const manualReminderForm = document.getElementById('manual-reminder');
manualReminderForm.addEventListener('submit', async event => {
    event.preventDefault();
    const button = manualReminderForm.querySelector('button');
    const result = document.getElementById('queue-result');
    if (button.disabled) return;
    button.disabled = true;
    button.textContent = 'Queuing…';
    result.textContent = '';
    try {
        const response = await fetch(manualReminderForm.action, {
            method: 'POST',
            headers: {'Accept': 'application/json', 'X-Requested-With': 'XMLHttpRequest'},
            body: new URLSearchParams(new FormData(manualReminderForm))
        });
        if (response.redirected || response.status === 403) {
            result.textContent = 'Refresh this page and check your sign-in before sending.';
            return;
        }
        if (!response.ok) {
            result.textContent = response.status === 503
                ? 'The driver directory is unavailable. Try again when the HR service is online.'
                : `Spring rejected the queue request (HTTP ${response.status}). Check the Spring application log.`;
            return;
        }
        const {queued, nextRequestId} = await response.json();
        if (!Number.isInteger(queued)) throw new Error();
        if (nextRequestId) manualReminderForm.elements.requestId.value = nextRequestId;
        result.textContent = queued === 0 ? 'No new due items to queue. Previously requested reminders are counted once, including removed jobs.'
            : `Queued ${queued} ${queued === 1 ? 'reminder' : 'reminders'}. Waiting for worker pickup. See Queue job control below.`;
    } catch {
        result.textContent = 'Could not confirm the request. Check the worker admin before sending again.';
    } finally {
        button.disabled = false;
        button.textContent = 'Send now';
    }
});

const count = document.getElementById('daily-count');
const slots = document.getElementById('daily-slots');
function renderDailySlots() {
    while (slots.children.length > Number(count.value)) slots.lastElementChild.remove();
    while (slots.children.length < Number(count.value)) {
        const label = document.createElement('label');
        label.textContent = `Reminder ${slots.children.length + 1} `;
        const input = document.createElement('input');
        input.type = 'time';
        input.name = 'dailyTime';
        input.required = true;
        input.className = 'border rounded p-2 dark:bg-gray-700';
        label.append(input);
        slots.append(label);
    }
}

const mode = document.getElementById('schedule-mode');
const dailyOptions = document.getElementById('daily-options');
mode.addEventListener('change', () => {
    dailyOptions.hidden = dailyOptions.disabled = mode.value === 'paused';
    if (!dailyOptions.disabled) renderDailySlots();
});
count.addEventListener('change', renderDailySlots);

const monitor = document.querySelector('[data-monitor-url]');
const monitorResults = document.getElementById('monitor-results');
const monitorRefresh = document.getElementById('monitor-refresh');
const monitorSearch = document.getElementById('monitor-search');
const monitorType = document.getElementById('monitor-type');
const monitorColor = document.getElementById('monitor-color');

function filterMonitor() {
    const fragment = monitorResults;
    if (!fragment.querySelector('[data-monitor-count]')) return;
    const query = monitorSearch.value.trim().toLowerCase();
    const plateQuery = query.replace(/[\s-]/g, '');
    const counts = {scheduled: 0, blocked: 0};
    const rows = fragment.querySelectorAll('[data-group]');
    for (const row of rows) {
        const {plate, driver, type, color, group} = row.dataset;
        const nameMatches = (driver || '').toLowerCase().includes(query);
        const plateMatches = plateQuery && (plate || '').toLowerCase().replace(/[\s-]/g, '').includes(plateQuery);
        row.hidden = !(nameMatches || plateMatches) || Boolean(monitorType.value && type !== monitorType.value)
            || Boolean(monitorColor.value && color !== monitorColor.value);
        if (!row.hidden) counts[group]++;
    }
    fragment.querySelector('[data-monitor-count]').textContent = counts.scheduled + ' scheduled · ' + counts.blocked + ' blocked';
    const scheduled = fragment.querySelector('[data-monitor-scheduled]');
    if (scheduled) scheduled.hidden = !counts.scheduled;
    fragment.querySelector('[data-blocked-count]').textContent = counts.blocked;
    fragment.querySelector('[data-blocked-empty]').hidden = counts.blocked > 0;
    fragment.querySelector('[data-monitor-no-match]').hidden = !rows.length || Boolean(counts.scheduled + counts.blocked);
    updateCountdowns();
    monitorResults.dispatchEvent(new Event('monitor-filtered'));
}

