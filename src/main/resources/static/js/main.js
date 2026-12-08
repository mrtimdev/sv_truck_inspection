document.addEventListener("DOMContentLoaded", function () {

    // Ajax filters and pagination can change the URL after the header was rendered.
    for (const link of document.querySelectorAll('.header-languages a[data-language]')) {
        const syncLanguageLink = () => {
            const url = new URL(window.location.href);
            url.searchParams.set('lang', link.dataset.language);
            link.href = url.href;
        };
        syncLanguageLink();
        for (const event of ['focus', 'pointerdown', 'contextmenu', 'click', 'auxclick']) {
            link.addEventListener(event, syncLanguageLink);
        }
    }

    const sidebar = document.getElementById("sidebar");
    const toggleBtn = document.getElementById("sidebarToggle");
    const overlay = document.getElementById('sidebarOverlay');
    const mainContent = document.getElementById('main-content');
    const root = document.documentElement;
    const sidebarPanel = sidebar?.querySelector('.sidebar-panel');

    const header = document.getElementById('header');
    if (header && sidebar) {
        const alignSidebar = () => {
            const bottom = Math.max(0, header.getBoundingClientRect().bottom);
            sidebar.style.setProperty('--header-bottom', bottom + 'px');
        };
        alignSidebar();
        window.addEventListener('scroll', alignSidebar, { passive: true });
        window.addEventListener('resize', alignSidebar);
    }

    if (sidebar && sidebarPanel && toggleBtn && mainContent) {
        const desktop = window.matchMedia('(min-width: 640px)');
        // Native resizing writes an inline width. Keep that expanded width separate from animated geometry.
        const rememberWidth = () => {
            const width = parseFloat(sidebar.style.width);
            if (!Number.isFinite(width)) return;
            const expanded = Math.min(380, Math.max(300, width));
            if (width !== expanded) sidebar.style.width = expanded + 'px';
            const style = document.documentElement.style;
            if (style.getPropertyValue('--admin-sidebar-width') === expanded + 'px') return;
            style.setProperty('--admin-sidebar-width', expanded + 'px');
            try { localStorage.setItem('adminSidebarWidth', String(expanded)); } catch { /* Session-only width. */ }
        };
        new MutationObserver(rememberWidth).observe(sidebar, {attributes:true, attributeFilter:['style']});

        const tip = document.createElement('div');
        tip.className = 'sidebar-menu-tip';
        tip.hidden = true;
        tip.setAttribute('aria-hidden', 'true');
        document.body.append(tip);
        const hideTip = () => { tip.hidden = true; };
        for (const link of sidebarPanel.querySelectorAll('nav a, #theme-toggle')) {
            const showTip = () => {
                if (!desktop.matches || toggleBtn.getAttribute('aria-expanded') === 'true') return;
                tip.textContent = link.textContent.trim();
                const bounds = link.getBoundingClientRect();
                tip.hidden = false;
                tip.style.left = sidebar.getBoundingClientRect().right + 8 + 'px';
                const half = tip.offsetHeight / 2;
                tip.style.top = Math.max(half, Math.min(innerHeight - half, bounds.top + bounds.height / 2)) + 'px';
            };
            link.addEventListener('pointerenter', showTip);
            link.addEventListener('pointerleave', hideTip);
            link.addEventListener('focus', showTip);
            link.addEventListener('blur', hideTip);
        }
        sidebarPanel.addEventListener('scroll', () => {
            const focused = sidebarPanel.contains(document.activeElement) && document.activeElement;
            if (!focused || tip.hidden || focused.textContent.trim() !== tip.textContent) return hideTip();
            const bounds = focused.getBoundingClientRect();
            const panel = sidebarPanel.getBoundingClientRect();
            if (bounds.bottom <= panel.top || bounds.top >= panel.bottom) return hideTip();
            tip.style.top = bounds.top + bounds.height / 2 + 'px';
        }, {passive:true});
        window.addEventListener('resize', hideTip);
        // Filters and pagination share a menu page. Desktop rail and expanded views have different row heights.
        const scrollKey = mode => 'adminSidebarScroll.' + mode + ':' + location.pathname;
        const scrollPositions = new Map();
        let scrollMode;
        const saveSidebarScroll = () => {
            if (!scrollMode) return;
            const top = sidebarPanel.scrollTop;
            scrollPositions.set(scrollMode, top);
            try { sessionStorage.setItem(scrollKey(scrollMode), String(top)); } catch { /* In-memory fallback. */ }
        };
        const restoreSidebarScroll = mode => {
            scrollMode = mode;
            let saved = scrollPositions.get(mode);
            try {
                const stored = sessionStorage.getItem(scrollKey(mode));
                if (stored !== null) saved = Number(stored);
            } catch { /* Use the in-memory position. */ }
            sidebarPanel.scrollTo({
                top: Number.isFinite(saved) && saved >= 0 ? saved : sidebarPanel.scrollTop,
                behavior: 'instant'
            });
        };

        const centerActiveLink = () => {
            const active = sidebarPanel.querySelector('a.active-menu');
            if (!active || !active.getClientRects().length) return;
            // Measure the link in its natural row even when its group has pinned it to the top.
            const item = active.closest('li');
            item.style.position = 'static';
            const bounds = active.getBoundingClientRect();
            item.style.removeProperty('position');
            const viewportTop = sidebarPanel.getBoundingClientRect().top + sidebarPanel.clientTop;
            const centered = sidebarPanel.scrollTop + bounds.top - viewportTop
                + (bounds.height - sidebarPanel.clientHeight) / 2;
            const target = Math.max(0, Math.min(centered, sidebarPanel.scrollHeight - sidebarPanel.clientHeight));
            if (Math.abs(target - sidebarPanel.scrollTop) > 1) {
                sidebarPanel.scrollTo({
                    top: target,
                    behavior: window.matchMedia('(prefers-reduced-motion: reduce)').matches ? 'instant' : 'smooth'
                });
            }
        };
        window.addEventListener('pagehide', saveSidebarScroll);
        const setSidebarOpen = (open, animate) => {
            const nextMode = desktop.matches ? (open ? 'expanded' : 'rail') : 'mobile';
            if (animate && nextMode !== scrollMode) saveSidebarScroll();
            hideTip();
            document.body.classList.toggle('sidebar-motion', animate);
            document.body.classList.toggle('mobile-sidebar-open', !desktop.matches && open);
            if (desktop.matches && animate) {
                root.classList.toggle('sidebar-expanded', open);
                try { localStorage.setItem('sidebarOpen', String(open)); } catch { /* Session-only preference. */ }
            }
            overlay?.classList.toggle('active', open && !desktop.matches);
            sidebar.inert = !desktop.matches && !open;
            toggleBtn.setAttribute('aria-expanded', String(open));
            if (!animate || scrollMode !== nextMode) {
                restoreSidebarScroll(nextMode);
            }
        };

        const restoreSidebar = () => setSidebarOpen(desktop.matches && root.classList.contains('sidebar-expanded'), false);
        // Filters, language and pagination may change the query without changing the menu page.
        const enterPage = (navigationType = 'navigate') => {
            restoreSidebar();
            let changed = true;
            try {
                changed = sessionStorage.getItem('adminSidebarPage') !== location.pathname;
                sessionStorage.setItem('adminSidebarPage', location.pathname);
            } catch { /* Navigation type still distinguishes reloads without storage. */ }
            if (changed && navigationType === 'navigate') centerActiveLink();
        };
        enterPage(performance.getEntriesByType('navigation')[0]?.type);
        window.addEventListener('pageshow', event => {
            if (!event.persisted) return;
            try {
                root.classList.toggle('sidebar-expanded', localStorage.getItem('sidebarOpen') === 'true');
                const width = Number(localStorage.getItem('adminSidebarWidth'));
                if (width >= 300 && width <= 380) {
                    sidebar.style.removeProperty('width');
                    root.style.setProperty('--admin-sidebar-width', width + 'px');
                }
            } catch { /* Retain the restored document's state. */ }
            enterPage('back_forward');
        });
        desktop.addEventListener('change', restoreSidebar);
        toggleBtn.addEventListener('click', () => setSidebarOpen(toggleBtn.getAttribute('aria-expanded') !== 'true', true));
        overlay?.addEventListener('click', () => setSidebarOpen(false, true));
        document.addEventListener('keydown', event => {
            if (event.key === 'Escape') hideTip();
            if (event.key === 'Escape' && toggleBtn.getAttribute('aria-expanded') === 'true' && !document.querySelector('dialog[open]')) {
                if (sidebar.contains(document.activeElement)) toggleBtn.focus({preventScroll: true});
                setSidebarOpen(false, true);
            }
        });
    }

});



