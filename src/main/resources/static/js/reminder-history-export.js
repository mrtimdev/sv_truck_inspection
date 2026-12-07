(() => {
    const dialog = document.getElementById('history-export');
    const form = dialog.querySelector('form');
    const {totals, attempts, details} = form.elements;
    const download = form.querySelector('[type="submit"]');
    const status = form.querySelector('[role="status"]');
    const content = document.getElementById('history-content');
    let filters;
    let lists;
    let truckExport;
    const selections = new Map();

    function selectedRows(list) {
        const key = list.closest('#truck-history-body') ? 'modal' : list.dataset.rowList;
        const context = list.dataset.selectionContext;
        if (selections.get(key)?.context !== context || !selections.has(key)) {
            selections.set(key, {context, rows: new Map()});
        }
        return selections.get(key).rows;
    }

    function syncChecks(list) {
        const selected = selectedRows(list);
        const clear = document.querySelector(`[data-clear-selection][aria-controls="${list.id}"]`);
        if (clear) {
            clear.parentElement.querySelector('[data-selection-count]').textContent = selected.size + ' selected';
            clear.disabled = selected.size === 0;
        }
        const header = list.querySelector('[data-check-page]');
        if (!header) return;
        const rows = list.querySelectorAll('[data-check-row]');
        let checked = 0;
        for (const row of rows) {
            row.checked = selected.has(row.value);
            if (row.checked) checked++;
        }
        header.checked = rows.length > 0 && checked === rows.length;
        header.indeterminate = checked > 0 && checked < rows.length;
    }

    document.addEventListener('history-rows-loaded', event => {
        if (event.target.matches('[data-row-list]')) syncChecks(event.target);
        event.target.querySelectorAll('[data-row-list]').forEach(syncChecks);
    });

    document.addEventListener('click', event => {
        const clear = event.target.closest('[data-clear-selection]');
        if (!clear) return;
        const list = document.getElementById(clear.getAttribute('aria-controls'));
        selectedRows(list).clear();
        syncChecks(list);
    });

    document.addEventListener('change', event => {
        const input = event.target;
        if (!input.matches('[data-check-page], [data-check-row]')) return;
        const list = input.closest('[data-row-list]');
        const selected = selectedRows(list);
        const rows = input.hasAttribute('data-check-page') ? list.querySelectorAll('[data-check-row]') : [input];
        for (const row of rows) {
            if (input.checked) {
                const keys = list.dataset.rowList === 'totals'
                    ? Array.from(row.closest('tbody').querySelectorAll('[data-total-row]'), tr => tr.dataset.totalRow)
                    : [row.value];
                selected.set(row.value, keys);
            } else {
                selected.delete(row.value);
            }
        }
        syncChecks(list);
    });

    function bounds(list, scope) {
        const page = Number(list.dataset.page);
        const size = Number(list.dataset.size);
        const count = Number(list.dataset.count);
        if (scope === 'range') {
            return {
                start: Math.min(count, (form.elements.firstPage.valueAsNumber - 1) * size),
                end: Math.min(count, form.elements.lastPage.valueAsNumber * size)
            };
        }
        const start = scope === 'page' || scope === 'last' ? Math.min(count, page * size) : 0;
        const end = scope === 'page' || scope === 'first' ? Math.min(count, (page + 1) * size) : count;
        return {start, end};
    }

    let request;

    function updateOptions() {
        const scope = form.elements.scope.value;
        details.disabled = !attempts.checked;
        const custom = scope === 'range';
        form.querySelector('.export-pages').hidden = !custom;
        const first = form.elements.firstPage;
        const last = form.elements.lastPage;
        const pages = Math.max(1, ...Object.entries(lists).filter(([name]) => form.elements[name].checked)
            .map(([, list]) => Math.ceil(Number(list.dataset.count) / (Number(list.dataset.size) || 1))));
        first.disabled = last.disabled = !custom;
        first.max = last.max = pages;
        last.min = Math.max(1, first.valueAsNumber || 1);
        if (custom && (!first.value || !last.value || !first.validity.valid || !last.validity.valid)) {
            download.disabled = true;
            status.textContent = 'Choose a page range between 1 and ' + pages + '.';
            return;
        }
        const summary = [];
        let totalSelected = 0;
        for (const [name, list] of Object.entries(lists)) {
            if (!form.elements[name].checked) continue;
            const range = bounds(list, scope);
            const count = scope === 'selected' ? selectedRows(list).size : range.end - range.start;
            totalSelected += count;
            const unit = name === 'attempts' ? 'delivery attempts' : count === 1 ? 'truck' : 'trucks';
            summary.push(count + ' ' + unit);
        }
        download.disabled = Boolean(request) || !summary.length || (scope === 'selected' && !totalSelected);
        status.textContent = !summary.length ? 'Select a worksheet.' : scope === 'all'
            ? (truckExport ? 'All dates and outcomes for this truck and maintenance type.' : 'All history, including records outside the current filters.')
            : summary.join(' · ');
    }

    function openOptions(event) {
        const button = event.target.closest('[data-export-sheet]');
        if (!button || button.closest('[aria-busy="true"]')) return;
        truckExport = button.hasAttribute('data-export-source');
        filters = new URLSearchParams();
        const applied = new URL(button.dataset.exportSource || location.href, location.href).searchParams;
        for (const key of ['plate', 'maintenance', 'status', 'outcome', 'from', 'to']) {
            if (applied.get(key)) filters.set(key, applied.get(key));
        }
        lists = truckExport ? {attempts: button.closest('[data-row-list]')} : {
            totals: content.querySelector('[data-row-list="totals"]'),
            attempts: content.querySelector('[data-row-list="attempts"]')
        };
        form.reset();
        if (selectedRows(lists[button.dataset.exportSheet]).size > 0) {
            form.elements.scope.value = 'selected';
        }
        scopeSelect?.trigger('change.select2');
        form.querySelector('fieldset').hidden = truckExport;
        dialog.querySelector('h2').textContent = truckExport ? 'Export reminders · ' + applied.get('plate') : 'Export reminder history';
        totals.checked = button.dataset.exportSheet === 'totals';
        attempts.checked = !totals.checked;
        updateOptions();
        dialog.showModal();
    }
    content.addEventListener('click', openOptions);
    document.getElementById('truck-history-body').addEventListener('click', openOptions);

    form.addEventListener('change', updateOptions);
    form.querySelector('.export-pages').addEventListener('input', updateOptions);
    const scopeSelect = window.jQuery?.fn.select2 ? window.jQuery(form.elements.scope)
        .select2({width: '100%', minimumResultsForSearch: Infinity, dropdownParent: window.jQuery(dialog)})
        .on('change', updateOptions) : null;
    dialog.querySelector('[data-export-close]').addEventListener('click', () => dialog.close());
    dialog.addEventListener('close', () => request?.abort());

    form.addEventListener('submit', async event => {
        event.preventDefault();
        if (download.disabled) return;
        const url = new URL(form.action);
        url.search = filters.toString();
        url.searchParams.set('sheets', totals.checked && attempts.checked ? 'both' : totals.checked ? 'totals' : 'attempts');
        url.searchParams.set('details', String(attempts.checked && details.checked));
        const scope = form.elements.scope.value;
        const options = {headers: {'X-Requested-With': 'XMLHttpRequest'}, cache: 'no-store'};
        if (scope === 'all') {
            for (const key of filters.keys()) {
                if (!truckExport || (key !== 'plate' && key !== 'maintenance')) url.searchParams.delete(key);
            }
        } else if (scope !== 'filtered') {
            const selection = {};
            for (const [name, list] of Object.entries(lists)) {
                if (!form.elements[name].checked) continue;
                if (scope === 'selected') {
                    selection[name === 'totals' ? 'totalRows' : 'attemptIds'] = Array.from(selectedRows(list).values()).flat();
                } else {
                    selection[name === 'totals' ? 'trucks' : 'reminders'] = bounds(list, scope);
                }
            }
            options.method = 'POST';
            options.headers['Content-Type'] = 'application/json';
            const token = document.querySelector('meta[name="_csrf"]');
            const header = document.querySelector('meta[name="_csrf_header"]');
            if (token && header) options.headers[header.content] = token.content;
            options.body = JSON.stringify(selection);
        }
        request = new AbortController();
        const signal = request.signal;
        download.disabled = true;
        form.elements.scope.disabled = true;
        form.querySelector('fieldset').disabled = true;
        details.disabled = true;
        status.textContent = 'Preparing workbook…';
        try {
            const response = await fetch(url, {...options, signal});
            if (!response.ok || !response.headers.get('Content-Type')?.includes('spreadsheetml.sheet')) {
                throw new Error('Export failed. Please retry.');
            }
            const file = await response.blob();
            const href = URL.createObjectURL(file);
            const link = document.createElement('a');
            link.href = href;
            link.download = response.headers.get('Content-Disposition')?.match(/filename="([^"]+)"/)?.[1] || 'reminder-history.xlsx';
            form.append(link);
            link.click();
            link.remove();
            setTimeout(() => URL.revokeObjectURL(href), 60000);
            dialog.close();
        } catch (error) {
            if (!signal.aborted) status.textContent = 'Could not download the workbook. Please retry.';
        } finally {
            request = null;
            form.elements.scope.disabled = false;
            form.querySelector('fieldset').disabled = false;
            details.disabled = !attempts.checked;
            download.disabled = false;
        }
    });
})();