function updateCountdowns() {
    if (document.hidden) return;
    const now = Date.now();
    for (const label of monitorResults.querySelectorAll('[data-group]:not([hidden]) [data-slot]')) {
        const remaining = Math.ceil((Date.parse(label.dataset.slot) - now) / 1000);
        if (!Number.isFinite(remaining)) continue;
        const hours = Math.floor(remaining / 3600);
        const minutes = Math.floor(remaining % 3600 / 60);
        const seconds = remaining % 60;
        label.textContent = remaining > 0
            ? 'In ' + [hours, minutes, seconds].map(n => String(n).padStart(2, '0')).join(':')
            : 'Scheduled time reached';
    }
}
monitorSearch.addEventListener('input', filterMonitor);
const monitorSelects = [monitorType, monitorColor];
const enhancedFilters = window.jQuery?.fn.select2 ? window.jQuery(monitorSelects) : null;
if (enhancedFilters) {
    enhancedFilters.select2({width: '100%', minimumResultsForSearch: Infinity}).on('change', filterMonitor);
} else {
    monitorSelects.forEach(select => select.addEventListener('change', filterMonitor));
}
document.getElementById('monitor-clear').addEventListener('click', () => {
    monitorSearch.value = monitorType.value = monitorColor.value = '';
    enhancedFilters?.trigger('change.select2');
    filterMonitor();
    monitorSearch.focus();
});
setInterval(updateCountdowns, 1000);
document.addEventListener('visibilitychange', () => { if (!document.hidden) refreshMonitor(); });

async function refreshMonitor() {
    if (monitorRefresh.disabled) return;
    monitorRefresh.disabled = true;
    monitorResults.setAttribute('aria-busy', 'true');
    const status = document.getElementById('monitor-status');
    try {
        const response = await fetch(monitor.dataset.monitorUrl, {cache: 'no-store', headers: {'X-Requested-With':'XMLHttpRequest'}});
        if (!response.ok || response.redirected) throw new Error();
        const fragment = new DOMParser().parseFromString(await response.text(), 'text/html').querySelector('[data-truck-monitor]');
        if (!fragment) throw new Error();
        const positions = new Map();
        for (const list of monitorResults.querySelectorAll('.monitor-scroll')) {
            const part = list.closest('[data-monitor-part]').dataset.monitorPart;
            positions.set(part, {top: list.scrollTop, left: list.scrollLeft, behavior: 'instant'});
        }
        for (const part of fragment.querySelectorAll('[data-monitor-part]')) {
            const target = monitorResults.querySelector('[data-monitor-part="' + part.dataset.monitorPart + '"]');
            target.replaceChildren(...part.childNodes);
        }
        const checked = document.querySelector('#header [data-dashboard-checked]');
        if (checked) checked.textContent = checked.dataset.label + ' ' + monitorResults.querySelector('[data-checked]').textContent;
        filterMonitor();
        monitorResults.dispatchEvent(new Event('monitor-updated'));
        status.textContent = '';
        for (const list of monitorResults.querySelectorAll('.monitor-scroll')) {
            const position = positions.get(list.closest('[data-monitor-part]').dataset.monitorPart);
            if (position) list.scrollTo(position);
        }
    } catch {
        monitorResults.dispatchEvent(new Event('monitor-unavailable'));
        status.textContent = 'Could not refresh upcoming reminders. Check your session or HR connection and retry.';
    } finally {
        monitorResults.setAttribute('aria-busy', 'false');
        monitorRefresh.disabled = false;
    }
}
monitorRefresh.addEventListener('click', refreshMonitor);
setInterval(() => { if (!document.hidden) refreshMonitor(); }, 60000);
refreshMonitor();

