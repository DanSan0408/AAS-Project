(function () {
    function detectPlatform() {
        const ua = (navigator.userAgentData && navigator.userAgentData.platform) || navigator.platform || navigator.userAgent || '';
        const lower = ua.toLowerCase();
        if (lower.includes('mac')) {
            return { key: 'mac', label: 'Download for macOS', icon: 'fab fa-apple', exts: ['.dmg'] };
        }
        if (lower.includes('win')) {
            return { key: 'win', label: 'Download for Windows', icon: 'fab fa-windows', exts: ['.msi', '-setup.exe', '.exe'] };
        }
        if (lower.includes('linux')) {
            return { key: 'linux', label: 'Download for Linux', icon: 'fab fa-linux', exts: ['.appimage', '.deb'] };
        }
        return { key: 'other', label: 'Download Desktop App', icon: 'fas fa-desktop', exts: [] };
    }

    function extractRepoFromUrl(url) {
        try {
            const parsed = new URL(url);
            if (parsed.hostname !== 'github.com') return null;
            const parts = parsed.pathname.split('/').filter(Boolean);
            if (parts.length >= 2) return parts[0] + '/' + parts[1];
        } catch (_) {}
        return null;
    }

    async function resolveDirectAssetUrl(releasesUrl, platform) {
        if (!platform.exts.length) return null;
        const repo = extractRepoFromUrl(releasesUrl);
        if (!repo) return null;
        const controller = new AbortController();
        const timer = setTimeout(() => controller.abort(), 4000);
        try {
            const res = await fetch('https://api.github.com/repos/' + repo + '/releases/latest', {
                headers: { Accept: 'application/vnd.github+json' },
                signal: controller.signal
            });
            if (!res.ok) return null;
            const data = await res.json();
            const assets = Array.isArray(data.assets) ? data.assets : [];
            for (const ext of platform.exts) {
                const match = assets.find(a => a && typeof a.name === 'string' && a.name.toLowerCase().endsWith(ext) && !a.name.toLowerCase().endsWith('.sig'));
                if (match && match.browser_download_url) {
                    return match.browser_download_url;
                }
            }
        } catch (_) {
            return null;
        } finally {
            clearTimeout(timer);
        }
        return null;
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
        containers.forEach(function (container) {
            const link = container.tagName === 'A' ? container : container.querySelector('a[href]');
            const labelEl = container.querySelector('[data-desktop-label]');
            const iconEl = container.querySelector('[data-desktop-icon]');
            if (labelEl) labelEl.textContent = platform.label;
            if (iconEl) iconEl.className = platform.icon;
            if (!link) return;

            link.addEventListener('click', async function (event) {
                const fallbackUrl = link.getAttribute('href');
                if (!fallbackUrl || !platform.exts.length) return;
                event.preventDefault();
                const originalText = labelEl ? labelEl.textContent : '';
                if (labelEl) labelEl.textContent = 'Preparing download...';
                const directUrl = await resolveDirectAssetUrl(fallbackUrl, platform);
                if (labelEl) labelEl.textContent = originalText;
                if (directUrl) {
                    window.location.href = directUrl;
                } else {
                    window.open(fallbackUrl, '_blank', 'noopener,noreferrer');
                }
            });
        });
    }

    if (document.readyState === 'loading') {
        document.addEventListener('DOMContentLoaded', initDesktopDownloadButtons);
    } else {
        initDesktopDownloadButtons();
    }
})();