$(document).on('change', '#checkAll', function() {
    $('.rowCheckbox').prop('checked', this.checked);
    updateSelectedCount();
});

// Individual checkbox change
$(document).on('change', '.rowCheckbox', function() {
    var allChecked = $('.rowCheckbox:checked').length === $('.rowCheckbox').length;
    $('#checkAll').prop('checked', allChecked);
    updateSelectedCount();
});

// Update selected count and button state
function updateSelectedCount() {
    const count = $('.rowCheckbox:checked').length;
    $('#selectedCount').text(count);
    $('#bulkDeleteBtn').prop('disabled', count === 0);
    $('#bulkDeleteBtn').toggleClass('opacity-50 cursor-not-allowed', count === 0);
}

// =====================
// Ripple Effect on Buttons
// =====================
document.querySelectorAll(".btn-ripple").forEach(button => {
    button.addEventListener("click", function (e) {
        const circle = document.createElement("span");
        const diameter = Math.max(this.clientWidth, this.clientHeight);
        const radius = diameter / 2;

        circle.style.width = circle.style.height = `${diameter}px`;
        circle.style.left = `${e.clientX - this.offsetLeft - radius}px`;
        circle.style.top = `${e.clientY - this.offsetTop - radius}px`;
        circle.classList.add("ripple");

        const ripple = this.getElementsByClassName("ripple")[0];
        if (ripple) ripple.remove();

        this.appendChild(circle);
    });
});