document.querySelectorAll('form.preferred-phone').forEach(form => {
    const result = form.querySelector('[role="status"]');
    form.addEventListener('change', () => { result.textContent = 'Unsaved preference'; });
    form.addEventListener('submit', async event => {
        event.preventDefault();
        const button = form.querySelector('button');
        if (button.disabled) return;
        const fields = form.querySelector('fieldset');
        const body = new URLSearchParams(new FormData(form));
        button.disabled = fields.disabled = true;
        result.textContent = 'Saving…';
        try {
            const response = await fetch(form.action, {method: 'POST', body});
            if (response.status === 409) {
                result.textContent = 'The HR assignment or phone numbers changed. Refresh this page.';
            } else if (response.status === 204) {
                result.textContent = 'Preference saved.';
            } else {
                throw new Error();
            }
        } catch {
            result.textContent = 'Could not confirm the preference. Refresh to check.';
        } finally {
            button.disabled = fields.disabled = false;
        }
    });
});

const queuePanel = document.getElementById('queue-progress');
const queueSummary = document.getElementById('queue-summary');
const queueJobs = document.getElementById('queue-jobs');
const queueTime = new Intl.DateTimeFormat('en-GB', {timeZone:'Asia/Phnom_Penh', day:'2-digit', month:'short', hour:'2-digit', minute:'2-digit', second:'2-digit'});
let queueTimer, queueLoading = false, lastQueueRows, latestQueue;
let view = 'queued';
let lastFields = new Map();
function renderQueue() {
    if (!latestQueue) return;
    const {running, dryRun, pending, activeJob, jobs} = latestQueue;
    const history = jobs.filter(job => !['queued', 'removed'].includes(job.status));
    const visible = view === 'history' ? history : jobs.filter(job => job.status === view);
    const summary = [running ? 'Worker running' : 'Worker paused', dryRun ? 'Dry run' : 'Live delivery'].join(' · ');
    if (queueSummary.textContent !== summary) queueSummary.textContent = summary;
    queuePanel.dataset.running = running;
    queuePanel.dataset.processing = activeJob != null;
    document.getElementById('queue-count').textContent = pending;
    queuePanel.querySelector('[data-command="start"]').disabled = running;
    queuePanel.querySelector('[data-command="pause"]').disabled = !running;
    queuePanel.querySelector('[data-command="clear-history"]').disabled = !history.length;
    queuePanel.querySelector('.queue-log').hidden = !visible.length;
    queuePanel.querySelector('caption').textContent = view === 'queued' ? 'Queued jobs · Phnom Penh time' : view === 'removed' ? 'Removed reminders · Phnom Penh time' : 'Latest 30 finished jobs · Phnom Penh time';
    const empty = document.getElementById('queue-empty');
    empty.hidden = Boolean(visible.length);
    empty.querySelector('strong').textContent = view === 'queued' ? 'Queue is empty' : view === 'removed' ? 'No removed reminders' : 'No job history to display';
    empty.querySelector('span').textContent = view === 'queued' ? 'New reminders appear here when the worker picks them up.' : view === 'removed' ? 'Removed reminders can be restored here.' : 'Finished jobs appear here until the history is cleared.';
    const values = visible.map(job => {
        let status = job.status;
        if (job.status === 'queued') {
            if (job.bot_inflight) status = 'Sending';
            else if (job.reference === activeJob) status = 'Processing';
            else if (job.ready_at > Date.now()/1000) status = 'Retry at ' + queueTime.format(job.ready_at * 1000);
            else status = dryRun ? 'Preview · queued' : 'Queued';
        }
        return ['#' + job.reference, [job.name, job.plate].filter(Boolean).join(' · '), job.maintenance,
            job.channel === 'bot' ? 'Bot' : 'User account', job.error ? status + ' · ' + job.error : status,
            queueTime.format((job.sent_at || job.scheduled_at) * 1000)];
    });
    const snapshot = JSON.stringify([view, running, values]);
    if (snapshot !== lastQueueRows) {
        queueJobs.replaceChildren(...values.map((fields, index) => {
            const row = document.createElement('tr');
            for (const [column, field] of fields.entries()) {
                const cell = row.insertCell();
                if (column === 4) {
                    const badge = document.createElement('span');
                    badge.className = 'queue-state';
                    badge.textContent = field;
                    cell.append(badge);
                } else cell.textContent = field;
            }
            const job = visible[index];
            row.dataset.status = job.status;
            if (lastFields.get(job.reference) !== JSON.stringify(fields)) row.className = 'queue-changed';
            const remove = document.createElement('button');
            remove.type = 'button';
            remove.textContent = job.status === 'removed' ? 'Requeue' : 'Remove';
            remove.dataset.command = job.status === 'removed' ? 'requeue' : 'remove';
            remove.dataset.reference = job.reference;
            remove.setAttribute('aria-label', remove.textContent + ' job #' + job.reference);
            remove.disabled = running && job.status === 'queued';
            if (remove.disabled) remove.title = 'Pause the worker to remove a queued job';
            row.insertCell().append(remove);
            return row;
        }));
        lastFields = new Map(visible.map((job, i) => [job.reference, JSON.stringify(values[i])]));
        lastQueueRows = snapshot;
    }
}
queuePanel.querySelectorAll('[data-view]').forEach(button => button.addEventListener('click', () => {
    view = button.dataset.view;
    queuePanel.querySelectorAll('[data-view]').forEach(option => option.setAttribute('aria-pressed', String(option === button)));
    renderQueue();
}));

