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
        if (!response.ok) throw new Error();
        const {queued} = await response.json();
        if (!Number.isInteger(queued)) throw new Error();
        result.textContent = queued === 0 ? 'No reminders queued. Check Reminder history for assignment or phone warnings.'
            : `Queued ${queued} ${queued === 1 ? 'reminder' : 'reminders'}. Check delivery in the Telegram worker admin.`;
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
    const fragment = monitorResults.querySelector('[data-truck-monitor]');
    if (!fragment) return;
    const query = monitorSearch.value.trim().toLowerCase();
    const plateQuery = query.replace(/[\s-]/g, '');
    const counts = {scheduled: 0, blocked: 0};
    const rows = fragment.querySelectorAll('tr[data-group]');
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
    const blocked = fragment.querySelector('details');
    if (blocked) {
        blocked.hidden = !counts.blocked;
        blocked.querySelector('summary').textContent = 'Blocked reminders (' + counts.blocked + ')';
    }
    fragment.querySelector('[data-monitor-no-match]').hidden = !rows.length || Boolean(counts.scheduled + counts.blocked);
    updateCountdowns();
}

function updateCountdowns() {
    if (document.hidden) return;
    const now = Date.now();
    for (const label of monitorResults.querySelectorAll('tr:not([hidden]) [data-slot]')) {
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
        const details = fragment.querySelector('details');
        if (details) details.open = Boolean(monitorResults.querySelector('details[open]'));
        const previousScroll = Array.from(monitorResults.querySelectorAll('.monitor-scroll'), el => [el.scrollTop, el.scrollLeft]);
        monitorResults.replaceChildren(fragment);
        filterMonitor();
        fragment.querySelectorAll('.monitor-scroll').forEach((el, i) => {
            if (previousScroll[i]) el.scrollTo(previousScroll[i][1], previousScroll[i][0]);
        });
        status.textContent = '';
    } catch {
        status.textContent = 'Could not refresh upcoming reminders. Check your session or HR connection and retry.';
    } finally {
        monitorResults.setAttribute('aria-busy', 'false');
        monitorRefresh.disabled = false;
    }
}
monitorRefresh.addEventListener('click', refreshMonitor);
setInterval(() => { if (!document.hidden) refreshMonitor(); }, 60000);
refreshMonitor();