function statusFormat(status) {
    if (!status) return "";

    switch (status) {
        case "APPROVED":
            return `<span class="px-2 py-1 text-xs font-medium text-white bg-green-500 rounded-md">
                        Approved
                    </span>`;
        case "REJECTED":
            return `<span class="px-2 py-1 text-xs font-medium text-white bg-red-500 rounded-md">
                        Rejected
                    </span>`;
        case "PENDING":
            return `<span class="px-2 py-1 text-xs font-medium text-white bg-yellow-500 rounded-md">
                        Pending
                    </span>`;
        case "CANCELLED":
            return `<span class="px-2 py-1 text-xs font-medium text-white bg-gray-400 rounded-md">
                        Cancelled
                    </span>`;
        case "INREVIEW":
            return `<span class="px-2 py-1 text-xs font-medium text-white bg-blue-500 rounded-md">
                        In Review
                    </span>`;
        default:
            return `<span class="px-2 py-1 text-xs font-medium text-gray-700 bg-gray-200 rounded-md">
                        ${status}
                    </span>`;
    }
}

function formatDate(dateStr, options = { showTime: false, showAgo: false }) {
    if (!dateStr) return "";

    const date = new Date(dateStr);

    let formatted = date.toLocaleDateString("en-GB", {  
        year: "numeric",
        month: "short",
        day: "2-digit"
    });

    if (options.showTime) {
        const time = date.toLocaleTimeString("en-GB", {
            hour: "2-digit",
            minute: "2-digit",
            second: "2-digit",
            hour12: true
        });
        formatted += `, ${time}`;
    }

    if (options.showAgo) {
        formatted += ` ${dayjs(dateStr).fromNow()}`;
    }

    return formatted;
}
