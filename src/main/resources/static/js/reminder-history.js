(() => {
    const content = document.getElementById('history-content');
    const status = document.getElementById('history-status');
    const refresh = document.getElementById('history-refresh');
    let activeRequest;
    let retryUrl;
    let datePickers = [];

    let enhancedFilters;

    const tabPreference = 'maintenance-reminder-history.active-panel';
    let activePanel = 'totals-panel';
    try {
        if (localStorage.getItem(tabPreference) === 'attempts-panel') activePanel = 'attempts-panel';
    } catch {
        // Storage may be disabled in this browser.
    }

    const panelScroll = new Map();

    function scrollPosition(element) {
        return {left: element.scrollLeft, top: element.scrollTop, behavior: 'instant'};
    }

    function rememberPanel(root) {
        const panel = root.querySelector('.history-table-panel:not([hidden])');
        const viewport = panel?.querySelector('.history-table-scroll');
        if (viewport) panelScroll.set(panel.id, scrollPosition(viewport));
    }

    function restorePanel(root, id) {
        const position = panelScroll.get(id);
        if (position) root.querySelector('#' + id + ' .history-table-scroll')?.scrollTo(position);
    }

    function selectHistoryTab(root, panelId) {
        if (document.contains(root)) rememberPanel(root);
        for (const tab of root.querySelectorAll('.history-view-tabs [role="tab"]')) {
            const id = tab.getAttribute('aria-controls');
            const selected = id === panelId;
            root.querySelector('#' + id).hidden = !selected;
            tab.setAttribute('aria-selected', String(selected));
            tab.tabIndex = selected ? 0 : -1;
        }
        if (document.contains(root)) restorePanel(root, panelId);
        if (panelId !== activePanel) {
            activePanel = panelId;
            try {
                localStorage.setItem(tabPreference, panelId);
            } catch {
                // The in-memory selection still applies to Ajax refreshes.
            }
        }
    }

    content.addEventListener('click', event => {
        const tab = event.target.closest('.history-view-tabs [role="tab"]');
        if (tab) selectHistoryTab(content, tab.getAttribute('aria-controls'));
    });
    content.addEventListener('keydown', event => {
        const tab = event.target.closest('.history-view-tabs [role="tab"]');
        if (!tab) return;
        const tabs = Array.from(tab.parentElement.querySelectorAll('[role="tab"]'));
        const index = tabs.indexOf(tab);
        const next = {Home: 0, End: tabs.length - 1, ArrowRight: (index + 1) % tabs.length,
            ArrowLeft: (index + tabs.length - 1) % tabs.length}[event.key];
        if (next === undefined) return;
        event.preventDefault();
        selectHistoryTab(content, tabs[next].getAttribute('aria-controls'));
        tabs[next].focus({preventScroll: true});
    });

    function initFilters(fragment) {
        const selects = fragment.querySelectorAll('#history-filters select, select[form="history-filters"]');
        const submit = event => {
            const select = event.currentTarget;
            if (select.hasAttribute('form')) {
                const url = new URL(location.href);
                url.searchParams.set(select.name, select.value);
                url.searchParams.delete(select.name === 'truckPageSize' ? 'truckPage' : 'page');
                load(url, true);
            } else {
                select.form.requestSubmit();
            }
        };
        if (window.jQuery?.fn.select2) {
            enhancedFilters = window.jQuery(selects)
                .select2({width: '100%', minimumResultsForSearch: Infinity})
                .on('change.historyFilters', submit);
        } else {
            selects.forEach(select => select.addEventListener('change', submit));
        }
    }

    function loadingTable(root, layout) {
        const template = document.getElementById('history-placeholder-' + layout);
        root.replaceChildren(template.content.cloneNode(true));
    }

    // A replacement request inherits the deadline of the mask already on screen.
    const visibleUntil = new WeakMap();
    function scheduleLoadingRows(root, layout, signal) {
        const timer = window.setTimeout(() => {
            if (signal.aborted) return;
            if (!root.querySelector('.history-table-scroll table')) loadingTable(root, layout);
            if (!root.querySelector('.history-table-loading')) {
                showLoadingRows(root);
                visibleUntil.set(root, performance.now() + 300);
            }
        }, 200);

        return async function finishLoading() {
            window.clearTimeout(timer);
            if (signal.aborted || !root.querySelector('.history-table-loading')) return;
            const remaining = visibleUntil.get(root) - performance.now();
            if (remaining > 0) await new Promise(resolve => window.setTimeout(resolve, Math.ceil(remaining)));
        };
    }

    function showLoadingRows(root) {
        for (const table of root.querySelectorAll('.history-table-scroll table')) {
            if (table.classList.contains('history-table-loading')) continue;
            table.classList.add('history-table-loading');
            table.inert = true;
            // Existing cells size the grid, including merged truck groups and sticky columns.
            if (table.tBodies.length) continue;
            const grouped = table.classList.contains('truck-totals');
            const headers = Array.from(table.tHead.rows[0].cells);
            const body = table.createTBody();
            body.className = 'history-loading-rows';
            body.setAttribute('aria-hidden', 'true');
            for (let index = 0; index < 6; index++) {
                const row = body.insertRow();
                for (const header of headers) {
                    const shape = header.dataset.placeholder;
                    const merged = grouped && ['check', 'plate', 'person', 'profile', 'action'].includes(shape);
                    if (merged && index % 3 !== 0) continue;
                    const subtotal = grouped && index % 3 === 2;
                    if (subtotal && shape === 'chip') continue;
                    const cell = row.insertCell();
                    cell.className = header.className;
                    if (merged) cell.rowSpan = 3;
                    if (subtotal && shape === 'text') cell.colSpan = 2;
                    const mark = document.createElement('span');
                    mark.className = 'history-skeleton sk-' + shape;
                    cell.append(mark);
                }
            }
        }
    }

    function clearLoadingRows(root) {
        for (const table of root.querySelectorAll('.history-table-loading')) {
            table.querySelector('.history-loading-rows')?.remove();
            table.classList.remove('history-table-loading');
            table.inert = false;
        }
    }

    async function load(url, push = false, paging = false) {
        activeRequest?.abort();
        const request = new AbortController();
        activeRequest = request;
        const previous = document.getElementById('history-results');
        const initial = !previous.querySelector('.history-view-tabs');
        const finishLoading = scheduleLoadingRows(previous, activePanel === 'totals-panel' ? 'totals' : 'attempts', request.signal);
        content.setAttribute('aria-busy', 'true');
        status.textContent = 'Loading reminder history…';
        refresh.disabled = true;
        try {
            const response = await fetch(url, {
                headers: {'X-Requested-With': 'XMLHttpRequest'},
                cache: 'no-store',
                signal: request.signal
            });
            if (response.redirected) throw new Error('Your session has expired. Sign in again to view history.');
            if (!response.ok) throw new Error('Could not load reminder history. Please retry.');
            const fragment = new DOMParser().parseFromString(await response.text(), 'text/html')
                .getElementById('history-results');
            if (!fragment) throw new Error('Could not read the history response. Please retry.');
            await finishLoading();
            if (request !== activeRequest) return;
            rememberPanel(previous);
            const pagePosition = scrollPosition(document.scrollingElement);
            for (const picker of datePickers) picker.destroy();
            enhancedFilters?.off('.historyFilters').select2('destroy');
            selectHistoryTab(fragment, activePanel);
            previous.replaceWith(fragment);
            fragment.dispatchEvent(new Event('history-rows-loaded', {bubbles: true}));
            observeProfileCards(fragment);
            initFilters(fragment);
            datePickers = window.flatpickr ? Array.from(fragment.querySelectorAll('[data-history-date]'), input =>
                window.flatpickr(input, {
                    dateFormat: 'Y-m-d',
                    altInput: true,
                    altFormat: 'd-M-Y',
                    allowInput: true,
                    disableMobile: true
                })
            ) : [];
            restorePanel(fragment, activePanel);
            window.scrollTo(pagePosition);
            if (push && url.href !== location.href) history.pushState(null, '', url);
            retryUrl = null;
            refresh.textContent = 'Refresh';
            status.textContent = 'History updated';
            if (paging) fragment.querySelector('#' + activePanel + ' [aria-current="page"]')?.focus({preventScroll: true});
            else if (push) fragment.querySelector('.history-filter-panel > summary')?.focus({preventScroll: true});
        } catch (error) {
            await finishLoading();
            if (request !== activeRequest) return;
            status.textContent = error.message;
            retryUrl = url;
            refresh.textContent = 'Retry';
        } finally {
            if (request === activeRequest) {
                if (previous.isConnected) {
                    if (initial) previous.replaceChildren();
                    else clearLoadingRows(previous);
                }
                refresh.disabled = false;
                content.setAttribute('aria-busy', 'false');
            }
        }
    }

    content.addEventListener('submit', event => {
        if (event.target.id !== 'history-filters') return;
        event.preventDefault();
        const url = new URL(location.pathname, location.origin);
        for (const [key, value] of new FormData(event.target)) {
            if (value) url.searchParams.set(key, value);
        }
        load(url, true);
    });
    const dialog = document.getElementById('attempt-dialog');
    const detailBody = document.getElementById('attempt-body');
    let detailRequest;
    dialog.addEventListener('close', () => {
        detailRequest?.abort();
    });

    async function openDetail(button) {
        detailBody.textContent = 'Loading delivery details…';
        dialog.showModal();
        const request = new AbortController();
        detailRequest = request;
        try {
            const response = await fetch(button.dataset.attemptUrl, {
                headers: {'X-Requested-With': 'XMLHttpRequest'}, cache: 'no-store', signal: request.signal
            });
            if (!response.ok || response.redirected) throw new Error();
            const detail = new DOMParser().parseFromString(await response.text(), 'text/html')
                .querySelector('[data-attempt-detail]');
            if (!detail) throw new Error();
            if (request.signal.aborted) return;
            detailBody.replaceChildren(detail);
            const profile = detail.querySelector('[data-driver-profile]');
            if (profile) loadDriverTelegramProfile(profile, profile.querySelector('.profile-result'), request.signal);
            const message = detail.querySelector('[data-message-location]');
            if (message) loadReminderMessageLink(message, request.signal);
        } catch {
            if (!request.signal.aborted) detailBody.textContent = 'Could not load delivery details. Close and try again.';
        }
    }

    const truckDialog = document.getElementById('truck-history-dialog');
    const truckBody = document.getElementById('truck-history-body');
    let truckRequest;
    let headerRequest;
    let truckUrl;
    const tabs = Array.from(truckDialog.querySelectorAll('[role="tab"]'));

    const modalSize = document.getElementById('modal-page-size');
    const resizeTruckPage = () => selectWork(tabs.find(tab => tab.getAttribute('aria-selected') === 'true'));
    if (window.jQuery?.fn.select2) {
        window.jQuery(modalSize).select2({width: '100%', minimumResultsForSearch: Infinity,
            dropdownParent: window.jQuery(truckDialog)}).on('change', resizeTruckPage);
    } else {
        modalSize.addEventListener('change', resizeTruckPage);
    }

    function selectWork(tab) {
        for (const other of tabs) {
            other.setAttribute('aria-selected', String(other === tab));
            other.tabIndex = other === tab ? 0 : -1;
        }
        truckBody.setAttribute('aria-labelledby', tab.id);
        const url = new URL(truckUrl);
        url.searchParams.set('maintenance', tab.dataset.work);
        url.searchParams.set('reminderPageSize', modalSize.value);
        url.searchParams.delete('page');
        loadTruckPage(url);
    }

    tabs.forEach((tab, index) => {
        tab.addEventListener('click', () => selectWork(tab));
        tab.addEventListener('keydown', event => {
            const next = {ArrowRight: 1 - index, ArrowLeft: 1 - index, Home: 0, End: 1}[event.key];
            if (next === undefined) return;
            event.preventDefault();
            tabs[next].focus();
            selectWork(tabs[next]);
        });
    });

    async function loadDriverHeader(plate) {
        headerRequest?.abort();
        const request = new AbortController();
        headerRequest = request;
        const card = truckDialog.querySelector('.truck-driver-header');
        const name = card.querySelector('[data-hr-name]');
        const contact = card.querySelector('[data-hr-contact]');
        const label = card.querySelector('[data-account-label]');
        const account = card.querySelector('[data-account-name]');
        const link = card.querySelector('a');
        const photo = card.querySelector('img');
        card.dataset.plate = plate;
        name.textContent = account.textContent = 'Loading…';
        contact.textContent = '';
        label.textContent = 'Telegram account';
        photo.hidden = link.hidden = true;
        try {
            const info = await fetchDriverTelegramProfile(card, request.signal);
            if (request.signal.aborted) return;
            name.textContent = info.driver || info.assignmentStatus || 'No current driver';
            contact.textContent = [info.employeeCode, info.phone].filter(Boolean).join(' · ');
            const profile = info.telegram;
            if (profile?.chatUrl) {
                if (info.lastPeer) label.textContent = 'Last recorded Telegram recipient · ' + info.lastTime;
                account.textContent = profile.name || profile.username || 'Telegram account found';
                link.href = profile.chatUrl;
                link.textContent = profile.username ? '@' + profile.username : 'Open chat';
                link.hidden = false;
                if (profile.photo) {
                    photo.src = 'data:image/jpeg;base64,' + profile.photo;
                    photo.hidden = false;
                }
            } else if (info.lastPeer) {
                label.textContent = 'Last recorded Telegram recipient';
                account.textContent = info.lastTime;
                link.href = 'https://web.telegram.org/k/#' + info.lastPeer;
                link.textContent = 'Open recorded chat';
                link.hidden = false;
            } else {
                account.textContent = profile?.status || 'No recorded Telegram account';
            }
        } catch {
            if (!request.signal.aborted) name.textContent = account.textContent = 'Information unavailable';
        }
    }

    async function loadTruckPage(url, paging = false) {
        truckRequest?.abort();
        const request = new AbortController();
        truckRequest = request;
        url.searchParams.set('truckView', 'true');
        const finishLoading = scheduleLoadingRows(truckBody, 'modal', request.signal);
        truckBody.setAttribute('aria-busy', 'true');
        try {
            const response = await fetch(url, {
                headers: {'X-Requested-With': 'XMLHttpRequest'}, cache: 'no-store', signal: request.signal
            });
            if (!response.ok || response.redirected) throw new Error();
            const rows = new DOMParser().parseFromString(await response.text(), 'text/html')
                .querySelector('[data-deliveries]');
            if (!rows) throw new Error();
            await finishLoading();
            if (!request.signal.aborted) {
                const dialogPosition = scrollPosition(truckDialog);
                const viewport = truckBody.querySelector('.history-table-scroll');
                const tablePosition = viewport && scrollPosition(viewport);
                truckBody.replaceChildren(rows);
                rows.dispatchEvent(new Event('history-rows-loaded', {bubbles: true}));
                if (tablePosition) rows.querySelector('.history-table-scroll')?.scrollTo(tablePosition);
                truckDialog.scrollTo(dialogPosition);
                if (paging) rows.querySelector('[aria-current="page"]')?.focus({preventScroll: true});
            }
        } catch {
            await finishLoading();
            if (!request.signal.aborted) truckBody.textContent = 'Could not load truck history. Close and try again.';
        } finally {
            if (truckRequest === request) truckBody.setAttribute('aria-busy', 'false');
        }
    }

    truckDialog.addEventListener('close', () => { truckRequest?.abort(); headerRequest?.abort(); });
    truckBody.addEventListener('click', event => {
        const page = event.target.closest('a[data-history-link]');
        if (page) {
            event.preventDefault();
            loadTruckPage(new URL(page.href), true);
        }
        const detail = event.target.closest('[data-attempt-url]');
        if (detail) openDetail(detail);
    });

    content.addEventListener('click', event => {
        const truck = event.target.closest('[data-truck-history]');
        if (truck) {
            document.getElementById('truck-history-title').textContent = 'Reminder history · ' + truck.dataset.plate;
            truckBody.replaceChildren();
            truckDialog.showModal();
            truckUrl = new URL(truck.dataset.truckHistory, location.href);
            const initial = truckUrl.searchParams.get('maintenance') || truck.dataset.initialWork;
            selectWork(tabs.find(tab => tab.dataset.work === initial) || tabs[0]);
            loadDriverHeader(truck.dataset.plate);
            return;
        }
        const button = event.target.closest('[data-attempt-url]');
        if (button) {
            openDetail(button);
            return;
        }
        const link = event.target.closest('a[data-history-link]');
        if (!link || event.ctrlKey || event.metaKey || event.shiftKey || event.altKey) return;
        event.preventDefault();
        load(new URL(link.href), true, Boolean(link.closest('.history-pagination')));
    });
    refresh.addEventListener('click', () => load(retryUrl || new URL(location.href), Boolean(retryUrl)));
    window.addEventListener('popstate', () => load(new URL(location.href)));
    let checkingReceipts = false;
    async function checkReceipts() {
        const labels = Array.from(content.querySelectorAll('[data-pending-receipt]'));
        if (document.hidden || checkingReceipts || !labels.length) return;
        checkingReceipts = true;
        try {
            for (let start = 0; start < labels.length; start += 30) {
                const batch = labels.slice(start, start + 30);
                const url = new URL(location.pathname + '/receipts', location.origin);
                batch.forEach(label => url.searchParams.append('ids', label.dataset.pendingReceipt));
                const response = await fetch(url, {cache: 'no-store', headers: {Accept: 'application/json'}});
                if (!response.ok || response.redirected) return;
                const seen = new Map((await response.json()).map(row => [row.id, row.label]));
                for (const label of batch) {
                    if (seen.has(label.dataset.pendingReceipt)) {
                        label.textContent = seen.get(label.dataset.pendingReceipt);
                        delete label.dataset.pendingReceipt;
                    }
                }
            }
        } catch (error) {
            console.debug('Receipt refresh deferred', error);
        } finally {
            checkingReceipts = false;
        }
    }
    window.setInterval(checkReceipts, 15000);
    document.addEventListener('visibilitychange', checkReceipts);
    load(new URL(location.href));
})();
