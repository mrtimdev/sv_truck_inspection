(function () {
    document.addEventListener('DOMContentLoaded', function () {
        if (!window.jQuery) return;

        const $app = $('#request-report-app');
        if (!$app.length) return;

        const state = { page: 0, size: '10', sort: 'createdAt', direction: 'desc', request: null, refreshTimer: null, deepLinkOpened: false };
        const $rows = $('#request-report-rows');
        const apiUrl = $app.data('url');
        const detailsBaseUrl = $app.attr('data-details-base-url');
        const allowActions = $app.attr('data-allow-actions') === 'true';

        const escapeHtml = (value) => $('<div>').text(value == null ? '' : value).html();
        const textOrDash = (value) => value ? escapeHtml(value) : '<span class="text-gray-400">—</span>';
        const formatDate = (value) => value && window.dayjs ? dayjs(value).format('DD MMM YYYY, hh:mm A') : (value || '—');

        function showSkeleton() {
            const cell = '<td class="border border-gray-200 px-4 py-4 dark:border-gray-700"><div class="h-3 animate-pulse rounded-full bg-gray-200 dark:bg-gray-700"></div></td>';
            const placeholderCount = state.size === 'all' ? 8 : Math.min(Number(state.size), 8);
            $rows.html(Array.from({ length: placeholderCount }, () => `<tr>${ cell.repeat(16) }</tr>`).join(''));
            $('.report-total-card [data-total]').html('<span class="inline-block h-8 w-14 animate-pulse rounded-lg bg-gray-200/70 dark:bg-gray-700"></span>');
            $('#report-range').text('Loading requests...');
        }

        function statusBadge(status) {
            const styles = {
                APPROVED: 'bg-emerald-100 text-emerald-800 dark:bg-emerald-900/30 dark:text-emerald-200',
                REJECTED: 'bg-red-100 text-red-800 dark:bg-red-900/30 dark:text-red-200',
                PENDING: 'bg-amber-100 text-amber-800 dark:bg-amber-900/30 dark:text-amber-200'
            };
            return `<span class="rounded-full px-3 py-1 text-xs font-bold ${ styles[status] || styles.PENDING }">${ escapeHtml(status) }</span>`;
        }

        function actionButtons(row) {
            const base = detailsBaseUrl + '/' + row.id;
            let buttons = `<button type="button" data-modal-url="${ base }/details-modal" class="request-modal-btn inline-flex h-9 w-9 items-center justify-center rounded-full border border-blue-200 bg-blue-50 text-blue-700 transition hover:-translate-y-0.5 hover:bg-blue-100 hover:shadow-md dark:border-blue-700 dark:bg-blue-900/30 dark:text-blue-200" title="View details" aria-label="View request details"><i class="fas fa-eye"></i></button>`;
            if (allowActions && row.status === 'PENDING') {
                buttons += `<button type="button" data-modal-url="${ base }/action-modal?action=approve" class="request-modal-btn inline-flex items-center justify-center rounded-full border border-emerald-200 bg-emerald-50 px-3 py-2 text-xs font-semibold text-emerald-700 hover:bg-emerald-100 dark:border-emerald-700 dark:bg-emerald-900/30 dark:text-emerald-200"><i class="fas fa-check mr-2"></i>Approve</button>`;
                buttons += `<button type="button" data-modal-url="${ base }/action-modal?action=reject" class="request-modal-btn inline-flex items-center justify-center rounded-full border border-red-200 bg-red-50 px-3 py-2 text-xs font-semibold text-red-700 hover:bg-red-100 dark:border-red-700 dark:bg-red-900/30 dark:text-red-200"><i class="fas fa-times mr-2"></i>Reject</button>`;
            }
            if (!allowActions && row.editable) {
                buttons += `<button type="button" data-modal-url="${ base }/edit-modal" class="request-modal-btn inline-flex items-center justify-center rounded-full border border-amber-200 bg-amber-50 px-3 py-2 text-xs font-semibold text-amber-700 hover:bg-amber-100"><i class="fas fa-pen mr-2"></i>Edit</button>`;
                buttons += `<button type="button" data-delete-url="${ base }/delete" class="request-delete-btn inline-flex items-center justify-center rounded-full border border-red-200 bg-red-50 px-3 py-2 text-xs font-semibold text-red-700 hover:bg-red-100"><i class="fas fa-trash mr-2"></i>Delete</button>`;
            }
            return `<div class="flex items-center gap-2">${ buttons }</div>`;
        }

        function renderRows(data) {
            if (!data.rows.length) {
                $rows.html('<tr><td colspan="16" class="px-5 py-16 text-center"><div class="mx-auto flex h-14 w-14 items-center justify-center rounded-full bg-blue-50 text-blue-500 dark:bg-blue-950/40"><i class="fas fa-inbox text-2xl"></i></div><p class="mt-4 font-bold text-gray-700 dark:text-gray-200">No requests found</p><p class="mt-1 text-sm text-gray-400">Try changing or clearing the filters.</p></td></tr>');
                return;
            }
            $rows.html(data.rows.map((row, index) => `
                <tr class="transition hover:bg-blue-50/50 dark:hover:bg-gray-700/40">
                    <td class="border border-gray-200 px-4 py-4 text-center text-gray-400 dark:border-gray-700">${ data.page * data.size + index + 1 }</td>
                    <td class="border border-gray-200 px-4 py-4 font-black text-gray-900 dark:border-gray-700 dark:text-white">${ escapeHtml(row.truck) }</td>
                    <td class="border border-gray-200 px-4 py-4 dark:border-gray-700">${ escapeHtml(row.typeLabel) }</td>
                    <td class="border border-gray-200 px-4 py-4 dark:border-gray-700">${ statusBadge(row.status) }</td>
                    <td class="max-w-sm border border-gray-200 px-4 py-4 text-gray-700 dark:border-gray-700 dark:text-gray-200">${ textOrDash(row.reason) }</td>
                    <td class="border border-gray-200 px-4 py-4 text-right font-semibold dark:border-gray-700">${ row.kmForNextDestination == null ? '—' : escapeHtml(Number(row.kmForNextDestination).toLocaleString()) + ' km' }</td>
                    <td class="border border-gray-200 px-4 py-4 dark:border-gray-700">${ escapeHtml(row.requester) }</td>
                    <td class="border border-gray-200 px-4 py-4 dark:border-gray-700">${ escapeHtml(formatDate(row.createdAt)) }</td>
                    <td class="border border-gray-200 px-4 py-4 dark:border-gray-700">${ textOrDash(row.updatedBy) }</td>
                    <td class="border border-gray-200 px-4 py-4 dark:border-gray-700">${ escapeHtml(formatDate(row.updatedAt)) }</td>
                    <td class="border border-gray-200 px-4 py-4 dark:border-gray-700">${ actionButtons(row) }</td>
                    <td class="border border-gray-200 px-4 py-4 dark:border-gray-700">${ textOrDash(row.approvedBy) }</td>
                    <td class="border border-gray-200 px-4 py-4 dark:border-gray-700">${ escapeHtml(formatDate(row.approvedAt)) }</td>
                    <td class="max-w-sm border border-gray-200 px-4 py-4 dark:border-gray-700">${ textOrDash(row.approvalComment) }</td>
                    <td class="border border-gray-200 px-4 py-4 dark:border-gray-700">${ textOrDash(row.rejectedBy) }</td>
                    <td class="border border-gray-200 px-4 py-4 dark:border-gray-700">${ escapeHtml(formatDate(row.rejectedAt)) }</td>
                </tr>`).join(''));
        }

        function pageItems(current, total) {
            if (total <= 7) return Array.from({ length: total }, (_, index) => index);
            const values = [0, total - 1, current - 1, current, current + 1].filter(value => value >= 0 && value < total);
            return [...new Set(values)].sort((a, b) => a - b);
        }

        function renderPagination(data) {
            const buttonClass = 'report-page-btn h-9 min-w-9 rounded-lg border px-3 text-sm font-bold transition';
            let html = `<button class="${ buttonClass } border-gray-200 text-gray-500 disabled:opacity-40 dark:border-gray-700" data-page="${ data.page - 1 }" ${ data.page === 0 ? 'disabled' : '' }><i class="fas fa-chevron-left"></i></button>`;
            let previous = -1;
            pageItems(data.page, data.totalPages).forEach(page => {
                if (page - previous > 1) html += '<span class="px-1 text-gray-400">…</span>';
                const active = page === data.page ? 'border-blue-600 bg-blue-600 text-white' : 'border-gray-200 text-gray-600 hover:border-blue-400 dark:border-gray-700 dark:text-gray-200';
                html += `<button class="${ buttonClass } ${ active }" data-page="${ page }">${ page + 1 }</button>`;
                previous = page;
            });
            html += `<button class="${ buttonClass } border-gray-200 text-gray-500 disabled:opacity-40 dark:border-gray-700" data-page="${ data.page + 1 }" ${ data.page + 1 >= data.totalPages ? 'disabled' : '' }><i class="fas fa-chevron-right"></i></button>`;
            $('#report-pagination').html(html);
            $('#report-page-label').text(data.totalPages ? `Page ${ data.page + 1 } of ${ data.totalPages }` : 'Page 0 of 0');
            $('#report-range').text(data.totalElements ? `Showing ${ data.from }–${ data.to } of ${ data.totalElements } requests` : 'No matching requests');
        }

        function renderTotals(totals) {
            Object.entries(totals).forEach(([key, value]) => $(`[data-total="${ key }"]`).text(value));
        }

        function openDeepLinkedModal() {
            if (state.deepLinkOpened) return;
            const params = new URLSearchParams(window.location.search);
            const requestId = params.get('openRequest');
            const action = params.get('action');
            if (!/^\d+$/.test(requestId || '')) return;
            let modalUrl;
            if (action === 'view') {
                modalUrl = `${ detailsBaseUrl }/${ requestId }/details-modal`;
            } else if (allowActions && (action === 'approve' || action === 'reject')) {
                modalUrl = `${ detailsBaseUrl }/${ requestId }/action-modal?action=${ action }`;
            } else {
                return;
            }
            state.deepLinkOpened = true;
            $('<button type="button" class="request-modal-btn sr-only"></button>')
                .attr('data-modal-url', modalUrl).appendTo('body').trigger('click').remove();
        }

        function updateSortIcons() {
            $('.report-sort').removeClass('text-blue-600').find('.sort-icon').attr('class', 'sort-icon fas fa-sort ml-1');
            const $active = $(`.report-sort[data-sort="${ state.sort }"]`).addClass('text-blue-600');
            $active.find('.sort-icon').attr('class', `sort-icon fas fa-sort-${ state.direction === 'asc' ? 'up' : 'down' } ml-1`);
        }

        function queryData() {
            const values = Object.fromEntries(new FormData(document.getElementById('request-report-filters')).entries());
            return { ...values, page: state.page, size: state.size, sort: state.sort, direction: state.direction };
        }

        function loadReport(options) {
            const silent = options && options.silent;
            if (state.request) state.request.abort();
            if (!silent) showSkeleton();
            updateSortIcons();
            state.request = $.ajax({ url: apiUrl, method: 'GET', data: queryData(), dataType: 'json' })
                .done(data => {
                    state.page = data.page;
                    renderRows(data);
                    renderTotals(data.totals);
                    renderPagination(data);
                    $('#report-last-updated').html(`<i class="fas fa-circle-check mr-1 text-emerald-500"></i>Updated ${ dayjs().format('hh:mm:ss A') }`);
                    openDeepLinkedModal();
                })
                .fail((xhr, status) => {
                    if (status === 'abort') return;
                    $rows.html('<tr><td colspan="16" class="px-5 py-16 text-center text-red-600"><i class="fas fa-triangle-exclamation mr-2"></i>Unable to load requests. Please try again.</td></tr>');
                })
                .always(() => { state.request = null; });
        }

        function setAutoRefresh(seconds) {
            if (state.refreshTimer) clearInterval(state.refreshTimer);
            state.refreshTimer = null;
            const safeSeconds = Math.max(0, Math.min(Number(seconds) || 0, 3600));
            localStorage.setItem('fatOilReportRefreshSeconds', String(safeSeconds));
            if (!safeSeconds) return;
            state.refreshTimer = setInterval(function () {
                if (document.hidden || $('#request-action-modal-host').children().length) return;
                loadReport({ silent: true });
            }, safeSeconds * 1000);
        }

        function applyRefreshSelection() {
            const selection = $('#report-refresh-interval').val();
            const isCustom = selection === 'custom';
            $('#custom-refresh-wrap, #apply-custom-refresh').toggleClass('hidden', !isCustom);
            if (isCustom) {
                if (state.refreshTimer) clearInterval(state.refreshTimer);
                state.refreshTimer = null;
            } else {
                setAutoRefresh(Number(selection));
            }
        }

        function restoreAutoRefresh() {
            const seconds = Math.max(0, Math.min(Number(localStorage.getItem('fatOilReportRefreshSeconds')) || 0, 3600));
            const preset = ['0', '10', '30', '60', '120'].includes(String(seconds));
            $('#report-refresh-interval').val(preset ? String(seconds) : 'custom');
            if (!preset) $('#custom-refresh-seconds').val(Math.max(5, seconds));
            applyRefreshSelection();
            if (!preset) setAutoRefresh(seconds);
        }

        if (window.flatpickr) {
            $('.report-date').flatpickr({ dateFormat: 'Y-m-d', altInput: true, altFormat: 'd M Y', allowInput: true });
        }
        $('#request-report-filters').on('submit', function (event) { event.preventDefault(); state.page = 0; loadReport(); });
        $('#clear-report-filters').on('click', function () {
            document.getElementById('request-report-filters').reset();
            $('.report-date').each(function () { if (this._flatpickr) this._flatpickr.clear(); });
            state.page = 0;
            loadReport();
        });
        $('#report-page-size').on('change', function () { state.size = this.value; state.page = 0; loadReport(); });
        $('#report-refresh-interval').on('change', applyRefreshSelection);
        $('#apply-custom-refresh').on('click', function () {
            const seconds = Math.max(5, Math.min(Number($('#custom-refresh-seconds').val()) || 5, 3600));
            $('#custom-refresh-seconds').val(seconds);
            setAutoRefresh(seconds);
            $('#report-last-updated').html(`<i class="fas fa-arrows-rotate mr-1 text-blue-500"></i>Auto refresh every ${ seconds } sec`);
        });
        $(document).on('click', '.report-page-btn:not(:disabled)', function () { state.page = Number($(this).data('page')); loadReport(); });
        $('.report-sort').attr('role', 'button').attr('tabindex', '0').addClass('cursor-pointer select-none hover:text-blue-600').on('click keydown', function (event) {
            if (event.type === 'keydown' && event.key !== 'Enter' && event.key !== ' ') return;
            event.preventDefault();
            const sort = $(this).data('sort');
            state.direction = state.sort === sort && state.direction === 'asc' ? 'desc' : 'asc';
            state.sort = sort;
            state.page = 0;
            loadReport();
        });

        restoreAutoRefresh();
        loadReport();
    });
})();
