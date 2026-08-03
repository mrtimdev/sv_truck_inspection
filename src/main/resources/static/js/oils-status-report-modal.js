(function () {
    const host = () => document.getElementById('oilsReportsModalHost');

    window.closeOilsReportsModal = function () {
        const modalHost = host();
        if (modalHost) modalHost.innerHTML = '';
        document.body.classList.remove('overflow-hidden');
    };

    window.openOilsReportsModal = async function (url) {
        const modalHost = host();
        if (!modalHost) return;

        document.body.classList.add('overflow-hidden');
        modalHost.innerHTML = `
            <div class="fixed inset-0 z-[100] flex items-center justify-center bg-black/60 p-4 backdrop-blur-sm" role="dialog" aria-modal="true" aria-label="Loading oil reports">
                <div class="rounded-xl bg-white px-8 py-7 text-center shadow-2xl dark:bg-gray-800 dark:text-white">
                    <i class="fas fa-circle-notch fa-spin text-3xl text-blue-600"></i>
                    <p class="mt-3 text-sm font-semibold">Loading reports...</p>
                </div>
            </div>`;

        try {
            const response = await fetch(url, {
                headers: { 'Accept': 'text/html', 'X-Requested-With': 'XMLHttpRequest' }
            });
            if (!response.ok) throw new Error(`Request failed (${response.status})`);
            modalHost.innerHTML = await response.text();
            modalHost.querySelector('[data-modal-close]')?.focus();
        } catch (error) {
            modalHost.innerHTML = `
                <div class="fixed inset-0 z-[100] flex items-center justify-center bg-black/60 p-4 backdrop-blur-sm" role="dialog" aria-modal="true">
                    <div class="w-full max-w-md rounded-xl bg-white p-6 text-center shadow-2xl dark:bg-gray-800 dark:text-white">
                        <i class="fas fa-exclamation-circle text-4xl text-red-500"></i>
                        <p class="mt-3 font-semibold">Unable to load reports.</p>
                        <p class="mt-1 text-sm text-gray-500 dark:text-gray-400">${error.message}</p>
                        <button type="button" data-modal-close onclick="closeOilsReportsModal()" class="mt-5 rounded-lg bg-gray-700 px-4 py-2 text-sm font-semibold text-white">Close</button>
                    </div>
                </div>`;
        }
    };

    document.addEventListener('click', function (event) {
        if (event.target.matches('[data-oils-modal-backdrop]')) closeOilsReportsModal();
    });
    document.addEventListener('keydown', function (event) {
        if (event.key === 'Escape' && host()?.children.length) closeOilsReportsModal();
    });
})();
