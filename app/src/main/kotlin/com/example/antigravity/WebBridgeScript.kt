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
        })();
    """.trimIndent()
}
