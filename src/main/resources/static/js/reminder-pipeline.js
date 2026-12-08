(() => {
    const panel = document.querySelector('#reminder-pipeline');
    const monitor = document.querySelector('#monitor-results');
    const map = panel.querySelector('.pipeline-map');
    let edges = [];
    const nodes = new Map();
    const canvas = map.querySelector('canvas');
    const state = panel.querySelector('[data-pipeline-state]');
    const log = panel.querySelector('[data-pipeline-log]');
    const inspector = panel.querySelector('[data-inspector]');
    let selected = 'scan';
    const logSection = log.closest('[data-pipeline-url]');
    const newer = logSection.querySelector('[data-newer]');
    const older = logSection.querySelector('[data-older]');
    const logStatus = logSection.querySelector('[data-log-status]');
    const clock = new Intl.DateTimeFormat('en-GB', {timeZone:'Asia/Phnom_Penh', dateStyle:'medium', timeStyle:'medium'});
    let page = 0, plate = '', request;

    function draw() {
        if (!panel.open || !map.clientWidth) return;
        const bounds = map.getBoundingClientRect();
        const scale = window.devicePixelRatio || 1;
        canvas.width = Math.round(bounds.width * scale);
        canvas.height = Math.round(bounds.height * scale);
        const ctx = canvas.getContext('2d');
        if (!ctx) return;
        ctx.scale(scale, scale);
        ctx.setLineDash([5, 4]);
        ctx.lineWidth = 2;
        for (const [from, to] of edges) {
            const a = nodes.get(from).getBoundingClientRect();
            const b = nodes.get(to).getBoundingClientRect();
            const x = a.right - bounds.left, y = a.top + a.height / 2 - bounds.top;
            const end = b.left - bounds.left, bottom = b.top + b.height / 2 - bounds.top;
            const middle = (x + end) / 2;
            ctx.strokeStyle = to === 'blocked' ? '#efa586' : '#71d6c9';
            ctx.beginPath();
            ctx.moveTo(x, y);
            ctx.bezierCurveTo(middle, y, middle, bottom, end, bottom);
            ctx.stroke();
        }
    }

    function element(tag, label, className) {
        const node = document.createElement(tag);
        node.textContent = label;
        if (className) node.className = className;
        return node;
    }

    function badge(label) {
        const node = element('span', label, 'pipeline-badge');
        node.dataset.state = label.toLowerCase();
        return node;
    }

    function inspectorRow(row) {
        const {plate, driver, type, color, group} = row.dataset;
        const li = document.createElement('li');
        const line = element('div', '', 'pipeline-row');
        const truck = element('button', plate, 'pipeline-truck');
        truck.type = 'button';
        truck.dataset.logPlate = plate;
        truck.title = 'View timeline for ' + plate;
        line.append(truck, element('span', type), badge(color === 'RED' ? 'Overdue' : 'Due soon'));
        const info = row.querySelector(group === 'blocked' ? 'p' : 'time')?.textContent;
        li.append(line, element('p', [driver, info].filter(Boolean).join(' · ')));
        return li;
    }

    function render() {
        if (!panel.open) return;
        const rows = [...monitor.querySelectorAll('article[data-group]:not([hidden])')];
        const ready = rows.filter(row => row.dataset.group === 'scheduled');
        const held = rows.filter(row => row.dataset.group === 'blocked');
        const stages = [];
        edges = [];
        function stage(id, title, caption, icon, column, row, items) {
            stages.push({id, title, caption, icon, column, row, items});
        }
        stage('scan', 'Schedule trigger', new Set(rows.map(r => r.dataset.plate)).size + ' matching trucks',
            'clock', 1, 1, rows);

        const types = [...new Set(rows.map(r => r.dataset.type))].sort();
        types.forEach((type, index) => {
            const items = rows.filter(r => r.dataset.type === type);
            stage(type, type, items.length + ' maintenance alerts', 'wrench', 2, index + 1, items);
            edges.push(['scan', type], [type, 'lookup']);
        });

        if (rows.length) {
            stage('lookup', 'Driver assignment', ready.length + ' eligible · ' + held.length + ' blocked',
                'id-card', 3, 1, rows);
        }
        const slots = new Map();
        for (const row of ready) {
            const slot = row.querySelector('[data-slot]').dataset.slot;
            if (!slots.has(slot)) slots.set(slot, []);
            slots.get(slot).push(row);
        }
        [...slots.keys()].sort().forEach((slot, index) => {
            const items = slots.get(slot);
            stage(slot, items[0].querySelector('time').textContent, items.length + ' upcoming',
                'calendar-alt', 4, index + 1, items);
            edges.push(['lookup', slot], [slot, 'dispatch']);
        });
        if (held.length) {
            stage('blocked', 'Blocked reminders', held.length + ' on hold', 'ban', 4, slots.size + 1, held);
            edges.push(['lookup', 'blocked']);
        }
        if (ready.length) {
            stage('dispatch', 'Telegram delivery', ready.length + ' scheduled', 'paper-plane', 5, 1, ready);
        }

        const active = stages.find(s => s.id === selected) || stages[0];
        selected = active.id;
        for (const [id, button] of nodes) {
            if (!stages.some(s => s.id === id)) {
                button.remove();
                nodes.delete(id);
            }
        }
        for (const s of stages) {
            let button = nodes.get(s.id);
            if (!button) {
                button = element('button', '');
                button.type = 'button';
                button.dataset.stage = s.id;
                const icon = element('i', '', 'fas fa-' + s.icon);
                icon.setAttribute('aria-hidden', 'true');
                button.append(icon, element('strong', s.title), element('span', ''));
                map.append(button);
                nodes.set(s.id, button);
            }
            button.style.gridColumn = s.column;
            button.style.gridRow = s.row;
            button.querySelector('span').textContent = s.caption;
            button.setAttribute('aria-pressed', String(s === active));
        }
        panel.querySelector('[data-inspector-title]').textContent = active.title;
        const items = active.items;
        inspector.replaceChildren(...(items.length ? items.map(inspectorRow) : [element('li', 'No matching reminders')]));
        draw();
    }

    async function loadLog() {
        if (!panel.open) return;
        request?.abort();
        const current = new AbortController();
        request = current;
        const url = new URL(logSection.dataset.pipelineUrl, location.href);
        url.searchParams.set('plate', plate);
        url.searchParams.set('page', page);
        try {
            const response = await fetch(url, {signal:current.signal, cache:'no-store', headers:{Accept:'application/json'}});
            if (!response.ok || response.redirected) throw new Error();
            const data = await response.json();
            if (current.signal.aborted) return;
            const expanded = new Set([...log.querySelectorAll('details[open]')].map(el => el.dataset.key));
            const offset = log.scrollTop;
            log.replaceChildren(...data.events.map(event => {
                const li = document.createElement('li');
                const details = document.createElement('details');
                details.dataset.key = JSON.stringify([event.occurredAt, event.plate, event.maintenance, event.stage, event.detail]);
                details.open = expanded.has(details.dataset.key);
                const summary = document.createElement('summary');
                const time = element('time', clock.format(new Date(event.occurredAt)));
                time.dateTime = event.occurredAt;
                summary.append(element('strong', event.plate), element('span', event.maintenance), badge(event.stage), time);
                const detail = document.createElement('p');
                detail.textContent = event.detail;
                details.append(summary, detail);
                li.append(details);
                return li;
            }));
            log.scrollTop = offset;
            logStatus.textContent = data.events.length ? '' : 'No saved events for this selection.';
            newer.disabled = page === 0;
            older.disabled = !data.more;
            logSection.querySelector('[data-log-page]').textContent = 'Page ' + (page + 1);
        } catch (error) {
            if (!current.signal.aborted) logStatus.textContent = 'Could not load the saved log. Refresh to retry.';
        }
    }
    inspector.addEventListener('click', event => {
        const truck = event.target.closest('[data-log-plate]');
        if (!truck) return;
        const form = logSection.querySelector('form');
        form.elements.plate.value = truck.dataset.logPlate;
        form.requestSubmit();
    });
    panel.querySelector('[data-refresh-workflow]').addEventListener('click', () => {
        document.getElementById('monitor-refresh').click();
        if (page > 0) loadLog();
    });
    logSection.querySelector('form').addEventListener('submit', event => {
        event.preventDefault();
        plate = event.currentTarget.elements.plate.value.trim();
        page = 0;
        loadLog();
    });
    newer.addEventListener('click', () => { if (page > 0) page--; loadLog(); });
    older.addEventListener('click', () => { page++; loadLog(); });
    monitor.addEventListener('monitor-updated', () => {
        state.textContent = 'Monitor checked ' + monitor.querySelector('[data-checked]').textContent + ' · Phnom Penh';
        if (page === 0) loadLog();
    });
    monitor.addEventListener('monitor-unavailable', () => {
        state.textContent = 'Refresh failed · awaiting next monitor check';
        if (page === 0) loadLog();
    });
    monitor.addEventListener('monitor-filtered', render);
    map.addEventListener('click', event => {
        const button = event.target.closest('[data-stage]');
        if (button) { selected = button.dataset.stage; render(); }
    });
    panel.addEventListener('toggle', () => { render(); if (panel.open) loadLog(); else request?.abort(); });
    new ResizeObserver(draw).observe(map);
})();
