(function () {
    const modalHost = () => $('#request-action-modal-host');

    const attachProgressBar = () => {
        $('.ajax-submit-progress').remove();
        const $frame = $(
            '<div class="ajax-submit-progress fixed inset-x-0 top-0 z-[110] pointer-events-none">' +
            '  <div class="h-1 w-0 rounded-full bg-gradient-to-r from-cyan-400 via-blue-500 to-indigo-600 transition-all duration-300"></div>' +
            '</div>'
        ).appendTo('body');
        return $frame.find('div');
    };

    const startProgress = () => {
        const $bar = attachProgressBar();
        let width = 6;
        $bar.css('width', `${ width }%`);
        const timer = setInterval(() => {
            width = Math.min(90, width + Math.floor(Math.random() * 10) + 5);
            $bar.css('width', `${ width }%`);
        }, 150);

        return {
            finish() {
                clearInterval(timer);
                $bar.css('width', '100%');
                setTimeout(() => $('.ajax-submit-progress').fadeOut(180, function () { $(this).remove(); }), 260);
            },
            fail() {
                clearInterval(timer);
                $bar.addClass('bg-red-500').css('width', '100%');
                setTimeout(() => $('.ajax-submit-progress').fadeOut(280, function () { $(this).remove(); }), 400);
            }
        };
    };

    const renderModalLoader = () => {
        modalHost().html(
            '<div class="fixed inset-0 z-[100] flex items-center justify-center bg-black/60 p-4 backdrop-blur-sm" role="dialog" aria-modal="true">' +
            '  <div class="rounded-xl bg-white px-8 py-7 text-center shadow-2xl dark:bg-gray-800 dark:text-white">' +
            '    <i class="fas fa-circle-notch fa-spin text-3xl text-blue-600"></i>' +
            '    <p class="mt-3 text-sm font-semibold">Loading action...</p>' +
            '  </div>' +
            '</div>'
        );
    };

    const renderModalError = (message) => {
        modalHost().html(
            '<div class="fixed inset-0 z-[100] flex items-center justify-center bg-black/60 p-4 backdrop-blur-sm" role="dialog" aria-modal="true">' +
            '  <div class="w-full max-w-md rounded-xl bg-white p-6 text-center shadow-2xl dark:bg-gray-800 dark:text-white">' +
            '    <i class="fas fa-exclamation-circle text-4xl text-red-500"></i>' +
            '    <p class="mt-3 font-semibold">Unable to load action.</p>' +
            `    <p class="mt-1 text-sm text-gray-500 dark:text-gray-400">${ message }</p>` +
            '    <button type="button" data-modal-close class="mt-5 rounded-lg bg-gray-700 px-4 py-2 text-sm font-semibold text-white">Close</button>' +
            '  </div>' +
            '</div>'
        );
    };

    const showNotification = (title, text, icon) => {
        if (window.Swal && typeof Swal.fire === 'function') {
            Swal.fire({
                position: 'top-end',
                icon, title, text,
                toast: true,
                timer: 2400,
                timerProgressBar: true,
                showConfirmButton: false,
                background: icon === 'success' ? '#ecfeff' : '#fde2e1',
                color: icon === 'success' ? '#0f172a' : '#7f1d1d',
            });
        } else {
            console[icon === 'success' ? 'log' : 'error'](`${ title }: ${ text }`);
        }
    };

    const loadActionModal = (url) => {
        if (!url) return;
        renderModalLoader();
        const progress = startProgress();

        $.ajax({
            url,
            method: 'GET',
            dataType: 'html',
            headers: { 'X-Requested-With': 'XMLHttpRequest' },
            success(html) {
                progress.finish();
                modalHost().html(html);
                modalHost().find('[data-modal-close]').first().focus();
            },
            error(xhr, status, error) {
                progress.fail();
                renderModalError(xhr.responseText || error || 'Server error.');
            }
        });
    };

    const submitActionForm = (form) => {
        const $form = $(form);
        const actionUrl = $form.attr('action');
        if (!actionUrl) return;

        const progress = startProgress();
        const $submitButton = $form.find('button[type="submit"]');
        const originalText = $submitButton.html();
        $submitButton.prop('disabled', true).addClass('opacity-60 cursor-not-allowed').html('<i class="fas fa-circle-notch fa-spin mr-2"></i>Submitting...');

        $.ajax({
            url: actionUrl,
            method: 'POST',
            data: $form.serialize(),
            dataType: 'json',
            headers: { 'X-Requested-With': 'XMLHttpRequest' },
            success(response) {
                progress.finish();
                if (response && response.success) {
                    showNotification('Success', response.message || 'Action completed.', 'success');
                    modalHost().empty();
                    setTimeout(() => window.location.reload(), 600);
                } else {
                    showNotification('Error', response?.message || 'Action could not be completed.', 'error');
                }
            },
            error(xhr) {
                progress.fail();
                let message = 'Unable to complete the request.';
                try {
                    const body = JSON.parse(xhr.responseText || '{}');
                    if (body.message || body.error) message = body.message || body.error;
                } catch (e) {
                    if (xhr.statusText) message = xhr.statusText;
                }
                showNotification('Error', message, 'error');
            },
            complete() {
                $submitButton.prop('disabled', false).html(originalText);
            }
        });
    };

    document.addEventListener('DOMContentLoaded', function () {
        if (!window.jQuery) return;

        $(document).on('click', '.request-modal-btn', function (event) {
            event.preventDefault();
            const url = $(this).data('modal-url');
            loadActionModal(url);
        });

        $(document).on('submit', '#request-action-form', function (event) {
            event.preventDefault();
            submitActionForm(this);
        });

        $(document).on('click', '.request-delete-btn', function (event) {
            event.preventDefault();
            if (!window.confirm('Delete this pending request? This action cannot be undone.')) return;
            const csrfToken = document.querySelector('meta[name="_csrf"]')?.content;
            const csrfHeader = document.querySelector('meta[name="_csrf_header"]')?.content;
            const headers = { 'X-Requested-With': 'XMLHttpRequest' };
            if (csrfToken && csrfHeader) headers[csrfHeader] = csrfToken;
            $.ajax({ url: $(this).data('delete-url'), method: 'POST', headers })
                .done(response => {
                    showNotification('Success', response.message || 'Request deleted.', 'success');
                    setTimeout(() => window.location.reload(), 500);
                })
                .fail(xhr => showNotification('Error', xhr.responseJSON?.message || 'Unable to delete request.', 'error'));
        });

        $(document).on('click', '[data-modal-close]', function (event) {
            event.preventDefault();
            modalHost().empty();
        });
    });
})();
