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

            // 3. Smart task-completion & approval notification engine
            var lastFallbackAt = 0;
            var lastFallbackKey = '';
            var FALLBACK_COOLDOWN_MS = 8000;

            var wasWorking = false;
            var lastNotifiedReply = '';
            var lastSubmittedUserText = '';
            var observedLatestReply = '';
            var observedLatestReplySince = 0;
            var bgSnapshot = null;

            function isEffectivelyBackground() {
                return Boolean(window.__agInBackground || document.hidden);
            }

            function maybeSendAlert(title, body, key, tag, source) {
                if (!isEffectivelyBackground()) return;
                try {
                    if (!bridge.isSmartFallbackEnabled()) return;
                } catch (e) {
                    return;
                }
                var now = Date.now();
                if (key === lastFallbackKey && (now - lastFallbackAt) < 60000) return;
                if ((now - lastFallbackAt) < FALLBACK_COOLDOWN_MS) return;
                lastFallbackAt = now;
                lastFallbackKey = key;
                try {
                    bridge.notify(title, body, tag || 'ag_smart_fallback', source || 'dom_fallback');
                } catch (e) {}
            }

            function isElVisible(el) {
                if (!el) return false;
                var rect = el.getBoundingClientRect();
                if (rect.width <= 2 || rect.height <= 2) return false;
                var style = window.getComputedStyle(el);
                if (!style || style.display === 'none' || style.visibility === 'hidden' || parseFloat(style.opacity || '1') < 0.05) {
                    return false;
                }
                return true;
            }

            // Capture user's outgoing prompt so we never notify on the user's own just-sent message
            function captureComposerText() {
                try {
                    var composer = document.querySelector('textarea, [contenteditable="true"]');
                    if (!composer) return;
                    var val = (composer.value || composer.innerText || '').trim().replace(/\s+/g, ' ');
                    if (val.length >= 2) {
                        lastSubmittedUserText = val.length > 96 ? val.slice(0, 96) + '…' : val;
                    }
                } catch (e) {}
            }

            try {
                document.addEventListener('keydown', function(ev) {
                    if (ev.key === 'Enter' && !ev.shiftKey) {
                        captureComposerText();
                    }
                }, true);
                document.addEventListener('pointerdown', function(ev) {
                    var btn = ev.target && ev.target.closest ? ev.target.closest('button, [role="button"]') : null;
                    if (btn) captureComposerText();
                }, true);
            } catch (e) {}

            var workingTextRe = /^(working|thinking|running|generating|planning|analyzing|searching|正在工作|思考中|处理中|运行中)(\.{0,3})$/i;
            var stopBtnRe = /\b(stop|cancel generation|abort)\b|停止|取消生成/i;

            function isAgentWorking() {
                try {
                    // Check Stop generation button (outside modal dialogs)
                    var btns = document.querySelectorAll('button, [role="button"]');
                    for (var i = 0; i < btns.length; i++) {
                        var b = btns[i];
                        if (b.disabled || !isElVisible(b)) continue;
                        if (b.closest && b.closest('[role="dialog"]')) continue;
                        var combined = [
                            b.getAttribute('aria-label') || '',
                            b.getAttribute('title') || '',
                            b.getAttribute('data-testid') || '',
                            (b.innerText || '').trim()
                        ].join(' ');
                        if (stopBtnRe.test(combined)) return true;
                    }

                    // Check explicit busy / progressbar elements
                    var busies = document.querySelectorAll('[aria-busy="true"], [role="progressbar"]');
                    for (var p = 0; p < busies.length; p++) {
                        if (isElVisible(busies[p])) return true;
                    }

                    // Check visible 'Working' / 'Thinking' shimmer label inside chat thread
                    var nodes = document.querySelectorAll('span, div, p, button');
                    for (var k = nodes.length - 1; k >= 0; k--) {
                        var el = nodes[k];
                        if (el.childElementCount > 2) continue;
                        var txt = (el.textContent || '').trim();
                        if (txt.length >= 4 && txt.length <= 24 && workingTextRe.test(txt)) {
                            if (isElVisible(el)) return true;
                        }
                    }
                } catch (e) {}
                return false;
            }

            function extractLatestReplyPreview() {
                try {
                    var ignoreRe = /^(working|thinking|worked for|thought for|just now|\d+[smhd] ago|copy|good|bad|retry|edit|send|files|photos|camera|folder|mentions|actions|add context|ask anything)/i;
                    var blocks = document.querySelectorAll('p, li, pre, h2, h3, article');
                    var bestEl = null;
                    var bestTxt = '';
                    var bestBottom = -Infinity;

                    for (var i = 0; i < blocks.length; i++) {
                        var el = blocks[i];
                        if (el.closest && el.closest('nav, aside, header, footer, textarea, [contenteditable="true"], [role="dialog"]')) continue;
                        if (!isElVisible(el)) continue;
                        var txt = (el.innerText || '').trim().replace(/\s+/g, ' ');
                        if (txt.length < 4 || ignoreRe.test(txt)) continue;
                        var rect = el.getBoundingClientRect();
                        if (rect.bottom >= bestBottom - 1) {
                            bestBottom = rect.bottom;
                            bestEl = el;
                            bestTxt = txt;
                        }
                    }

                    if (!bestEl || !bestTxt) return '';

                    // If the last block is very short (e.g. a closing line), optionally prepend its immediate sibling inside the same message container
                    var result = bestTxt;
                    if (result.length < 30 && bestEl.previousElementSibling) {
                        var prev = bestEl.previousElementSibling;
                        var prevTag = (prev.tagName || '').toUpperCase();
                        if ((prevTag === 'P' || prevTag === 'LI' || prevTag === 'H2' || prevTag === 'H3') && isElVisible(prev)) {
                            var prevTxt = (prev.innerText || '').trim().replace(/\s+/g, ' ');
                            if (prevTxt.length >= 4 && !ignoreRe.test(prevTxt)) {
                                result = prevTxt + ' ' + result;
                            }
                        }
                    }

                    if (result.length > 120) {
                        result = result.slice(0, 120) + '…';
                    }
                    return result;
                } catch (e) {
                    return '';
                }
            }

            window.__agCaptureBackgroundSnapshot = function() {
                try {
                    var now = Date.now();
                    var workingNow = isAgentWorking();
                    var latestPreview = extractLatestReplyPreview();
                    if (workingNow) {
                        wasWorking = true;
                    }
                    if (latestPreview) {
                        lastNotifiedReply = latestPreview;
                        observedLatestReply = latestPreview;
                        observedLatestReplySince = now;
                    }
                    bgSnapshot = {
                        capturedAt: now,
                        lastReply: latestPreview
                    };
                } catch (e) {}
            };

            // 3a. Title change watcher
            var lastTitle = document.title || '';
            var titleAlertRe = /^[\(\[\*•●]\s*\d+|approval|approve|waiting|input needed|action required|ready|completed|finished|审批|确认|等待|完成|待处理/i;

            function checkTitle() {
                var current = document.title || '';
                if (current && current !== lastTitle) {
                    lastTitle = current;
                    if (titleAlertRe.test(current)) {
                        maybeSendAlert('Antigravity 状态更新', current, 'title:' + current, 'ag_title_alert', 'title_change');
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

            // 3b. Unified status checker (called by MutationObserver AND native Kotlin 2s background heartbeat)
            var approvalBtnRe = /^(approve|allow|allow once|allow always|accept|proceed|run command|confirm|reject|deny|批准|允许|继续执行|确认执行|同意)$/i;

            window.__agCheckStatus = function() {
                try {
                    var now = Date.now();
                    var workingNow = isAgentWorking();
                    var currentReply = extractLatestReplyPreview();

                    // In foreground, continuously sync baseline so leaving never re-notifies on read messages
                    if (!isEffectivelyBackground()) {
                        wasWorking = workingNow;
                        if (currentReply) {
                            lastNotifiedReply = currentReply;
                            observedLatestReply = currentReply;
                            observedLatestReplySince = now;
                        }
                        return;
                    }

                    if (!bridge.isSmartFallbackEnabled()) return;

                    if (workingNow) {
                        wasWorking = true;
                        observedLatestReply = currentReply;
                        observedLatestReplySince = now;
                        return;
                    }

                    // Check approval dialogs / urgent alerts while in background
                    var dialogs = document.querySelectorAll('[role="alertdialog"], [role="alert"]');
                    for (var i = 0; i < dialogs.length; i++) {
                        var d = dialogs[i];
                        if (!isElVisible(d)) continue;
                        var text = (d.innerText || '').trim().replace(/\s+/g, ' ');
                        if (text.length >= 6 && /(approve|allow|permission|confirm|proceed|error|failed|审批|确认|权限|等待)/i.test(text)) {
                            var snippet = text.length > 100 ? text.slice(0, 100) + '…' : text;
                            maybeSendAlert('Antigravity 需要你的注意', snippet, 'dlg:' + snippet.slice(0, 40), 'ag_approval', 'dom_fallback');
                            return;
                        }
                    }

                    // Check visible approval action buttons while in background
                    var buttons = document.querySelectorAll('button, [role="button"]');
                    for (var j = 0; j < buttons.length; j++) {
                        var b = buttons[j];
                        if (b.disabled || !isElVisible(b)) continue;
                        var label = (b.innerText || b.getAttribute('aria-label') || '').trim();
                        if (label.length > 0 && label.length <= 24 && approvalBtnRe.test(label)) {
                            maybeSendAlert(
                                'Antigravity 等待你确认',
                                '检测到待审批操作（' + label + '），点击返回处理',
                                'btn:' + label,
                                'ag_approval',
                                'dom_fallback'
                            );
                            return;
                        }
                    }

                    // Track reply stability while idle in background
                    if (currentReply !== observedLatestReply) {
                        observedLatestReply = currentReply;
                        observedLatestReplySince = now;
                        return;
                    }

                    // Skip if this text is the user's own just-sent prompt
                    if (currentReply && lastSubmittedUserText && currentReply === lastSubmittedUserText) {
                        lastNotifiedReply = currentReply;
                        if (bgSnapshot) bgSnapshot.lastReply = currentReply;
                        return;
                    }

                    // Fire notification once a genuinely new reply has stabilized for >= 1.5s
                    var baselineReply = (bgSnapshot && bgSnapshot.lastReply) || '';
                    var isBrandNewReply = Boolean(
                        currentReply &&
                        currentReply.length >= 4 &&
                        currentReply !== lastNotifiedReply &&
                        currentReply !== baselineReply
                    );
                    var stabilized = (now - observedLatestReplySince) >= 1500;

                    if (isBrandNewReply && stabilized) {
                        var alertTitle = wasWorking ? 'Antigravity 任务已完成' : 'Antigravity 收到新回复';
                        wasWorking = false;
                        lastNotifiedReply = currentReply;
                        bgSnapshot = {
                            capturedAt: now,
                            lastReply: currentReply
                        };
                        maybeSendAlert(
                            alertTitle,
                            currentReply,
                            'reply:' + currentReply.slice(0, 48),
                            'ag_turn_done',
                            'turn_complete'
                        );
                    }
                } catch (e) {}
            };

            var domTimer = null;
            try {
                if (typeof MutationObserver !== 'undefined' && document.documentElement) {
                    new MutationObserver(function() {
                        if (domTimer !== null) return;
                        domTimer = setTimeout(function() {
                            domTimer = null;
                            window.__agCheckStatus();
                        }, 1000);
                    }).observe(document.documentElement, {
                        childList: true,
                        subtree: true
                    });
                }
            } catch (e) {}

            // 4. Capture real filenames from <a download="..."> & handle blob: URL downloads
            var blobFilenameMap = {};
            var lastDownloadName = '';
            var lastDownloadAt = 0;

            function extractNameFromAnchor(a) {
                if (!a) return '';
                var dl = (a.getAttribute && a.getAttribute('download')) ? a.getAttribute('download').trim() : '';
                if (dl) return dl;
                var txt = (a.innerText || a.textContent || '').trim();
                var m = txt.match(/([A-Za-z0-9._-]+\.(apk|pdf|zip|tar|gz|png|jpg|jpeg|webp|gif|mp4|mp3|wav|txt|md|json|csv|html|js|ts|kt|py|java|xml|doc|docx|xls|xlsx|ppt|pptx))/i);
                return m ? m[1] : '';
            }

            function rememberAnchorDownload(a) {
                try {
                    if (!a) return;
                    var href = (a.getAttribute && a.getAttribute('href')) || a.href || '';
                    var name = extractNameFromAnchor(a);
                    if (name) {
                        lastDownloadName = name;
                        lastDownloadAt = Date.now();
                        if (href) {
                            blobFilenameMap[href] = name;
                        }
                    }
                } catch (e) {}
            }

            try {
                document.addEventListener('click', function(ev) {
                    var target = ev.target;
                    var a = target && target.closest ? target.closest('a[href]') : null;
                    if (a) rememberAnchorDownload(a);
                }, true);
            } catch (e) {}

            try {
                if (typeof HTMLAnchorElement !== 'undefined' && HTMLAnchorElement.prototype && HTMLAnchorElement.prototype.click) {
                    var origAnchorClick = HTMLAnchorElement.prototype.click;
                    HTMLAnchorElement.prototype.click = function() {
                        rememberAnchorDownload(this);
                        return origAnchorClick.apply(this, arguments);
                    };
                }
            } catch (e) {}

            window.__agDownloadBlob = function(blobUrl, fallbackFilename, mimeType) {
                try {
                    var resolvedName = blobFilenameMap[blobUrl] || '';
                    if (!resolvedName) {
                        var anchors = document.querySelectorAll('a[href]');
                        for (var i = anchors.length - 1; i >= 0; i--) {
                            var a = anchors[i];
                            if (a.href === blobUrl || a.getAttribute('href') === blobUrl) {
                                resolvedName = extractNameFromAnchor(a);
                                if (resolvedName) break;
                            }
                        }
                    }
                    if (!resolvedName && lastDownloadName && (Date.now() - lastDownloadAt) < 10000) {
                        resolvedName = lastDownloadName;
                    }
                    if (!resolvedName) {
                        // Also check page text for 'Download <filename>' links as last resort
                        var bodyLinks = document.querySelectorAll('a');
                        for (var j = bodyLinks.length - 1; j >= 0; j--) {
                            var cand = extractNameFromAnchor(bodyLinks[j]);
                            if (cand) {
                                resolvedName = cand;
                                break;
                            }
                        }
                    }
                    var finalName = resolvedName || fallbackFilename || 'download';

                    fetch(blobUrl)
                        .then(function(res) { return res.blob(); })
                        .then(function(blob) {
                            var reader = new FileReader();
                            reader.onloadend = function() {
                                try {
                                    bridge.saveBase64File(
                                        String(reader.result || ''),
                                        String(finalName),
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

                    // Check if a navigation sidebar/drawer or Home root view is already active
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

                    var path = (window.location.pathname || '').toLowerCase();
                    var isPortalRootPath = /^(\/u\/\d+)?\/?$/.test(path);
                    var bodyText = (document.body && document.body.innerText) ? document.body.innerText : '';
                    var looksLikeSidebarRoot = /projects/i.test(bodyText) && (/customizations/i.test(bodyText) || /create project/i.test(bodyText) || /conversations/i.test(bodyText));

                    if (sidebarOpen || looksLikeSidebarRoot || (isPortalRootPath && !fallbackTopLeftBtn)) {
                        return 'at_root';
                    }

                    // If not at root and we have a top-left icon button (like '←' in conversation header), click it
                    if (fallbackTopLeftBtn) {
                        fallbackTopLeftBtn.click();
                        return 'clicked_top_left';
                    }

                    if (sidebarBtn) {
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

            // 7. Inject Photos & Camera rows directly into the "Add Context" bottom sheet (100% Trusted-Types safe, zero innerHTML)
            function createSvgNode(tag, attrs) {
                var el = document.createElementNS('http://www.w3.org/2000/svg', tag);
                for (var k in attrs) {
                    if (Object.prototype.hasOwnProperty.call(attrs, k)) {
                        el.setAttribute(k, attrs[k]);
                    }
                }
                return el;
            }

            function makeMonochromeIcon(kind) {
                var svg = createSvgNode('svg', {
                    viewBox: '0 0 24 24',
                    width: '18',
                    height: '18',
                    fill: 'none',
                    stroke: 'currentColor',
                    'stroke-width': '1.8',
                    'stroke-linecap': 'round',
                    'stroke-linejoin': 'round'
                });
                svg.style.flexShrink = '0';
                svg.style.display = 'inline-block';

                if (kind === 'photos') {
                    svg.appendChild(createSvgNode('rect', { x: '3', y: '4', width: '18', height: '16', rx: '2' }));
                    svg.appendChild(createSvgNode('circle', { cx: '8.5', cy: '9.5', r: '1.5' }));
                    svg.appendChild(createSvgNode('path', { d: 'M21 15l-4.5-4.5a1.5 1.5 0 0 0-2.1 0L7 18' }));
                } else {
                    svg.appendChild(createSvgNode('path', { d: 'M4 8a2 2 0 0 1 2-2h2l1.5-2h5L16 6h2a2 2 0 0 1 2 2v10a2 2 0 0 1-2 2H6a2 2 0 0 1-2-2V8z' }));
                    svg.appendChild(createSvgNode('circle', { cx: '12', cy: '13', r: '3.5' }));
                }
                return svg;
            }

            function queryAllDeep(root, selector, out) {
                out = out || [];
                if (!root) return out;
                try {
                    var list = root.querySelectorAll(selector);
                    for (var i = 0; i < list.length; i++) {
                        out.push(list[i]);
                    }
                    var all = root.querySelectorAll('*');
                    for (var j = 0; j < all.length; j++) {
                        if (all[j].shadowRoot) {
                            queryAllDeep(all[j].shadowRoot, selector, out);
                        }
                    }
                } catch (e) {}
                return out;
            }

            function findDirectFilesLeaf(root) {
                var all = queryAllDeep(root, '*');
                for (var i = all.length - 1; i >= 0; i--) {
                    var el = all[i];
                    if (el.getAttribute && el.getAttribute('data-ag-injected')) continue;
                    if (el.childElementCount > 0) continue;
                    var t = (el.textContent || '').trim();
                    if (!/^(files|文件)$/i.test(t)) continue;
                    var rect = el.getBoundingClientRect();
                    if (rect.width <= 0 || rect.height <= 0) continue;

                    // Walk up to find the row whose parent also contains Folder & Mentions (or Add Context)
                    var row = el;
                    for (var depth = 0; depth < 6 && row && row.parentElement; depth++) {
                        var parent = row.parentElement;
                        var parentText = (parent.textContent || '');
                        if (/folder/i.test(parentText) && (/mentions/i.test(parentText) || /actions/i.test(parentText))) {
                            // Verify row itself only represents Files (not the whole sheet)
                            var rowText = (row.textContent || '');
                            if (!/folder/i.test(rowText)) {
                                return { row: row, listContainer: parent };
                            }
                        }
                        row = parent;
                    }
                }
                return null;
            }

            function cloneNativeMenuRow(filesRow, idKey, labelText, iconKind, uploadMode) {
                var row = filesRow.cloneNode(true);
                row.setAttribute('data-ag-injected', idKey);
                row.removeAttribute('data-ag-files-hooked');
                if (row.id) row.removeAttribute('id');

                // Replace the leaf "Files" label text cleanly
                var replacedLabel = false;
                var walker = document.createTreeWalker(row, NodeFilter.SHOW_TEXT, null);
                var textNode = walker.nextNode();
                while (textNode) {
                    if (/^(files|文件)$/i.test((textNode.nodeValue || '').trim())) {
                        textNode.nodeValue = labelText;
                        replacedLabel = true;
                        break;
                    }
                    textNode = walker.nextNode();
                }
                if (!replacedLabel) {
                    row.textContent = labelText;
                }

                // Replace the native icon (<svg> or material icon span) with our Trusted-Types-safe SVG
                var newIcon = makeMonochromeIcon(iconKind);
                var oldSvg = row.querySelector('svg');
                if (oldSvg && oldSvg.parentNode) {
                    var svgRect = oldSvg.getBoundingClientRect ? oldSvg.getBoundingClientRect() : null;
                    if (svgRect && svgRect.width >= 14 && svgRect.width <= 26) {
                        newIcon.setAttribute('width', String(Math.round(svgRect.width)));
                        newIcon.setAttribute('height', String(Math.round(svgRect.height)));
                    }
                    oldSvg.parentNode.replaceChild(newIcon, oldSvg);
                } else {
                    var oldIcon = row.querySelector('mat-icon, i, [class*="icon"], [class*="material-symbols"]');
                    if (oldIcon && oldIcon.parentNode) {
                        oldIcon.parentNode.replaceChild(newIcon, oldIcon);
                    } else if (row.firstChild) {
                        newIcon.style.marginRight = '10px';
                        row.insertBefore(newIcon, row.firstChild);
                    }
                }

                row.addEventListener('click', function(ev) {
                    ev.preventDefault();
                    ev.stopPropagation();
                    try {
                        bridge.setNextUploadMode(uploadMode);
                    } catch (e) {}
                    // Remove injected siblings cleanly before React unmounts the menu
                    try {
                        var parent = row.parentElement;
                        if (parent) {
                            var injected = parent.querySelectorAll('[data-ag-injected]');
                            for (var k = 0; k < injected.length; k++) {
                                injected[k].remove();
                            }
                        }
                    } catch (e) {}
                    try {
                        var clickTarget = filesRow.querySelector('button, [role="button"]') || filesRow;
                        clickTarget.click();
                    } catch (e) {}
                });

                return row;
            }

            function injectAddContextOptions() {
                try {
                    var found = findDirectFilesLeaf(document);
                    if (!found || !found.row || !found.listContainer) return;

                    var filesRow = found.row;
                    var listContainer = found.listContainer;
                    if (listContainer.querySelector('[data-ag-injected="photos"]')) return;

                    // Ensure direct finger tap on original Files row always opens file manager
                    if (!filesRow.getAttribute('data-ag-files-hooked')) {
                        filesRow.setAttribute('data-ag-files-hooked', '1');
                        filesRow.addEventListener('pointerdown', function() {
                            try { bridge.setNextUploadMode('files'); } catch (e) {}
                        }, true);
                    }

                    var photosRow = cloneNativeMenuRow(filesRow, 'photos', 'Photos', 'photos', 'photos');
                    var cameraRow = cloneNativeMenuRow(filesRow, 'camera', 'Camera', 'camera', 'camera');

                    filesRow.insertAdjacentElement('afterend', cameraRow);
                    filesRow.insertAdjacentElement('afterend', photosRow);
                } catch (e) {}
            }

            function scheduleMenuInject() {
                setTimeout(injectAddContextOptions, 50);
                setTimeout(injectAddContextOptions, 220);
            }

            try {
                document.addEventListener('click', function() {
                    scheduleMenuInject();
                }, true);
            } catch (e) {}

            try {
                if (typeof MutationObserver !== 'undefined' && document.documentElement) {
                    var menuInjectTimer = null;
                    new MutationObserver(function() {
                        if (menuInjectTimer !== null) return;
                        menuInjectTimer = setTimeout(function() {
                            menuInjectTimer = null;
                            injectAddContextOptions();
                        }, 60);
                    }).observe(document.documentElement, {
                        childList: true,
                        subtree: true
                    });
                }
            } catch (e) {}
        })();
    """.trimIndent()
}