async function refreshQueue() {
    clearTimeout(queueTimer);
    if (queueLoading || document.hidden) return;
    queueLoading = true;
    try {
        const response = await fetch(queuePanel.dataset.url, {headers:{Accept:'application/json'}, cache:'no-store'});
        if (!response.ok || response.redirected) throw new Error();
        latestQueue = await response.json();
        renderQueue();
    } catch {
        queueSummary.textContent = 'Worker progress unavailable. Retrying…';
    } finally {
        queueLoading = false;
        if (!document.hidden) queueTimer = setTimeout(refreshQueue, 3000);
    }
}
document.addEventListener('visibilitychange', refreshQueue);
refreshQueue();

let controlPending = false;
queuePanel.addEventListener('click', async event => {
    const button = event.target.closest('button[data-command]');
    if (!button || controlPending) return;
    const action = button.dataset.command;
    const reference = button.dataset.reference;
    if (action === 'clear-history' && !confirm('Clear all finished jobs from this queue history? Queued jobs and delivery records are kept.')) return;
    if (action === 'remove' && !confirm('Remove job #' + reference + ' from the queue or its history?')) return;
    const form = document.getElementById('queue-controls');
    const feedback = document.getElementById('queue-feedback');
    const body = new URLSearchParams(new FormData(form));
    body.set('action', action);
    if (reference) body.set('reference', reference);
    controlPending = true;
    feedback.textContent = 'Updating queue…';
    try {
        const response = await fetch(form.action, {method:'POST', body, headers:{Accept:'application/json'}});
        if (response.status !== 409 && !response.ok) throw new Error();
        feedback.textContent = (await response.json()).message;
    } catch {
        feedback.textContent = 'Could not confirm the change. Check the worker connection.';
    } finally {
        controlPending = false;
        refreshQueue();
    }
});
