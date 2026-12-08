async function fetchDriverTelegramProfile(source, signal, cachedOnly = true) {
    const body = new URLSearchParams({plate: source.dataset.plate, cachedOnly});
    if (source.dataset.driverId) body.set('driverId', source.dataset.driverId);
    if (source.dataset.phone) body.set('phone', source.dataset.phone);
    const headers = {Accept: 'application/json'};
    const csrf = document.querySelector('meta[name="_csrf"]');
    if (csrf) headers[document.querySelector('meta[name="_csrf_header"]').content] = csrf.content;
    const response = await fetch(source.dataset.driverProfile, {method: 'POST', headers, body, signal});
    if (!response.ok || response.redirected) throw new Error();
    return response.json();
}

async function loadDriverTelegramProfile(source, output, signal, cachedOnly = true) {
    output.textContent = 'Checking Telegram…';
    try {
        const profile = await fetchDriverTelegramProfile(source, signal, cachedOnly);
        output.textContent = [profile.status, profile.name, profile.username && '@' + profile.username]
            .filter(Boolean).join(' · ');
        const compose = source.querySelector('[data-compose]');
        if (compose && profile.chatUrl?.startsWith('https://t.me/')) {
            compose.href = profile.chatUrl;
            compose.hidden = false;
        }
        if (profile.photo) {
            const image = document.createElement('img');
            image.src = 'data:image/jpeg;base64,' + profile.photo;
            image.alt = '';
            image.className = 'telegram-avatar';
            output.prepend(image);
        }
    } catch {
        output.textContent = 'Could not check this driver. Please try again.';
    }
}

async function checkAssignmentPhone(button, cachedOnly = false) {
    if (button.disabled) return;
    const row = button.closest('tr');
    const status = row.querySelector('.registration-status');
    const account = row.querySelector('.assignment-profile');
    button.disabled = true;
    status.textContent = 'Checking…';
    delete status.dataset.found;
    try {
        const profile = await fetchDriverTelegramProfile(button, undefined, cachedOnly);
        const found = profile.status === 'Telegram account found';
        status.dataset.found = String(found);
        status.textContent = found ? 'Registered' : profile.status === 'Saved Telegram profile' ? 'Previously registered' : profile.status === 'No discoverable Telegram account'
            ? 'Not discoverable' : profile.status || 'Unknown';
        account.textContent = [profile.name, profile.username && '@' + profile.username].filter(Boolean).join(' · ');
        if (profile.photo) {
            const image = document.createElement('img');
            image.src = 'data:image/jpeg;base64,' + profile.photo;
            image.alt = '';
            account.prepend(image);
        }
    } catch {
        status.textContent = 'Lookup unavailable';
        account.replaceChildren();
    } finally {
        button.disabled = false;
    }
}

const observeAssignmentPhones = (() => {
    const pending = new Set();
    let checking = false;
    const observer = new IntersectionObserver(async entries => {
        for (const entry of entries) {
            if (entry.isIntersecting && entry.target.isConnected) pending.add(entry.target);
            else pending.delete(entry.target);
        }
        if (checking) return;
        checking = true;
        while (pending.size) {
            const [button] = pending;
            pending.delete(button);
            observer.unobserve(button);
            if (!button.isConnected) continue;
            await checkAssignmentPhone(button, true);
        }
        checking = false;
    });
    return table => {
        observer.disconnect();
        pending.clear();
        table.querySelectorAll('button[data-driver-profile]').forEach(button => observer.observe(button));
    };
})();
document.querySelectorAll('.assignment-table').forEach(observeAssignmentPhones);

document.addEventListener('click', async event => {
    const button = event.target.closest('button[data-driver-profile]');
    if (!button || button.disabled) return;
    if (button.closest('.assignment-table')) return checkAssignmentPhone(button);
    button.disabled = true;
    try {
        await loadDriverTelegramProfile(button, button.nextElementSibling, undefined, false);
    } finally {
        button.disabled = false;
    }
});

async function loadReminderMessageLink(slot, signal) {
    try {
        const response = await fetch(slot.dataset.messageLocation, {signal, cache: 'no-store'});
        if (!response.ok || response.redirected) throw new Error();
        const location = await response.json();
        if (!(Number.isSafeInteger(location?.peer) && location.peer > 0 &&
              Number.isSafeInteger(location?.message) && location.message > 0)) {
            slot.textContent = 'Telegram message link unavailable for this delivery.';
            return;
        }
        const link = document.createElement('a');
        link.className = 'history-row-action';
        link.href = 'https://web.telegram.org/k/#' + location.peer + '?message=' + location.message;
        link.textContent = 'Open sent message';
        link.title = 'Open in Telegram Web using the reminder sender’s account';
        link.target = '_blank';
        link.rel = 'noopener noreferrer';
        slot.replaceChildren(link);
    } catch {
        if (!signal.aborted) slot.textContent = 'Could not load the Telegram message link.';
    }
}
