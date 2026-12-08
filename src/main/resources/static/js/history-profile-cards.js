const observeProfileCards = (() => {
    const cache = new Map();
    const pending = new Set();
    let running = false;
    let nextLookup = 0;

    function render(card, profile) {
        const found = profile.status === 'Telegram account found' || profile.status === 'Saved Telegram profile';
        card.dataset.state = found ? 'found' : 'unavailable';
        const name = card.querySelector('strong');
        name.textContent = found ? profile.name || 'Telegram account' : 'Current driver';
        const caption = card.querySelector('small');
        caption.textContent = found ? (profile.username ? '@' + profile.username : 'Open chat') : profile.status;
        if (profile.status === 'Saved Telegram profile') caption.textContent += ' · Saved';
        if (found && profile.chatUrl?.startsWith('https://t.me/')) {
            const link = document.createElement('a');
            link.href = profile.chatUrl;
            link.target = '_blank';
            link.rel = 'noopener noreferrer';
            link.textContent = caption.textContent;
            caption.replaceChildren(link);
        }
        if (found) {
            const avatar = card.querySelector('.card-avatar');
            if (profile.photo) {
                const image = new Image();
                image.alt = '';
                image.src = 'data:image/jpeg;base64,' + profile.photo;
                avatar.replaceChildren(image);
            } else {
                avatar.textContent = Array.from(profile.name || profile.username || 'T')[0];
            }
        }
    }

    async function drain() {
        if (running) return;
        running = true;
        try {
            while (pending.size) {
                const card = pending.values().next().value;
                pending.delete(card);
                if (!card.isConnected || !card.getClientRects().length || card.dataset.state !== 'loading') continue;
                const plate = card.dataset.plate;
                let entry = cache.get(plate);
                if (!entry || entry.expires <= Date.now()) {
                    const wait = nextLookup - Date.now();
                    if (wait > 0) await new Promise(resolve => setTimeout(resolve, wait));
                    if (!card.isConnected || !card.getClientRects().length || card.dataset.state !== 'loading') continue;
                    let profile;
                    try {
                        profile = await fetchDriverTelegramProfile(card);
                    } catch {
                        profile = {status: 'Profile unavailable'};
                    }
                    nextLookup = Date.now() + 3100;
                    entry = {profile, expires: Date.now() + 60000};
                    if (cache.size >= 128) cache.delete(cache.keys().next().value);
                    cache.set(plate, entry);
                }
                for (const match of document.querySelectorAll('.driver-profile-card[data-state="loading"]')) {
                    if (match.dataset.plate === plate) render(match, entry.profile);
                }
            }
        } finally {
            running = false;
        }
    }

    return root => {
        const observer = new IntersectionObserver(entries => {
            if (!root.isConnected) { observer.disconnect(); return; }
            for (const entry of entries) {
                if (entry.isIntersecting && entry.target.dataset.state === 'loading') {
                    pending.add(entry.target);
                } else {
                    pending.delete(entry.target);
                }
            }
            drain();
        });
        root.querySelectorAll('.driver-profile-card').forEach(card => observer.observe(card));
    };
})();
