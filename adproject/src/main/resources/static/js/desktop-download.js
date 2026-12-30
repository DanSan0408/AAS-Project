(function () {
    function detectPlatform() {
        const ua = (navigator.userAgentData && navigator.userAgentData.platform) || navigator.platform || navigator.userAgent || '';
        const lower = ua.toLowerCase();
        if (lower.includes('mac')) {
            return { key: 'mac', label: 'Download for macOS (.dmg)', icon: 'fab fa-apple' };
        }
        if (lower.includes('win')) {
            return { key: 'win', label: 'Download for Windows (.exe)', icon: 'fab fa-windows' };
        }
        if (lower.includes('linux')) {
            return { key: 'linux', label: 'Download for Linux', icon: 'fab fa-linux' };
        }
        return { key: 'mac', label: 'Download Desktop App', icon: 'fas fa-desktop' };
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
            const iconEl = container.querySelector('[data-desktop-icon]');
            if (labelEl) labelEl.textContent = platform.label;
            if (iconEl) iconEl.className = platform.icon;
            if (link) {
                link.setAttribute('href', directUrl);
                link.removeAttribute('target');
                link.setAttribute('download', '');
            }
        });

        // Hide button cleanly if the installer for this OS has not been uploaded yet
        fetch('/desktop/status', { headers: { Accept: 'application/json' } })
            .then(function (res) { return res.ok ? res.json() : null; })
            .then(function (status) {
                if (!status || !status[platform.key] || !status[platform.key].available) {
                    containers.forEach(function (container) {
                        const link = container.tagName === 'A' ? container : container.querySelector('a[href]');
                        const labelEl = container.querySelector('[data-desktop-label]');
                        if (link) {
                            link.addEventListener('click', function (e) {
                                e.preventDefault();
                                alert('The ' + platform.label.replace('Download for ', '') + ' installer has not been uploaded yet. Ask your Super Admin to upload it under System Monitoring.');
                            });
                        }
                        if (labelEl) labelEl.textContent = platform.label + ' (Soon)';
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
