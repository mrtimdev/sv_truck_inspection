async function fetchDriverTelegramProfile(source, signal) {
    const body = new URLSearchParams({plate: source.dataset.plate});
    if (source.dataset.driverId) body.set('driverId', source.dataset.driverId);
    const headers = {Accept: 'application/json'};
    const csrf = document.querySelector('meta[name="_csrf"]');
    if (csrf) headers[document.querySelector('meta[name="_csrf_header"]').content] = csrf.content;
    const response = await fetch(source.dataset.driverProfile, {method: 'POST', headers, body, signal});
    if (!response.ok || response.redirected) throw new Error();
    return response.json();
}

async function loadDriverTelegramProfile(source, output, signal) {
    output.textContent = 'Checking Telegram…';
    try {
        const profile = await fetchDriverTelegramProfile(source, signal);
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

document.addEventListener('click', async event => {
    const button = event.target.closest('button[data-driver-profile]');
    if (!button || button.disabled) return;
    button.disabled = true;
    try {
        await loadDriverTelegramProfile(button, button.nextElementSibling);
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
