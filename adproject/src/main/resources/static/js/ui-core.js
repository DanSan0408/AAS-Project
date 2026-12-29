/*
 * Route progress: a thin bar across the top while the next page loads, so a click on a link or a form
 * submit gives immediate feedback instead of a frozen page. Pure transform animation (see css/ui-core.css).
 * It ignores new-tab links, downloads, other sites and in-page anchors, and clears itself when the page is shown
 * again from the back/forward cache or after a safety timeout (a cancelled navigation must not leave it running).
 */
(function () {
    'use strict';

    var SAFETY_MS = 12000;
    var SKELETON_DELAY_MS = 250;
    var bar = null;
    var skeleton = null;
    var skeletonTimer = null;
    var safety = null;

    function ensureBar() {
        if (!bar) {
            bar = document.createElement('div');
            bar.className = 'ui-route-progress';
            bar.setAttribute('aria-hidden', 'true');
            document.body.appendChild(bar);
        }
        return bar;
    }

    function ensureSkeleton() {
        if (!skeleton) {
            skeleton = document.createElement('div');
            skeleton.className = 'ui-page-skeleton';
            skeleton.setAttribute('aria-hidden', 'true');
            skeleton.innerHTML =
                '<div class="ui-page-skeleton-inner">' +
                    '<div class="ui-skeleton ui-page-skeleton-header"></div>' +
                    '<div class="ui-page-skeleton-grid">' +
                        '<div class="ui-page-skeleton-block">' +
                            '<div class="ui-skeleton ui-skeleton-line short"></div>' +
                            '<div class="ui-skeleton ui-skeleton-line"></div>' +
                            '<div class="ui-skeleton ui-skeleton-line medium"></div>' +
                        '</div>' +
                        '<div class="ui-page-skeleton-block">' +
                            '<div class="ui-skeleton ui-skeleton-line medium"></div>' +
                            '<div class="ui-skeleton ui-skeleton-line"></div>' +
                            '<div class="ui-skeleton ui-skeleton-line short"></div>' +
                        '</div>' +
                    '</div>' +
                    '<div class="ui-page-skeleton-block">' +
                        '<div class="ui-skeleton ui-skeleton-line short"></div>' +
                        '<div class="ui-skeleton ui-skeleton-line"></div>' +
                        '<div class="ui-skeleton ui-skeleton-line"></div>' +
                        '<div class="ui-skeleton ui-skeleton-line medium"></div>' +
                    '</div>' +
                '</div>';
            document.body.appendChild(skeleton);
        }
        var main = document.querySelector('.main-content');
        if (main) {
            var rect = main.getBoundingClientRect();
            skeleton.style.left = Math.max(0, Math.round(rect.left)) + 'px';
        } else {
            skeleton.style.left = '0px';
        }
        return skeleton;
    }

    function start() {
        var b = ensureBar();
        b.classList.remove('is-active');
        void b.offsetWidth; // restart the animation if it was already running
        b.classList.add('is-active');
        window.clearTimeout(skeletonTimer);
        skeletonTimer = window.setTimeout(function () {
            ensureSkeleton().classList.add('is-active');
        }, SKELETON_DELAY_MS);
        window.clearTimeout(safety);
        safety = window.setTimeout(done, SAFETY_MS);
    }

    function done() {
        window.clearTimeout(safety);
        window.clearTimeout(skeletonTimer);
        if (bar) {
            bar.classList.remove('is-active');
        }
        if (skeleton) {
            skeleton.classList.remove('is-active');
        }
    }

    function isPlainNavigation(link, event) {
        if (event.button !== 0 || event.metaKey || event.ctrlKey || event.shiftKey || event.altKey) {
            return false;
        }
        if ((link.target && link.target !== '_self') || link.hasAttribute('download')) {
            return false;
        }
        var raw = link.getAttribute('href') || '';
        if (raw === '' || raw.charAt(0) === '#' || /^(mailto:|tel:|javascript:)/i.test(raw)) {
            return false;
        }
        var url;
        try {
            url = new URL(link.href, window.location.href);
        } catch (e) {
            return false;
        }
        if (url.origin !== window.location.origin) {
            return false;
        }
        return !(url.pathname === window.location.pathname && url.search === window.location.search && url.hash);
    }

    document.addEventListener('click', function (event) {
        var link = event.target.closest ? event.target.closest('a[href]') : null;
        if (link && isPlainNavigation(link, event)) {
            // Other handlers (for example a confirm prompt) may cancel the click; look after they have run.
            window.setTimeout(function () {
                if (!event.defaultPrevented) {
                    start();
                }
            }, 0);
        }
    });

    document.addEventListener('submit', function (event) {
        window.setTimeout(function () {
            if (!event.defaultPrevented) {
                start();
            }
        }, 0);
    });

    window.addEventListener('pageshow', done);
})();

