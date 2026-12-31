(function () {
    function detectPlatform() {
        const ua = (navigator.userAgentData && navigator.userAgentData.platform) || navigator.platform || navigator.userAgent || '';
        const lower = ua.toLowerCase();
        if (lower.includes('mac')) {
            return { key: 'mac', label: 'macOS App', sub: 'Drag to Applications', badge: '.dmg', icon: 'fab fa-apple' };
        }
        if (lower.includes('win')) {
            return { key: 'win', label: 'Windows App', sub: 'Direct setup installer', badge: '.exe', icon: 'fab fa-windows' };
        }
        if (lower.includes('linux')) {
            return { key: 'linux', label: 'Linux App', sub: 'Portable desktop app', badge: '.AppImage', icon: 'fab fa-linux' };
        }
        return { key: 'mac', label: 'Desktop App', sub: 'Direct installer', badge: 'App', icon: 'fas fa-desktop' };
    }

    function initDesktopDownloadButtons() {
        const containers = document.querySelectorAll('[data-desktop-download]');
        if (!containers.length) return;

        // Hide when already running inside the Tauri desktop shell
        if (window.__TAURI__ || window.__TAURI_INTERNALS__) {
            containers.forEach(function (el) { el.style.display = 'none'; });
            return;
        }

        const platform = detectPlatform();
        const directUrl = '/desktop/download/' + platform.key;

        containers.forEach(function (container) {
            const link = container.tagName === 'A' ? container : container.querySelector('a[href]');
            const labelEl = container.querySelector('[data-desktop-label]');
            const subEl = container.querySelector('[data-desktop-sub]');
            const badgeEl = container.querySelector('[data-desktop-badge]');
            const iconEl = container.querySelector('[data-desktop-icon]');
            if (labelEl) labelEl.textContent = platform.label;
            if (subEl) subEl.textContent = platform.sub;
            if (badgeEl) badgeEl.textContent = platform.badge;
            if (iconEl) iconEl.className = platform.icon;
            if (link) {
                link.setAttribute('href', directUrl);
                link.removeAttribute('target');
                link.setAttribute('download', '');
            }
        });

        fetch('/desktop/status', { headers: { Accept: 'application/json' } })
            .then(function (res) { return res.ok ? res.json() : null; })
            .then(function (status) {
                if (!status || !status[platform.key] || !status[platform.key].available) {
                    containers.forEach(function (container) {
                        const link = container.tagName === 'A' ? container : container.querySelector('a[href]');
                        const subEl = container.querySelector('[data-desktop-sub]');
                        const badgeEl = container.querySelector('[data-desktop-badge]');
                        if (subEl) subEl.textContent = 'Build in progress';
                        if (badgeEl) badgeEl.textContent = 'Soon';
                        if (link) {
                            link.classList.add('is-unavailable');
                            link.setAttribute('aria-disabled', 'true');
                            link.addEventListener('click', function (e) { e.preventDefault(); });
                        }
                    });
                }
            })
            .catch(function () {});
    }

    if (document.readyState === 'loading') {
        document.addEventListener('DOMContentLoaded', initDesktopDownloadButtons);
    } else {
        initDesktopDownloadButtons();
    }
})();
