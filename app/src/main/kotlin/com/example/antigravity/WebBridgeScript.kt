package com.example.antigravity

object WebBridgeScript {

    /**
     * Injected into WebView pages to:
     * 1. Polyfill/bridge Web Notification API & ServiceWorkerRegistration.showNotification to Android system notifications.
     * 2. Provide smart background fallback alerts when the page title or DOM indicates an approval/attention prompt.
     * 3. Support blob:/data: URL file downloads via the AndroidBridge.
     */
    val NOTIFICATION_AND_DOWNLOAD_SHIM_JS: String = """
        (function() {
            if (window.__agNativeBridgeInstalled) return;
            window.__agNativeBridgeInstalled = true;

            var bridge = window.AntigravityNative;
            if (!bridge) return;

            // Track background flag synced from Kotlin lifecycle
            if (typeof window.__agInBackground === 'undefined') {
                window.__agInBackground = false;
            }

            // 1. Bridge window.Notification -> Android System Notification
            try {
                var NativeNotification = function(title, options) {
                    options = options || {};
                    this.title = String(title || 'Antigravity');
                    this.body = String(options.body || '');
                    this.tag = String(options.tag || '');
                    this.icon = options.icon || '';
                    this.data = options.data || null;
                    this.onclick = null;
                    this.onclose = null;
                    this.onerror = null;
                    this.onshow = null;
                    try {
                        bridge.notify(this.title, this.body, this.tag, 'web_api');
                    } catch (e) {}
                };
                NativeNotification.prototype.close = function() {};
                NativeNotification.prototype.addEventListener = function() {};
                NativeNotification.prototype.removeEventListener = function() {};
                NativeNotification.prototype.dispatchEvent = function() { return true; };

                Object.defineProperty(NativeNotification, 'permission', {
                    get: function() {
                        try {
                            return bridge.getNotificationPermission() || 'default';
                        } catch (e) {
                            return 'default';
                        }
                    },
                    configurable: true
                });

                NativeNotification.requestPermission = function(callback) {
                    try {
                        bridge.requestNotificationPermission();
                    } catch (e) {}
                    var result = 'granted';
                    try {
                        result = bridge.getNotificationPermission() || 'granted';
                    } catch (e) {}
                    if (typeof callback === 'function') {
                        try { callback(result); } catch (e) {}
                    }
                    return Promise.resolve(result);
                };

                Object.defineProperty(window, 'Notification', {
                    value: NativeNotification,
                    writable: true,
                    configurable: true
                });
            } catch (e) {}

            // 2. Bridge ServiceWorkerRegistration.showNotification -> Android System Notification
            try {
                if (typeof ServiceWorkerRegistration !== 'undefined' && ServiceWorkerRegistration.prototype) {
                    var origShow = ServiceWorkerRegistration.prototype.showNotification;
                    ServiceWorkerRegistration.prototype.showNotification = function(title, options) {
                        options = options || {};
                        try {
                            bridge.notify(
                                String(title || 'Antigravity'),
                                String(options.body || ''),
                                String(options.tag || ''),
                                'sw_api'
                            );
                        } catch (e) {}
                        if (typeof origShow === 'function') {
                            try { return origShow.apply(this, arguments); } catch (e) {}
                        }
                        return Promise.resolve();
                    };
                }
            } catch (e) {}

            // 3. Smart background attention fallback (title + approval/alert prompt observer)
            var lastFallbackAt = 0;
            var lastFallbackKey = '';
            var FALLBACK_COOLDOWN_MS = 12000;

            function maybeSendFallback(title, body, key) {
                if (!window.__agInBackground) return;
                try {
                    if (!bridge.isSmartFallbackEnabled()) return;
                } catch (e) {
                    return;
                }
                var now = Date.now();
                if (key === lastFallbackKey && (now - lastFallbackAt) < 30000) return;
                if ((now - lastFallbackAt) < FALLBACK_COOLDOWN_MS) return;
                lastFallbackAt = now;
                lastFallbackKey = key;
                try {
                    bridge.notify(title, body, 'ag_smart_fallback', 'dom_fallback');
                } catch (e) {}
            }

            // 3a. Title change watcher
            var lastTitle = document.title || '';
            var titleAlertRe = /^[\(\[\*•●]\s*\d+|approval|approve|waiting|input needed|action required|ready|completed|finished|审批|确认|等待|完成|待处理/i;

            function checkTitle() {
                var current = document.title || '';
                if (current && current !== lastTitle) {
                    lastTitle = current;
                    if (titleAlertRe.test(current)) {
                        maybeSendFallback('Antigravity 状态更新', current, 'title:' + current);
                    }
                }
            }

            try {
                var titleEl = document.querySelector('title');
                if (titleEl && typeof MutationObserver !== 'undefined') {
                    new MutationObserver(checkTitle).observe(titleEl, {
                        childList: true,
                        characterData: true,
                        subtree: true
                    });
                }
            } catch (e) {}

            // 3b. Throttled DOM watcher for approval / confirmation prompts while in background
            var domTimer = null;
            var approvalBtnRe = /^(approve|allow|allow once|allow always|accept|proceed|run command|confirm|reject|deny|批准|允许|继续执行|确认执行|同意)$/i;

            function scanForApprovalPrompt() {
                domTimer = null;
                if (!window.__agInBackground) return;
                try {
                    if (!bridge.isSmartFallbackEnabled()) return;
                } catch (e) {
                    return;
                }

                // Check alert dialogs / urgent banners
                var dialogs = document.querySelectorAll('[role="alertdialog"], [role="alert"]');
                for (var i = 0; i < dialogs.length; i++) {
                    var d = dialogs[i];
                    if (d.offsetParent === null) continue;
                    var text = (d.innerText || '').trim().replace(/\s+/g, ' ');
                    if (text.length >= 6 && /(approve|allow|permission|confirm|proceed|error|failed|审批|确认|权限|等待|完成)/i.test(text)) {
                        var snippet = text.length > 100 ? text.slice(0, 100) + '…' : text;
                        maybeSendFallback('Antigravity 需要你的注意', snippet, 'dlg:' + snippet.slice(0, 40));
                        return;
                    }
                }

                // Check visible approval action buttons
                var buttons = document.querySelectorAll('button, [role="button"]');
                for (var j = 0; j < buttons.length; j++) {
                    var b = buttons[j];
                    if (b.offsetParent === null || b.disabled) continue;
                    var label = (b.innerText || b.getAttribute('aria-label') || '').trim();
                    if (label.length > 0 && label.length <= 24 && approvalBtnRe.test(label)) {
                        maybeSendFallback(
                            'Antigravity 等待你确认',
                            '检测到待审批操作（' + label + '），点击返回处理',
                            'btn:' + label + ':' + (document.body.innerText || '').length
                        );
                        return;
                    }
                }
            }

            try {
                if (typeof MutationObserver !== 'undefined' && document.documentElement) {
                    new MutationObserver(function() {
                        if (!window.__agInBackground) return;
                        if (domTimer !== null) return;
                        domTimer = setTimeout(scanForApprovalPrompt, 2000);
                    }).observe(document.documentElement, {
                        childList: true,
                        subtree: true
                    });
                }
            } catch (e) {}

            // 4. Helper for blob: URL downloads triggered by WebView DownloadListener
            window.__agDownloadBlob = function(blobUrl, filename, mimeType) {
                try {
                    fetch(blobUrl)
                        .then(function(res) { return res.blob(); })
                        .then(function(blob) {
                            var reader = new FileReader();
                            reader.onloadend = function() {
                                try {
                                    bridge.saveBase64File(
                                        String(reader.result || ''),
                                        String(filename || 'download'),
                                        String(mimeType || blob.type || 'application/octet-stream')
                                    );
                                } catch (e) {}
                            };
                            reader.readAsDataURL(blob);
                        })
                        .catch(function() {});
                } catch (e) {}
            };

            // 5. Smart in-page back handler for mobile edge-swipe gesture navigation
            window.__agHandleBack = function() {
                try {
                    function isVisible(el) {
                        if (!el) return false;
                        var style = window.getComputedStyle(el);
                        if (!style || style.display === 'none' || style.visibility === 'hidden' || parseFloat(style.opacity || '1') < 0.05) {
                            return false;
                        }
                        var rect = el.getBoundingClientRect();
                        return rect.width > 4 && rect.height > 4;
                    }

                    // 5a. Close open modal/dialog/popover/menu first
                    var modals = document.querySelectorAll('[role="dialog"], [aria-modal="true"], [role="menu"]');
                    for (var m = modals.length - 1; m >= 0; m--) {
                        var modal = modals[m];
                        if (!isVisible(modal)) continue;
                        var closeBtn = modal.querySelector('button[aria-label*="close" i], button[aria-label*="关闭"], button[aria-label*="cancel" i], [data-dismiss]');
                        if (closeBtn && isVisible(closeBtn)) {
                            closeBtn.click();
                            return 'closed_modal';
                        }
                        document.dispatchEvent(new KeyboardEvent('keydown', { key: 'Escape', code: 'Escape', keyCode: 27, bubbles: true }));
                        return 'closed_modal';
                    }

                    // 5b. Look for top-left Back button (e.g., '←' arrow next to conversation title)
                    var candidates = document.querySelectorAll('button, [role="button"], a');
                    var backRe = /\b(back|go back|navigate back|previous|return)\b|返回|上一页|arrow_back|west|chevron_left/i;
                    var closeRe = /\b(close|collapse|hide|dismiss)\b|关闭|收起/i;
                    var sidebarRe = /\b(sidebar|menu|drawer|navigation|conversations|projects|inbox)\b|侧边栏|菜单|会话/i;

                    var fallbackTopLeftBtn = null;
                    var sidebarBtn = null;

                    for (var i = 0; i < candidates.length; i++) {
                        var el = candidates[i];
                        if (el.disabled || !isVisible(el)) continue;
                        var rect = el.getBoundingClientRect();
                        // Must be in the top header area on the left side
                        if (rect.top < -4 || rect.top > 110 || rect.left < -4 || rect.left > 110 || rect.width > 120 || rect.height > 96) {
                            continue;
                        }

                        var aria = (el.getAttribute('aria-label') || '').trim();
                        var title = (el.getAttribute('title') || '').trim();
                        var testId = (el.getAttribute('data-testid') || '').trim();
                        var text = (el.innerText || '').trim();
                        var combined = [aria, title, testId, text].join(' ');

                        // Direct match for an explicit Back button
                        if (backRe.test(combined) && !closeRe.test(combined)) {
                            el.click();
                            return 'clicked_back';
                        }

                        // Detect left-pointing SVG/icon button in the very top-left corner (even without aria-label)
                        if (!fallbackTopLeftBtn && rect.left <= 48 && rect.top <= 72 && rect.width <= 64 && rect.height <= 64) {
                            var hasIcon = el.querySelector('svg, mat-icon, span.material-icons, span.material-symbols-outlined, i');
                            if (hasIcon && !closeRe.test(combined)) {
                                var iconText = (hasIcon.textContent || '').trim().toLowerCase();
                                if (iconText.indexOf('arrow_back') !== -1 || iconText.indexOf('west') !== -1 || iconText.indexOf('chevron_left') !== -1 || iconText === '←') {
                                    el.click();
                                    return 'clicked_back';
                                }
                                fallbackTopLeftBtn = el;
                            }
                        }

                        // Candidate for collapsed sidebar / menu button
                        if (!sidebarBtn && sidebarRe.test(combined) && !closeRe.test(combined)) {
                            if (el.getAttribute('aria-expanded') !== 'true') {
                                sidebarBtn = el;
                            }
                        }
                    }

                    // Check if a navigation sidebar/drawer is already visibly open on screen
                    var sidebarOpen = false;
                    var navEls = document.querySelectorAll('nav, aside, [role="navigation"]');
                    for (var n = 0; n < navEls.length; n++) {
                        if (!isVisible(navEls[n])) continue;
                        var nr = navEls[n].getBoundingClientRect();
                        if (nr.left >= -10 && nr.left <= 24 && nr.width >= 180 && nr.height >= window.innerHeight * 0.5) {
                            sidebarOpen = true;
                            break;
                        }
                    }

                    // If sidebar is not open and we have a top-left icon button (like '←' in conversation header), click it
                    if (!sidebarOpen && fallbackTopLeftBtn) {
                        fallbackTopLeftBtn.click();
                        return 'clicked_top_left';
                    }

                    if (!sidebarOpen && sidebarBtn) {
                        return 'has_sidebar_btn';
                    }

                    return 'none';
                } catch (e) {
                    return 'none';
                }
            };

            window.__agOpenSidebarFallback = function() {
                try {
                    var candidates = document.querySelectorAll('button, [role="button"], a');
                    var sidebarRe = /\b(sidebar|menu|drawer|navigation|conversations|projects|inbox)\b|侧边栏|菜单|会话/i;
                    var closeRe = /\b(close|collapse|hide|dismiss)\b|关闭|收起/i;
                    for (var i = 0; i < candidates.length; i++) {
                        var el = candidates[i];
                        if (el.disabled) continue;
                        var rect = el.getBoundingClientRect();
                        if (rect.width <= 4 || rect.height <= 4) continue;
                        if (rect.top < -4 || rect.top > 110 || rect.left < -4 || rect.left > 110) continue;
                        var combined = [
                            el.getAttribute('aria-label') || '',
                            el.getAttribute('title') || '',
                            el.getAttribute('data-testid') || '',
                            el.innerText || ''
                        ].join(' ');
                        if (sidebarRe.test(combined) && !closeRe.test(combined) && el.getAttribute('aria-expanded') !== 'true') {
                            el.click();
                            return 'opened_sidebar';
                        }
                    }
                    return 'none';
                } catch (e) {
                    return 'none';
                }
            };

            // 6. Keep focused input box visible above keyboard / voice IME
            window.__agOnImeShown = function() {
                try {
                    var active = document.activeElement;
                    if (active && (active.tagName === 'TEXTAREA' || active.tagName === 'INPUT' || active.isContentEditable)) {
                        setTimeout(function() {
                            try {
                                active.scrollIntoView({ behavior: 'smooth', block: 'nearest' });
                            } catch (e) {
                                try { active.scrollIntoView(false); } catch (e2) {}
                            }
                        }, 80);
                    }
                } catch (e) {}
            };
        })();
    """.trimIndent()
}