/*
 * Automatic Image Lazy Loading, Section Reveal & Reusable Skeleton Helper
 */
(function () {
    'use strict';

    function initLazyImages() {
        var imgs = document.querySelectorAll('img:not([loading])');
        imgs.forEach(function (img) {
            // Keep above-the-fold header/sidebar logos eager
            if (img.closest('.header, .sidebar, .auth-container')) {
                img.decoding = 'async';
                return;
            }
            img.loading = 'lazy';
            img.decoding = 'async';
            if (!img.complete) {
                img.classList.add('ui-img-loading');
                img.addEventListener('load', function () {
                    img.classList.remove('ui-img-loading');
                    img.classList.add('ui-img-loaded');
                }, { once: true });
            }
        });
    }

    function initLazySections() {
        var sections = document.querySelectorAll('[data-lazy-section]');
        if (!sections.length) return;
        if (!('IntersectionObserver' in window)) {
            sections.forEach(function (el) { el.classList.add('is-visible'); });
            return;
        }
        var observer = new IntersectionObserver(function (entries, obs) {
            entries.forEach(function (entry) {
                if (entry.isIntersecting) {
                    entry.target.classList.add('is-visible');
                    obs.unobserve(entry.target);
                }
            });
        }, { rootMargin: '80px 0px' });
        sections.forEach(function (el) { observer.observe(el); });
    }

    window.IAMSUI = window.IAMSUI || {};
    window.IAMSUI.renderSkeleton = function (container, rows) {
        if (!container) return;
        var count = rows || 3;
        var html = '';
        for (var i = 0; i < count; i++) {
            html += '<div class="ui-skeleton ui-skeleton-line ' + (i % 2 === 0 ? 'medium' : 'short') + '" aria-hidden="true"></div>';
        }
        container.innerHTML = html;
    };

    if (document.readyState === 'loading') {
        document.addEventListener('DOMContentLoaded', function () {
            initLazyImages();
            initLazySections();
        });
    } else {
        initLazyImages();
        initLazySections();
    }
})();

/*
 * Sub-100ms Navigation: Speculation Rules (Chrome/Edge) + Hover Prefetch Fallback
 */
(function () {
    'use strict';

    if (navigator.connection && navigator.connection.saveData) return;

    var EXCLUDED_RE = /\/(logout|delete|remove|download|file|export|api\/|oauth2\/)/i;

    if (HTMLScriptElement.supports && HTMLScriptElement.supports('speculationrules')) {
        var rule = document.createElement('script');
        rule.type = 'speculationrules';
        rule.textContent = JSON.stringify({
            prerender: [{
                where: {
                    and: [
                        { href_matches: '/*' },
                        { not: { href_matches: '/logout*' } },
                        { not: { href_matches: '/*/delete*' } },
                        { not: { href_matches: '/*/file*' } },
                        { not: { href_matches: '/*/download*' } },
                        { not: { href_matches: '/api/*' } },
                        { not: { href_matches: '/oauth2/*' } },
                        { not: { selector_matches: '[target="_blank"], [download], [data-no-prefetch]' } }
                    ]
                },
                eagerness: 'moderate'
            }]
        });
        document.head.appendChild(rule);
        return;
    }

    var prefetched = Object.create(null);
    document.addEventListener('pointerenter', function (event) {
        var link = event.target && event.target.closest ? event.target.closest('a[href]') : null;
        if (!link || (link.target && link.target !== '_self') || link.hasAttribute('download')) return;
        var href = link.href;
        if (!href || prefetched[href] || href === window.location.href) return;
        try {
            var url = new URL(href, window.location.href);
            if (url.origin !== window.location.origin || EXCLUDED_RE.test(url.pathname)) return;
        } catch (_) {
            return;
        }
        prefetched[href] = true;
        var el = document.createElement('link');
        el.rel = 'prefetch';
        el.as = 'document';
        el.href = href;
        document.head.appendChild(el);
    }, true);
})();
