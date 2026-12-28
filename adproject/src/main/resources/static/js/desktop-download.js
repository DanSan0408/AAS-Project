(function () {
    function detectPlatform() {
        const ua = (navigator.userAgentData && navigator.userAgentData.platform) || navigator.platform || navigator.userAgent || '';
        const lower = ua.toLowerCase();
        if (lower.includes('mac')) return { label: 'Download for macOS', icon: 'fab fa-apple' };
        if (lower.includes('win')) return { label: 'Download for Windows', icon: 'fab fa-windows' };
        if (lower.includes('linux')) return { label: 'Download for Linux', icon: 'fab fa-linux' };
        return { label: 'Download Desktop App', icon: 'fas fa-desktop' };
    }

    function initDesktopDownloadButtons() {
        const buttons = document.querySelectorAll('[data-desktop-download]');
        if (!buttons.length) return;

        // Hide when already running inside the Tauri desktop shell
        if (window.__TAURI__ || window.__TAURI_INTERNALS__) {
            buttons.forEach(function (el) { el.style.display = 'none'; });
            return;
        }

        const platform = detectPlatform();
        buttons.forEach(function (btn) {
            const labelEl = btn.querySelector('[data-desktop-label]');
            const iconEl = btn.querySelector('[data-desktop-icon]');
            if (labelEl) labelEl.textContent = platform.label;
            if (iconEl) iconEl.className = platform.icon;
        });
    }

    if (document.readyState === 'loading') {
        document.addEventListener('DOMContentLoaded', initDesktopDownloadButtons);
    } else {
        initDesktopDownloadButtons();
    }
})();
