(() => {
    const directory = document.querySelector('#drivers');
    const viewport = directory.querySelector('#driver-viewport');
    const table = directory.querySelector('table');
    const skeleton = directory.querySelector('#driver-skeleton');
    const pages = directory.querySelector('nav');
    const status = directory.querySelector('[role=status]');
    const refresh = directory.querySelector('#driver-refresh');
    const filters = directory.querySelector('#driver-filters');
    const controls = [...filters.querySelectorAll('[name]')];
    const eligibility = filters.querySelector('[name=eligibility]');
    const size = 20;
    let drivers = [];
    let request;
    let timer;
    let placeholderUntil = 0;

    function renderPage(requested) {
        const matches = drivers.filter(driver => !eligibility.value ||
            eligibility.value === (driver.warning ? 'ineligible' : 'eligible'));
        const total = Math.ceil(matches.length / size);
        const page = Math.max(1, Math.min(total, requested));
        const offset = (page - 1) * size;
        const visible = matches.slice(offset, offset + size);
        table.tBodies[0].replaceChildren();
        const profileUrl = document.querySelector('#directory-profile-url')?.value;
        visible.forEach(driver => {
            const numbers = driver.phoneNumbers.length ? driver.phoneNumbers : [null];
            numbers.forEach((phone, index) => {
                const row = table.tBodies[0].insertRow();
                function groupedCell(text) {
                    const cell = row.insertCell();
                    cell.rowSpan = numbers.length;
                    cell.textContent = text || '—';
                    return cell;
                }
                if (index === 0) {
                    for (const value of [driver.employee, driver.name, driver.status, driver.plate]) groupedCell(value);
                }
                row.insertCell().textContent = phone || '—';
                const registration = document.createElement('span');
                registration.className = 'registration-status';
                const canCheck = phone && !driver.warning && profileUrl;
                registration.textContent = canCheck ? 'Unchecked' : '—';
                row.insertCell().append(registration);
                const profileCell = row.insertCell();
                if (canCheck) {
                    const account = document.createElement('span');
                    account.className = 'assignment-profile';
                    const button = document.createElement('button');
                    button.type = 'button';
                    button.textContent = 'Check profile';
                    Object.assign(button.dataset, {driverProfile: profileUrl, plate: driver.plate, driverId: driver.driverId, phone});
                    profileCell.append(account, button);
                } else {
                    profileCell.textContent = '—';
                }
                if (index === 0) {
                    groupedCell(driver.warning ? '—' : driver.preferredPhone ? 'Try ' + driver.preferredPhone + ' first' : 'All registered phones');
                    const badge = document.createElement('span');
                    badge.className = driver.warning ? 'driver-warning' : 'driver-eligible';
                    badge.textContent = driver.warning || 'Eligible';
                    const cell = row.insertCell();
                    cell.rowSpan = numbers.length;
                    cell.append(badge);
                }
            });
        });
        observeAssignmentPhones(table);
        status.textContent = total ? `Showing ${offset + 1}–${offset + visible.length} of ${matches.length} drivers`
            : controls.some(input => input.value) ? 'No drivers match these filters.' : 'No drivers in the HR directory.';
        pages.replaceChildren();
        if (total <= 1) return;
        const first = Math.floor((page - 1) / 10) * 10 + 1;
        const last = Math.min(first + 9, total);
        function link(number, label, description) {
            const anchor = document.createElement('a');
            const url = new URL(location.href);
            url.searchParams.set('page', number);
            anchor.href = url.href;
            anchor.textContent = label;
            anchor.setAttribute('aria-label', description);
            if (number === page && label === String(number)) anchor.setAttribute('aria-current', 'page');
            pages.append(anchor);
        }
        if (page > 1) link(page - 1, '‹', 'Previous page');
        if (first > 1) {
            link(1, '1', 'Page 1');
            pages.append(' … ');
        }
        for (let number = first; number <= last; number++) link(number, String(number), 'Page ' + number);
        if (last < total) {
            if (last + 1 < total) pages.append(' … ');
            link(total, String(total), 'Page ' + total);
        }
        if (page < total) link(page + 1, '›', 'Next page');
    }

    function renderFromUrl() {
        const params = new URL(location.href).searchParams;
        const value = Number(params.get('page'));
        const left = viewport.scrollLeft;
        const top = viewport.scrollTop;
        const pageLeft = window.scrollX;
        const pageTop = window.scrollY;
        renderPage(Number.isSafeInteger(value) ? value : 1);
        viewport.scrollTo({left, top, behavior: 'instant'});
        window.scrollTo({left: pageLeft, top: pageTop, behavior: 'instant'});
    }

    function applyFilters() {
        const url = new URL(location.href);
        for (const key of ['page', 'q', 'employment']) url.searchParams.delete(key);
        for (const input of controls) {
            if (input.value) url.searchParams.set(input.name, input.value);
            else url.searchParams.delete(input.name);
        }
        history.replaceState(null, '', url);
        clearTimeout(timer);
        request?.abort();
        pages.inert = true;
        timer = setTimeout(load, 300);
    }

    filters.addEventListener('input', applyFilters);
    filters.querySelector('button').addEventListener('click', () => {
        controls.forEach(input => { input.value = ''; });
        applyFilters();
        controls[0].focus();
    });

    function restoreFilters() {
        const params = new URL(location.href).searchParams;
        controls.forEach(input => { input.value = params.get(input.name) || ''; });
        if (!params.has('search')) controls[0].value = params.get('q') || '';
        if (!params.has('status')) filters.querySelector('[name=status]').value = params.get('employment') || '';
    }

    async function load() {
        clearTimeout(timer);
        request?.abort();
        const current = new AbortController();
        request = current;
        refresh.disabled = true;
        viewport.setAttribute('aria-busy', 'true');
        pages.inert = true;
        const showTimer = setTimeout(() => {
            if (current.signal.aborted || table.classList.contains('is-loading')) return;
            skeleton.hidden = table.tBodies[0].rows.length > 0;
            table.classList.add('is-loading');
            table.tBodies[0].inert = true;
            placeholderUntil = performance.now() + 300;
        }, 200);
        async function finishLoading() {
            clearTimeout(showTimer);
            const remaining = placeholderUntil - performance.now();
            if (!current.signal.aborted && remaining > 0) {
                await new Promise(resolve => setTimeout(resolve, Math.ceil(remaining)));
            }
        }
        status.textContent = 'Loading drivers…';
        try {
            const url = new URL(directory.dataset.url, location.href);
            controls.filter(input => input !== eligibility && input.value.trim()).forEach(input => url.searchParams.set(input.name, input.value.trim()));
            const response = await fetch(url, {signal: current.signal, headers: {Accept: 'application/json'}, cache: 'no-store'});
            if (response.redirected || response.status === 401) throw new Error('Sign in again to view drivers.');
            if (!response.ok) throw new Error('Could not load the HR directory. Please retry.');
            const rows = await response.json();
            await finishLoading();
            if (current.signal.aborted) return;
            drivers = rows;
            renderFromUrl();
            refresh.textContent = 'Refresh';
        } catch (error) {
            await finishLoading();
            if (current.signal.aborted) return;
            drivers = [];
            table.tBodies[0].replaceChildren();
            pages.replaceChildren();
            status.textContent = error.message;
            refresh.textContent = 'Retry';
        } finally {
            clearTimeout(showTimer);
            if (current.signal.aborted || request !== current) return;
            skeleton.hidden = true;
            table.classList.remove('is-loading');
            table.tBodies[0].inert = false;
            placeholderUntil = 0;
            pages.inert = false;
            refresh.disabled = false;
            viewport.setAttribute('aria-busy', 'false');
        }
    }

    pages.addEventListener('click', event => {
        const link = event.target.closest('a');
        if (!link || event.ctrlKey || event.metaKey || event.shiftKey || event.altKey) return;
        event.preventDefault();
        if (link.href !== location.href) history.pushState(null, '', link.href);
        renderFromUrl();
        pages.querySelector('[aria-current]')?.focus({preventScroll: true});
    });
    window.addEventListener('popstate', () => { restoreFilters(); load(); });
    refresh.addEventListener('click', load);
    restoreFilters();
    load();
})();
