package com.example.antigravity

object WebBridgeScript {

    /**
     * Injected at document_start (before any page script executes) so React/Angular
     * width-based matchMedia / innerWidth listeners can be temporarily flipped to
     * desktop breakpoint ONLY while the user opens Project Settings, without leaving
     * mobile mode for the rest of the app.
     */
    val DOCUMENT_START_PROJECT_SETTINGS_JS: String = """
        (function() {
            var h = (window.location && window.location.hostname || '').toLowerCase();
            if (!h || h === 'accounts.google.com' || h === 'myaccount.google.com' ||
                h.indexOf('recaptcha') !== -1 || h.indexOf('gstatic.com') !== -1) return;
            if (window.__agDocStartHookInstalled) return;
            window.__agDocStartHookInstalled = true;

            window.__agWideSettingsActive = false;
            window.__agWideSettingsWidth = 1024;
            window.__agTrackedMqls = [];

            var origMatchMedia = typeof window.matchMedia === 'function'
                ? window.matchMedia.bind(window)
                : null;

            function toPx(valStr, unit) {
                var n = parseFloat(valStr);
                if (isNaN(n)) return null;
                var u = (unit || 'px').toLowerCase();
                if (u === 'rem' || u === 'em') return n * 16;
                return n;
            }

            function evalWidthCondition(cond, vw) {
                var c = cond.trim().toLowerCase();
                var m;
                if ((m = c.match(/^min-width\s*:\s*([0-9.]+)\s*(px|rem|em)$/))) {
                    return vw >= toPx(m[1], m[2]);
                }
                if ((m = c.match(/^max-width\s*:\s*([0-9.]+)\s*(px|rem|em)$/))) {
                    return vw <= toPx(m[1], m[2]);
                }
                if ((m = c.match(/^width\s*(>=|<=|>|<|=)\s*([0-9.]+)\s*(px|rem|em)$/))) {
                    var rhs = toPx(m[2], m[3]);
                    if (m[1] === '>=') return vw >= rhs;
                    if (m[1] === '<=') return vw <= rhs;
                    if (m[1] === '>') return vw > rhs;
                    if (m[1] === '<') return vw < rhs;
                    return Math.abs(vw - rhs) < 0.5;
                }
                if ((m = c.match(/^([0-9.]+)\s*(px|rem|em)\s*(<=|<|>=|>)\s*width$/))) {
                    var lhs = toPx(m[1], m[2]);
                    if (m[3] === '<=') return lhs <= vw;
                    if (m[3] === '<') return lhs < vw;
                    if (m[3] === '>=') return lhs >= vw;
                    return lhs > vw;
                }
                if ((m = c.match(/^([0-9.]+)\s*(px|rem|em)\s*(<=|<)\s*width\s*(<=|<)\s*([0-9.]+)\s*(px|rem|em)$/))) {
                    var low = toPx(m[1], m[2]);
                    var high = toPx(m[5], m[6]);
                    var okLow = m[3] === '<=' ? (low <= vw) : (low < vw);
                    var okHigh = m[4] === '<=' ? (vw <= high) : (vw < high);
                    return okLow && okHigh;
                }
                return null;
            }

            function evalWidthQuery(query, vw) {
                if (!query || !/\b(min-width|max-width|width)\b/i.test(query)) return null;
                var branches = String(query).split(',');
                var anyWidthEval = false;
                for (var i = 0; i < branches.length; i++) {
                    var branch = branches[i].trim();
                    if (!branch) continue;
                    var isNegated = /^not\s+/i.test(branch);
                    var parens = branch.match(/\(([^()]+)\)/g);
                    if (!parens || parens.length === 0) continue;
                    var branchResult = true;
                    var branchHadWidth = false;
                    for (var j = 0; j < parens.length; j++) {
                        var inner = parens[j].slice(1, -1);
                        var res = evalWidthCondition(inner, vw);
                        if (res !== null) {
                            branchHadWidth = true;
                            anyWidthEval = true;
                            if (!res) branchResult = false;
                        }
                    }
                    if (branchHadWidth) {
                        if (isNegated) branchResult = !branchResult;
                        if (branchResult) return true;
                    }
                }
                return anyWidthEval ? false : null;
            }

            if (origMatchMedia) {
                window.matchMedia = function(query) {
                    var origMql = origMatchMedia(query);
                    if (!query || !/\b(min-width|max-width|width)\b/i.test(String(query))) {
                        return origMql;
                    }

                    var listeners = [];
                    var onChangeHandler = null;
                    var entry = {
                        query: String(query),
                        origMql: origMql,
                        listeners: listeners,
                        wrapper: null,
                        getOnChange: function() { return onChangeHandler; },
                        lastVal: origMql.matches
                    };

                    function computeMatches() {
                        if (window.__agWideSettingsActive) {
                            var v = evalWidthQuery(entry.query, window.__agWideSettingsWidth || 1024);
                            if (v !== null) return v;
                        }
                        return origMql.matches;
                    }

                    function forwardNativeChange(ev) {
                        if (window.__agWideSettingsActive) return;
                        var nowVal = computeMatches();
                        entry.lastVal = nowVal;
                        var synthetic = {
                            type: 'change',
                            matches: nowVal,
                            media: origMql.media,
                            target: wrapper,
                            currentTarget: wrapper
                        };
                        var copy = listeners.slice();
                        for (var k = 0; k < copy.length; k++) {
                            try {
                                if (typeof copy[k] === 'function') copy[k].call(wrapper, synthetic);
                                else if (copy[k] && typeof copy[k].handleEvent === 'function') copy[k].handleEvent(synthetic);
                            } catch (e) {}
                        }
                        if (typeof onChangeHandler === 'function') {
                            try { onChangeHandler.call(wrapper, synthetic); } catch (e) {}
                        }
                    }

                    try {
                        if (typeof origMql.addEventListener === 'function') {
                            origMql.addEventListener('change', forwardNativeChange);
                        } else if (typeof origMql.addListener === 'function') {
                            origMql.addListener(forwardNativeChange);
                        }
                    } catch (e) {}

                    var wrapper = {
                        get matches() { return computeMatches(); },
                        get media() { return origMql.media; },
                        get onchange() { return onChangeHandler; },
                        set onchange(fn) { onChangeHandler = typeof fn === 'function' ? fn : null; },
                        addEventListener: function(type, fn) {
                            if (type === 'change' && fn && listeners.indexOf(fn) === -1) {
                                listeners.push(fn);
                            }
                        },
                        removeEventListener: function(type, fn) {
                            if (type === 'change') {
                                var idx = listeners.indexOf(fn);
                                if (idx !== -1) listeners.splice(idx, 1);
                            }
                        },
                        addListener: function(fn) {
                            if (fn && listeners.indexOf(fn) === -1) {
                                listeners.push(fn);
                            }
                        },
                        removeListener: function(fn) {
                            var idx = listeners.indexOf(fn);
                            if (idx !== -1) listeners.splice(idx, 1);
                        },
                        dispatchEvent: function(ev) {
                            try { return origMql.dispatchEvent(ev); } catch (e) { return false; }
                        }
                    };

                    entry.wrapper = wrapper;
                    entry.lastVal = computeMatches();
                    window.__agTrackedMqls.push(entry);
                    if (window.__agTrackedMqls.length > 400) {
                        window.__agTrackedMqls.splice(0, window.__agTrackedMqls.length - 400);
                    }
                    return wrapper;
                };
            }

            // Wrap window.innerWidth so JS resize/breakpoint hooks also see the wide width when active
            try {
                var iwDesc = Object.getOwnPropertyDescriptor(window, 'innerWidth');
                if (iwDesc && iwDesc.configurable && typeof iwDesc.get === 'function') {
                    var origInnerWidthGet = iwDesc.get;
                    Object.defineProperty(window, 'innerWidth', {
                        configurable: true,
                        enumerable: iwDesc.enumerable,
                        get: function() {
                            if (window.__agWideSettingsActive) {
                                return window.__agWideSettingsWidth || 1024;
                            }
                            return origInnerWidthGet.call(window);
                        }
                    });
                }
            } catch (e) {}

            window.__agSetWideBreakpoint = function(active, virtualWidth) {
                window.__agWideSettingsActive = Boolean(active);
                if (virtualWidth) window.__agWideSettingsWidth = virtualWidth;

                var list = window.__agTrackedMqls || [];
                for (var i = 0; i < list.length; i++) {
                    var item = list[i];
                    try {
                        var nextVal = item.wrapper.matches;
                        if (nextVal !== item.lastVal) {
                            item.lastVal = nextVal;
                            var evObj = {
                                type: 'change',
                                matches: nextVal,
                                media: item.origMql.media,
                                target: item.wrapper,
                                currentTarget: item.wrapper
                            };
                            var ls = item.listeners.slice();
                            for (var j = 0; j < ls.length; j++) {
                                try {
                                    if (typeof ls[j] === 'function') ls[j].call(item.wrapper, evObj);
                                    else if (ls[j] && typeof ls[j].handleEvent === 'function') ls[j].handleEvent(evObj);
                                } catch (e2) {}
                            }
                            var oc = item.getOnChange();
                            if (typeof oc === 'function') {
                                try { oc.call(item.wrapper, evObj); } catch (e3) {}
                            }
                        }
                    } catch (e) {}
                }

                try {
                    window.dispatchEvent(new Event('resize'));
                } catch (e) {}
            };
        })();
    """.trimIndent()

    /**
     * Early document_start hooks (installed in ALL frames before page scripts run):
     * 1. Cache Blob objects at URL.createObjectURL so immediate URL.revokeObjectURL calls never break async reads.
     * 2. Intercept attached/detached <a> downloads (click, anchor.click(), anchor.dispatchEvent('click'), window.open)
     *    synchronously in the owning frame and hand off directly to AntigravityNative (or relay via window.top).
     */
    private val EARLY_DOWNLOAD_HOOKS_JS: String = """
        (function() {
            if (window.__agEarlyDownloadInstalled) return;
            window.__agEarlyDownloadInstalled = true;

            var blobCache = window.__agBlobCache = window.__agBlobCache || {};
            var blobCacheOrder = window.__agBlobCacheOrder = window.__agBlobCacheOrder || [];
            var blobFilenameMap = window.__agBlobFilenameMap = window.__agBlobFilenameMap || {};
            var claimedUrls = window.__agDirectClaimedUrls = window.__agDirectClaimedUrls || {};
            var fileExtRe = /([A-Za-z0-9._-]+\.(apk|aab|ipa|exe|dmg|pkg|deb|rpm|pdf|zip|tar|gz|tgz|bz2|xz|rar|7z|png|jpg|jpeg|webp|gif|svg|mp4|mov|mp3|wav|ogg|txt|md|log|json|jsonl|csv|tsv|html|css|js|mjs|ts|tsx|jsx|kt|kts|py|java|go|rs|c|cpp|h|hpp|xml|yaml|yml|toml|ini|conf|sh|sql|db|sqlite|doc|docx|xls|xlsx|ppt|pptx|bin))/i;

            function queryAllDeepDl(root, selector, out) {
                out = out || [];
                if (!root) return out;
                try {
                    var list = root.querySelectorAll(selector);
                    for (var i = 0; i < list.length; i++) out.push(list[i]);
                    var all = root.querySelectorAll('*');
                    for (var j = 0; j < all.length; j++) {
                        if (all[j].shadowRoot) {
                            queryAllDeepDl(all[j].shadowRoot, selector, out);
                        }
                    }
                } catch (e) {}
                return out;
            }

            function extractFilenameFromElement(el) {
                if (!el) return '';
                try {
                    var dl = (el.getAttribute && el.getAttribute('download')) ? el.getAttribute('download').trim() : '';
                    if (dl) return dl;
                    var fields = [
                        (el.innerText || el.textContent || ''),
                        (el.getAttribute && el.getAttribute('aria-label')) || '',
                        (el.getAttribute && el.getAttribute('title')) || ''
                    ];
                    for (var i = 0; i < fields.length; i++) {
                        var s = String(fields[i] || '').trim();
                        if (!s || s.length > 260) continue;
                        var m = s.match(fileExtRe);
                        if (m && m[1]) return m[1];
                    }
                } catch (e) {}
                return '';
            }

            function extractFilenameFromPreviewUi() {
                try {
                    var els = queryAllDeepDl(document, '[data-ag-file-path="1"], [role="tab"][aria-selected="true"]');
                    for (var i = 0; i < els.length; i++) {
                        var txt = (els[i].innerText || els[i].textContent || '').trim();
                        if (!txt) continue;
                        var parts = txt.split(/[\/\\>\n\r]+/);
                        for (var p = parts.length - 1; p >= 0; p--) {
                            var seg = (parts[p] || '').trim();
                            var m = seg.match(fileExtRe);
                            if (m && m[1]) return m[1];
                        }
                    }
                } catch (e) {}
                return '';
            }

            function rememberAnchorFilename(a) {
                try {
                    if (!a) return '';
                    var href = String(a.href || (a.getAttribute && a.getAttribute('href')) || '').trim();
                    var name = extractFilenameFromElement(a);
                    if (name) {
                        window.__agLastDownloadName = name;
                        window.__agLastDownloadAt = Date.now();
                        if (href) {
                            blobFilenameMap[href] = name;
                        }
                    }
                    return name;
                } catch (e) {
                    return '';
                }
            }

            function resolveDirectFilename(a, urlStr) {
                var name = extractFilenameFromElement(a);
                if (!name && urlStr && blobFilenameMap[urlStr]) name = blobFilenameMap[urlStr];
                if (!name && window.__agLastDownloadName && (Date.now() - (window.__agLastDownloadAt || 0)) < 15000) {
                    name = window.__agLastDownloadName;
                }
                if (!name) name = extractFilenameFromPreviewUi();
                return name || 'download';
            }

            function markDirectClaimed(urlStr) {
                var now = Date.now();
                for (var k in claimedUrls) {
                    if (Object.prototype.hasOwnProperty.call(claimedUrls, k) && (now - claimedUrls[k]) > 5000) {
                        delete claimedUrls[k];
                    }
                }
                if (claimedUrls[urlStr] && (now - claimedUrls[urlStr]) < 1200) {
                    return false;
                }
                claimedUrls[urlStr] = now;
                return true;
            }

            function saveBlobViaNative(blob, finalName, mimeHint) {
                try {
                    if (!blob) return false;
                    var nativeBridge = window.AntigravityNative;
                    var canDirectNative = Boolean(nativeBridge && typeof nativeBridge.saveBase64File === 'function');
                    var reader = new FileReader();
                    reader.onloadend = function() {
                        try {
                            var dataUrl = String(reader.result || '');
                            var outMime = String(mimeHint || blob.type || 'application/octet-stream');
                            if (canDirectNative) {
                                nativeBridge.saveBase64File(dataUrl, String(finalName || 'download'), outMime);
                            } else if (window.top && window.top !== window && typeof window.top.postMessage === 'function') {
                                window.top.postMessage({
                                    __agCmd: 'saveBlobViaTop',
                                    dataUrl: dataUrl,
                                    filename: String(finalName || 'download'),
                                    mimeType: outMime
                                }, '*');
                            }
                        } catch (e) {}
                    };
                    reader.readAsDataURL(blob);
                    return true;
                } catch (e) {
                    return false;
                }
            }

            function saveBlobUrlDirectly(urlStr, finalName, mimeHint) {
                var cached = blobCache[urlStr];
                if (cached && cached.blob) {
                    return saveBlobViaNative(cached.blob, finalName, mimeHint);
                }
                try {
                    fetch(urlStr)
                        .then(function(res) {
                            if (!res || !res.ok) throw new Error('blob fetch failed');
                            return res.blob();
                        })
                        .then(function(b) {
                            saveBlobViaNative(b, finalName, mimeHint);
                        })
                        .catch(function() {});
                    return true;
                } catch (e) {
                    return false;
                }
            }

            function handleDirectAnchorDownload(a, ev) {
                try {
                    if (!a) return false;
                    var rawHref = (a.getAttribute && a.getAttribute('href')) || '';
                    var urlStr = String(a.href || rawHref || '').trim();
                    if (!urlStr || urlStr === '#') return false;

                    var nativeBridge = window.AntigravityNative;
                    var hasNative = Boolean(nativeBridge && typeof nativeBridge.saveBase64File === 'function');
                    var canRelayTop = Boolean(!hasNative && window.top && window.top !== window && typeof window.top.postMessage === 'function');
                    if (!hasNative && !canRelayTop) return false;

                    rememberAnchorFilename(a);

                    if (urlStr.indexOf('blob:') === 0) {
                        if (ev && ev.preventDefault) {
                            try { ev.preventDefault(); } catch (e1) {}
                            try { ev.stopPropagation(); } catch (e2) {}
                        }
                        if (!markDirectClaimed(urlStr)) return true;
                        var finalBlobName = resolveDirectFilename(a, urlStr);
                        saveBlobUrlDirectly(urlStr, finalBlobName, (a.getAttribute && a.getAttribute('type')) || '');
                        return true;
                    }

                    if (urlStr.indexOf('data:') === 0 &&
                        ((a.hasAttribute && a.hasAttribute('download')) || !a.isConnected || extractFilenameFromElement(a))
                    ) {
                        if (ev && ev.preventDefault) {
                            try { ev.preventDefault(); } catch (e3) {}
                            try { ev.stopPropagation(); } catch (e4) {}
                        }
                        if (!markDirectClaimed(urlStr)) return true;
                        var finalDataName = resolveDirectFilename(a, urlStr);
                        var dataMime = (a.getAttribute && a.getAttribute('type')) || '';
                        if (hasNative) {
                            nativeBridge.saveBase64File(urlStr, finalDataName, dataMime);
                        } else if (canRelayTop) {
                            window.top.postMessage({
                                __agCmd: 'saveBlobViaTop',
                                dataUrl: urlStr,
                                filename: finalDataName,
                                mimeType: dataMime
                            }, '*');
                        }
                        return true;
                    }

                    var isChildFrame = false;
                    try { isChildFrame = (window !== window.top); } catch (e5) { isChildFrame = true; }
                    if (isChildFrame && /^https?:\/\/\S+/i.test(urlStr)) {
                        var hasDlAttr = Boolean(a.hasAttribute && a.hasAttribute('download'));
                        var anchorText = (a.innerText || a.textContent || '').trim();
                        var looksLikeExplicitDownload = hasDlAttr || /^download\b|下载/i.test(anchorText);
                        if (looksLikeExplicitDownload && nativeBridge && typeof nativeBridge.downloadHttpFile === 'function') {
                            if (ev && ev.preventDefault) {
                                try { ev.preventDefault(); } catch (e6) {}
                                try { ev.stopPropagation(); } catch (e7) {}
                            }
                            if (!markDirectClaimed(urlStr)) return true;
                            var finalHttpName = resolveDirectFilename(a, urlStr);
                            nativeBridge.downloadHttpFile(urlStr, finalHttpName === 'download' ? '' : finalHttpName, '');
                            return true;
                        }
                    }
                } catch (e) {}
                return false;
            }

            window.__agResolveBlobFilenameDirect = resolveDirectFilename;
            window.__agIsBlobClaimedDirect = function(u) {
                var ts = claimedUrls[u];
                return Boolean(ts && (Date.now() - ts) < 1500);
            };
            window.__agGetCachedBlob = function(u) {
                var c = blobCache[u];
                return (c && c.blob) ? c.blob : null;
            };

            // 1. Cache created Blobs immediately at URL.createObjectURL before any immediate URL.revokeObjectURL
            try {
                if (typeof URL !== 'undefined' && typeof URL.createObjectURL === 'function' && !URL.__agWrappedCreateObjectUrl) {
                    var origCreateObjectUrl = URL.createObjectURL.bind(URL);
                    URL.createObjectURL = function(obj) {
                        var createdUrl = origCreateObjectUrl(obj);
                        try {
                            if (createdUrl && typeof Blob !== 'undefined' && obj instanceof Blob &&
                                obj.size > 0 && obj.size <= 55 * 1024 * 1024
                            ) {
                                blobCache[createdUrl] = { blob: obj, ts: Date.now() };
                                blobCacheOrder.push(createdUrl);
                                while (blobCacheOrder.length > 10) {
                                    var oldest = blobCacheOrder.shift();
                                    if (oldest && oldest !== createdUrl) {
                                        delete blobCache[oldest];
                                    }
                                }
                                setTimeout(function() {
                                    try { delete blobCache[createdUrl]; } catch (e) {}
                                }, 45000);
                            }
                        } catch (e) {}
                        return createdUrl;
                    };
                    URL.__agWrappedCreateObjectUrl = true;
                }
            } catch (e) {}

            // 2. Capture user clicks (via composedPath for Shadow DOM) on both <a> and async Download buttons
            try {
                window.addEventListener('click', function(ev) {
                    try {
                        var anchor = null;
                        var dlHintNode = null;
                        var path = (ev && typeof ev.composedPath === 'function') ? ev.composedPath() : null;
                        if (path) {
                            for (var pi = 0; pi < path.length; pi++) {
                                var node = path[pi];
                                if (!node || node.nodeType !== 1) continue;
                                var tag = (node.tagName || '').toUpperCase();
                                if (!anchor && tag === 'A' && (node.hasAttribute('href') || node.hasAttribute('download'))) {
                                    anchor = node;
                                }
                                if (!dlHintNode && (tag === 'BUTTON' || tag === 'A' ||
                                    (node.getAttribute && (node.getAttribute('role') === 'button' || node.getAttribute('role') === 'menuitem')))) {
                                    dlHintNode = node;
                                }
                            }
                        } else if (ev && ev.target && ev.target.closest) {
                            anchor = ev.target.closest('a[href], a[download]');
                            dlHintNode = ev.target.closest('button, a, [role="button"], [role="menuitem"]');
                        }
                        if (dlHintNode) {
                            var dTxt = (dlHintNode.innerText || dlHintNode.textContent || '') + ' ' +
                                ((dlHintNode.getAttribute && dlHintNode.getAttribute('aria-label')) || '') + ' ' +
                                ((dlHintNode.getAttribute && dlHintNode.getAttribute('title')) || '');
                            if (/download|下载/i.test(dTxt)) {
                                var hint = extractFilenameFromElement(dlHintNode) || extractFilenameFromPreviewUi();
                                if (hint) {
                                    window.__agLastDownloadName = hint;
                                    window.__agLastDownloadAt = Date.now();
                                }
                            }
                        }
                        if (anchor) {
                            handleDirectAnchorDownload(anchor, ev);
                        }
                    } catch (e) {}
                }, true);
            } catch (e) {}

            // 3. Intercept programmatic anchor.click() (attached or detached <a>)
            try {
                if (typeof HTMLAnchorElement !== 'undefined' && HTMLAnchorElement.prototype &&
                    HTMLAnchorElement.prototype.click && !HTMLAnchorElement.prototype.__agWrappedClick
                ) {
                    var origAnchorClick = HTMLAnchorElement.prototype.click;
                    HTMLAnchorElement.prototype.click = function() {
                        if (handleDirectAnchorDownload(this, null)) {
                            return;
                        }
                        return origAnchorClick.apply(this, arguments);
                    };
                    HTMLAnchorElement.prototype.__agWrappedClick = true;
                }
            } catch (e) {}

            // 4. Intercept programmatic anchor.dispatchEvent(new MouseEvent('click'))
            try {
                if (typeof EventTarget !== 'undefined' && EventTarget.prototype &&
                    EventTarget.prototype.dispatchEvent && !EventTarget.prototype.__agWrappedDispatch
                ) {
                    var origDispatchEvent = EventTarget.prototype.dispatchEvent;
                    EventTarget.prototype.dispatchEvent = function(ev) {
                        if (this && this.nodeType === 1 && (this.tagName || '').toUpperCase() === 'A' &&
                            ev && ev.type === 'click'
                        ) {
                            if (handleDirectAnchorDownload(this, ev)) {
                                return false;
                            }
                        }
                        return origDispatchEvent.apply(this, arguments);
                    };
                    EventTarget.prototype.__agWrappedDispatch = true;
                }
            } catch (e) {}

            // 5. Intercept window.open(blob:...) and window.open(data:...)
            try {
                if (typeof window.open === 'function' && !window.__agWrappedOpen) {
                    var origWindowOpen = window.open;
                    window.open = function(url) {
                        try {
                            var urlStr = typeof url === 'string' ? url.trim() : '';
                            if (urlStr.indexOf('blob:') === 0 || urlStr.indexOf('data:') === 0) {
                                var nativeBridge = window.AntigravityNative;
                                var hasNative = Boolean(nativeBridge && typeof nativeBridge.saveBase64File === 'function');
                                var canRelayTop = Boolean(!hasNative && window.top && window.top !== window && typeof window.top.postMessage === 'function');
                                if (hasNative || canRelayTop) {
                                    if (!markDirectClaimed(urlStr)) return null;
                                    var fname = resolveDirectFilename(null, urlStr);
                                    if (urlStr.indexOf('blob:') === 0) {
                                        saveBlobUrlDirectly(urlStr, fname, '');
                                    } else if (hasNative) {
                                        nativeBridge.saveBase64File(urlStr, fname, '');
                                    } else {
                                        window.top.postMessage({
                                            __agCmd: 'saveBlobViaTop',
                                            dataUrl: urlStr,
                                            filename: fname,
                                            mimeType: ''
                                        }, '*');
                                    }
                                    return null;
                                }
                            }
                        } catch (e) {}
                        return origWindowOpen.apply(this, arguments);
                    };
                    window.__agWrappedOpen = true;
                }
            } catch (e) {}
        })();
    """.trimIndent()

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
                    // Check Stop generation button (outside modal dialogs and background task trays)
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
                        if (!stopBtnRe.test(combined)) continue;
                        // Skip stop buttons belonging to background task trays ("1 task running", "Stop task", etc.)
                        if (/\b(stop|kill|cancel)\s+task\b|停止任务/i.test(combined)) continue;
                        var isBgTaskStop = false;
                        var anc = b.parentElement;
                        for (var tb = 0; tb < 5 && anc && anc !== document.body; tb++) {
                            var ancTxt = (anc.innerText || anc.textContent || '');
                            if (/\b\d+\s+tasks?\s+running\b/i.test(ancTxt) && ancTxt.length < 400) {
                                isBgTaskStop = true;
                                break;
                            }
                            anc = anc.parentElement;
                        }
                        if (isBgTaskStop) continue;
                        return true;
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
            $EARLY_DOWNLOAD_HOOKS_JS

            var blobFilenameMap = window.__agBlobFilenameMap = window.__agBlobFilenameMap || {};

            function extractNameFromAnchor(a) {
                if (!a) return '';
                var dl = (a.getAttribute && a.getAttribute('download')) ? a.getAttribute('download').trim() : '';
                if (dl) return dl;
                var txt = (a.innerText || a.textContent || '').trim();
                var m = txt.match(/([A-Za-z0-9._-]+\.(apk|aab|ipa|exe|dmg|pkg|deb|rpm|pdf|zip|tar|gz|tgz|bz2|xz|rar|7z|png|jpg|jpeg|webp|gif|svg|mp4|mov|mp3|wav|ogg|txt|md|log|json|jsonl|csv|tsv|html|css|js|mjs|ts|tsx|jsx|kt|kts|py|java|go|rs|c|cpp|h|hpp|xml|yaml|yml|toml|ini|conf|sh|sql|db|sqlite|doc|docx|xls|xlsx|ppt|pptx|bin))/i);
                return m ? m[1] : '';
            }

            var blobDownloadSeq = 0;
            var pendingBlobFallbacks = {};
            var handledBlobReqIds = {};

            function pruneHandledBlobReqs() {
                var now = Date.now();
                for (var k in handledBlobReqIds) {
                    if (Object.prototype.hasOwnProperty.call(handledBlobReqIds, k) && (now - handledBlobReqIds[k]) > 30000) {
                        delete handledBlobReqIds[k];
                    }
                }
            }

            function findMatchingAnchorForBlob(blobUrl) {
                var anchors = queryAllDeep(document, 'a[href]');
                for (var i = anchors.length - 1; i >= 0; i--) {
                    var a = anchors[i];
                    if (a.href === blobUrl || (a.getAttribute && a.getAttribute('href') === blobUrl)) {
                        return a;
                    }
                }
                return null;
            }

            function resolveBlobFilename(blobUrl, fallbackFilename) {
                var resolvedName = blobFilenameMap[blobUrl] || '';
                var matchedAnchor = null;
                if (!resolvedName) {
                    matchedAnchor = findMatchingAnchorForBlob(blobUrl);
                    if (matchedAnchor) {
                        resolvedName = extractNameFromAnchor(matchedAnchor);
                    }
                }
                if (!resolvedName && typeof window.__agResolveBlobFilenameDirect === 'function') {
                    var directName = window.__agResolveBlobFilenameDirect(matchedAnchor, blobUrl);
                    if (directName && directName !== 'download') resolvedName = directName;
                }
                if (!resolvedName && window.__agLastDownloadName && (Date.now() - (window.__agLastDownloadAt || 0)) < 15000) {
                    resolvedName = window.__agLastDownloadName;
                }
                if (!resolvedName) {
                    var bodyLinks = queryAllDeep(document, 'a');
                    for (var j = bodyLinks.length - 1; j >= 0; j--) {
                        var cand = extractNameFromAnchor(bodyLinks[j]);
                        if (cand) {
                            resolvedName = cand;
                            break;
                        }
                    }
                }
                return resolvedName || fallbackFilename || 'download';
            }

            function broadcastToChildIframes(msg) {
                var count = 0;
                try {
                    var frames = queryAllDeep(document, 'iframe');
                    for (var fi = 0; fi < frames.length; fi++) {
                        try {
                            if (frames[fi].contentWindow && typeof frames[fi].contentWindow.postMessage === 'function') {
                                frames[fi].contentWindow.postMessage(msg, '*');
                                count++;
                            }
                        } catch (e2) {}
                    }
                } catch (e) {}
                return count;
            }

            function writeBlobToNative(blob, finalName, mimeType, reqId, onClaimed) {
                if (!blob) return;
                if (reqId && handledBlobReqIds[reqId]) return;
                if (reqId) {
                    pruneHandledBlobReqs();
                    handledBlobReqIds[reqId] = Date.now();
                }
                if (typeof onClaimed === 'function') {
                    try { onClaimed(); } catch (e0) {}
                }
                var nativeBridge = window.AntigravityNative || bridge;
                var reader = new FileReader();
                reader.onloadend = function() {
                    try {
                        nativeBridge.saveBase64File(
                            String(reader.result || ''),
                            String(finalName),
                            String(mimeType || blob.type || 'application/octet-stream')
                        );
                    } catch (e) {}
                };
                reader.readAsDataURL(blob);
            }

            function fetchAndSaveBlobLocally(blobUrl, fallbackFilename, mimeType, reqId, onClaimed) {
                if (reqId && handledBlobReqIds[reqId]) return;
                if (typeof window.__agIsBlobClaimedDirect === 'function' && window.__agIsBlobClaimedDirect(blobUrl)) {
                    if (typeof onClaimed === 'function') {
                        try { onClaimed(); } catch (e0) {}
                    }
                    return;
                }
                var finalName = resolveBlobFilename(blobUrl, fallbackFilename);
                var cachedBlob = (typeof window.__agGetCachedBlob === 'function') ? window.__agGetCachedBlob(blobUrl) : null;
                if (cachedBlob) {
                    writeBlobToNative(cachedBlob, finalName, mimeType, reqId, onClaimed);
                    return;
                }
                fetch(blobUrl)
                    .then(function(res) {
                        if (!res || !res.ok) throw new Error('blob fetch failed');
                        return res.blob();
                    })
                    .then(function(blob) {
                        writeBlobToNative(blob, finalName, mimeType, reqId, onClaimed);
                    })
                    .catch(function() {});
            }

            try {
                window.addEventListener('message', function(ev) {
                    var d = ev && ev.data;
                    if (!d || typeof d !== 'object') return;
                    if (d.__agCmd === 'saveBlobViaTop') {
                        var isTopNow = false;
                        try { isTopNow = (window === window.top); } catch (e0) { isTopNow = false; }
                        if (isTopNow && d.dataUrl) {
                            try {
                                var nativeBridge = window.AntigravityNative || bridge;
                                if (nativeBridge && typeof nativeBridge.saveBase64File === 'function') {
                                    nativeBridge.saveBase64File(
                                        String(d.dataUrl),
                                        String(d.filename || 'download'),
                                        String(d.mimeType || 'application/octet-stream')
                                    );
                                }
                            } catch (e1) {}
                        }
                        return;
                    }
                    if (d.__agCmd === 'downloadBlobClaimed') {
                        var cReqId = d.reqId || '';
                        if (!cReqId) return;
                        handledBlobReqIds[cReqId] = Date.now();
                        var pending = pendingBlobFallbacks[cReqId];
                        if (pending) {
                            pending.claimed = true;
                            if (pending.timer !== null) clearTimeout(pending.timer);
                            delete pendingBlobFallbacks[cReqId];
                        }
                        broadcastToChildIframes({ __agCmd: 'downloadBlobClaimed', reqId: cReqId });
                        return;
                    }
                    if (d.__agCmd === 'downloadBlob') {
                        var reqId = d.reqId || '';
                        var bUrl = d.blobUrl || '';
                        if (!bUrl || (reqId && handledBlobReqIds[reqId])) return;
                        broadcastToChildIframes(d);

                        var cachedHere = Boolean(typeof window.__agGetCachedBlob === 'function' && window.__agGetCachedBlob(bUrl));
                        var directOwner = Boolean(cachedHere || blobFilenameMap[bUrl] || findMatchingAnchorForBlob(bUrl));
                        var originPrefix = (window.location && window.location.origin && window.location.origin !== 'null')
                            ? ('blob:' + window.location.origin + '/')
                            : '';
                        var matchesOrigin = Boolean(
                            (originPrefix && bUrl.indexOf(originPrefix) === 0) ||
                            bUrl.indexOf('blob:null/') === 0
                        );
                        if (!directOwner && !matchesOrigin) return;

                        var notifyTopClaimed = function() {
                            if (!reqId) return;
                            try {
                                if (window.top && window.top !== window && typeof window.top.postMessage === 'function') {
                                    window.top.postMessage({ __agCmd: 'downloadBlobClaimed', reqId: reqId }, '*');
                                }
                            } catch (e1) {}
                        };

                        if (directOwner) {
                            fetchAndSaveBlobLocally(bUrl, d.fallbackFilename, d.mimeType, reqId, notifyTopClaimed);
                        } else {
                            setTimeout(function() {
                                if (reqId && handledBlobReqIds[reqId]) return;
                                fetchAndSaveBlobLocally(bUrl, d.fallbackFilename, d.mimeType, reqId, notifyTopClaimed);
                            }, 60);
                        }
                    }
                });
            } catch (e) {}

            window.__agDownloadBlob = function(blobUrl, fallbackFilename, mimeType) {
                try {
                    if (!blobUrl) return;
                    if (typeof window.__agIsBlobClaimedDirect === 'function' && window.__agIsBlobClaimedDirect(blobUrl)) return;
                    var cachedHere = Boolean(typeof window.__agGetCachedBlob === 'function' && window.__agGetCachedBlob(blobUrl));
                    var localOwned = Boolean(cachedHere || blobFilenameMap[blobUrl] || findMatchingAnchorForBlob(blobUrl));
                    var childFrames = queryAllDeep(document, 'iframe');
                    if (localOwned || childFrames.length === 0) {
                        fetchAndSaveBlobLocally(blobUrl, fallbackFilename, mimeType, '', null);
                        return;
                    }

                    var reqId = 'blob_' + Date.now() + '_' + (++blobDownloadSeq);
                    pendingBlobFallbacks[reqId] = { claimed: false, timer: null };
                    broadcastToChildIframes({
                        __agCmd: 'downloadBlob',
                        reqId: reqId,
                        blobUrl: blobUrl,
                        fallbackFilename: fallbackFilename || '',
                        mimeType: mimeType || ''
                    });
                    pendingBlobFallbacks[reqId].timer = setTimeout(function() {
                        var entry = pendingBlobFallbacks[reqId];
                        delete pendingBlobFallbacks[reqId];
                        if (!entry || entry.claimed || handledBlobReqIds[reqId]) return;
                        fetchAndSaveBlobLocally(blobUrl, fallbackFilename, mimeType, reqId, null);
                    }, 350);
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

                    // 5a. Close open sub-popover / modal / dialog / menu first
                    var subPops = document.querySelectorAll('[data-ag-ps-subdialog="1"], [data-ag-ps-inner-pop="1"]');
                    for (var sp = subPops.length - 1; sp >= 0; sp--) {
                        var pop = subPops[sp];
                        if (!isVisible(pop)) continue;
                        var popClose = pop.querySelector('button[aria-label*="close" i], button[aria-label*="back" i], button[aria-label*="cancel" i]');
                        if (popClose && isVisible(popClose)) {
                            popClose.click();
                            return 'closed_modal';
                        }
                        document.dispatchEvent(new KeyboardEvent('keydown', { key: 'Escape', code: 'Escape', keyCode: 27, bubbles: true }));
                        return 'closed_modal';
                    }

                    var modals = document.querySelectorAll('[role="dialog"], [aria-modal="true"], [data-ag-ps-dialog="1"], [role="menu"]');
                    for (var m = modals.length - 1; m >= 0; m--) {
                        var modal = modals[m];
                        if (!isVisible(modal)) continue;
                        if (modal.getAttribute('data-ag-ps-dialog') === '1' && typeof window.__agPrepareExitProjectSettings === 'function') {
                            window.__agPrepareExitProjectSettings();
                        }
                        var closeBtn = modal.querySelector('[data-ag-ps-close="1"], button[aria-label*="close" i], button[aria-label*="关闭"], button[aria-label*="cancel" i], [data-dismiss]');
                        if (!closeBtn) {
                            var mRect = modal.getBoundingClientRect();
                            var mBtns = modal.querySelectorAll('button, [role="button"]');
                            for (var cb = 0; cb < mBtns.length; cb++) {
                                var b = mBtns[cb];
                                if (!isVisible(b)) continue;
                                var br = b.getBoundingClientRect();
                                var bTxt = (b.innerText || b.textContent || '').trim();
                                var isTopRight = br.top <= mRect.top + 88 && br.right >= mRect.right - 88 && br.width <= 80 && br.height <= 80;
                                if (bTxt === '×' || bTxt === '✕' || bTxt === 'X' || (isTopRight && b.querySelector('svg') && bTxt.length <= 2)) {
                                    closeBtn = b;
                                    break;
                                }
                            }
                        }
                        if (closeBtn && isVisible(closeBtn)) {
                            closeBtn.click();
                            return 'closed_modal';
                        }
                        document.dispatchEvent(new KeyboardEvent('keydown', { key: 'Escape', code: 'Escape', keyCode: 27, bubbles: true }));
                        return 'closed_modal';
                    }
                    if (window.__agWideSettingsActive && typeof window.__agExitProjectSettingsMode === 'function') {
                        window.__agExitProjectSettingsMode();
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

                    // Delegate to visible same-origin child iframe (e.g. Remote Control workspace) before exiting to root
                    try {
                        var childFrames = document.querySelectorAll('iframe');
                        for (var f = childFrames.length - 1; f >= 0; f--) {
                            var fr = childFrames[f];
                            if (!isVisible(fr)) continue;
                            var fw = fr.contentWindow;
                            if (fw && typeof fw.__agHandleBack === 'function') {
                                var subRes = fw.__agHandleBack();
                                if (subRes === 'closed_modal' || subRes === 'clicked_back' || subRes === 'clicked_top_left') {
                                    return subRes;
                                }
                            }
                        }
                    } catch (e) {}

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

            // 6. Keep focused input box visible above keyboard / voice IME (only scroll if actually clipped)
            window.__agOnImeShown = function() {
                try {
                    var active = document.activeElement;
                    if (active && (active.tagName === 'TEXTAREA' || active.tagName === 'INPUT' || active.isContentEditable)) {
                        setTimeout(function() {
                            try {
                                var r = active.getBoundingClientRect();
                                var vh = window.innerHeight || 0;
                                if (vh > 0 && r.top >= 4 && r.bottom <= vh - 4) return;
                                active.scrollIntoView({ behavior: 'auto', block: 'nearest' });
                            } catch (e) {}
                        }, 60);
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
                    width: '20',
                    height: '20',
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

            function ensureAddContextCardStyle() {
                if (document.getElementById('ag-ctx-card-style')) return;
                var style = document.createElement('style');
                style.id = 'ag-ctx-card-style';
                style.textContent =
                    '[data-ag-ctx-grid="1"] {' +
                    '  display: grid !important;' +
                    '  grid-template-columns: repeat(3, minmax(0, 1fr)) !important;' +
                    '  gap: 10px !important;' +
                    '  padding: 6px 14px 14px !important;' +
                    '  box-sizing: border-box !important;' +
                    '}' +
                    '[data-ag-ctx-title="1"] {' +
                    '  grid-column: 1 / -1 !important;' +
                    '  order: 0 !important;' +
                    '  margin-bottom: 2px !important;' +
                    '}' +
                    '[data-ag-ctx-card="1"] {' +
                    '  display: flex !important;' +
                    '  flex-direction: column !important;' +
                    '  align-items: center !important;' +
                    '  justify-content: center !important;' +
                    '  gap: 8px !important;' +
                    '  width: 100% !important;' +
                    '  min-width: 0 !important;' +
                    '  min-height: 78px !important;' +
                    '  height: auto !important;' +
                    '  padding: 14px 8px !important;' +
                    '  margin: 0 !important;' +
                    '  border-radius: 14px !important;' +
                    '  background-color: rgba(128, 128, 128, 0.11) !important;' +
                    '  border: 1px solid rgba(128, 128, 128, 0.14) !important;' +
                    '  text-align: center !important;' +
                    '  box-sizing: border-box !important;' +
                    '  transition: transform 90ms ease, background-color 120ms ease !important;' +
                    '}' +
                    '[data-ag-ctx-card="1"]:active {' +
                    '  transform: scale(0.96) !important;' +
                    '  background-color: rgba(128, 128, 128, 0.20) !important;' +
                    '}' +
                    '[data-ag-ctx-card="1"][data-ag-injected="photos"] {' +
                    '  order: 1 !important;' +
                    '}' +
                    '[data-ag-ctx-card="1"][data-ag-injected="camera"] {' +
                    '  order: 2 !important;' +
                    '}' +
                    '[data-ag-ctx-card="1"][data-ag-files-hooked="1"] {' +
                    '  order: 3 !important;' +
                    '}' +
                    '[data-ag-ctx-card="1"] > button,' +
                    '[data-ag-ctx-card="1"] > [role="button"],' +
                    '[data-ag-ctx-card="1"] > div {' +
                    '  display: flex !important;' +
                    '  flex-direction: column !important;' +
                    '  align-items: center !important;' +
                    '  justify-content: center !important;' +
                    '  gap: 8px !important;' +
                    '  width: 100% !important;' +
                    '  height: 100% !important;' +
                    '  padding: 0 !important;' +
                    '  margin: 0 !important;' +
                    '  background: transparent !important;' +
                    '  border: none !important;' +
                    '}' +
                    '[data-ag-ctx-card="1"] svg {' +
                    '  width: 24px !important;' +
                    '  height: 24px !important;' +
                    '  min-width: 24px !important;' +
                    '  min-height: 24px !important;' +
                    '  margin: 0 !important;' +
                    '  flex-shrink: 0 !important;' +
                    '}' +
                    '[data-ag-ctx-card="1"] span {' +
                    '  font-size: 13.5px !important;' +
                    '  font-weight: 500 !important;' +
                    '  line-height: 1.2 !important;' +
                    '  white-space: nowrap !important;' +
                    '}' +
                    '[data-ag-ctx-row="1"] {' +
                    '  grid-column: 1 / -1 !important;' +
                    '  order: 10 !important;' +
                    '  min-height: 48px !important;' +
                    '  border-radius: 12px !important;' +
                    '  margin: 0 !important;' +
                    '}' +
                    '[data-ag-ctx-row-first="1"] {' +
                    '  margin-top: 6px !important;' +
                    '  padding-top: 12px !important;' +
                    '  border-top: 1px solid rgba(128, 128, 128, 0.16) !important;' +
                    '  border-top-left-radius: 0 !important;' +
                    '  border-top-right-radius: 0 !important;' +
                    '}' +
                    '[data-ag-ctx-row="1"] svg {' +
                    '  width: 21px !important;' +
                    '  height: 21px !important;' +
                    '  flex-shrink: 0 !important;' +
                    '}';
                (document.head || document.documentElement).appendChild(style);
            }

            function isInsideFloatingOverlay(node) {
                var cur = node;
                for (var d = 0; d < 12 && cur && cur !== document.body; d++) {
                    var role = (cur.getAttribute && cur.getAttribute('role') || '').toLowerCase();
                    if (role === 'dialog' || role === 'menu' || role === 'listbox' ||
                        (cur.getAttribute && (cur.getAttribute('aria-modal') === 'true' ||
                            cur.hasAttribute('data-radix-popper-content-wrapper') ||
                            cur.hasAttribute('data-floating-ui-portal')))) {
                        return true;
                    }
                    try {
                        var cs = window.getComputedStyle(cur);
                        if (cs && (cs.position === 'fixed' || cs.position === 'absolute')) {
                            var z = parseInt(cs.zIndex || '0', 10) || 0;
                            if (z >= 5 || cs.position === 'fixed') return true;
                        }
                    } catch (e) {}
                    if (cur.parentElement) {
                        cur = cur.parentElement;
                    } else if (cur.getRootNode && cur.getRootNode() && cur.getRootNode().host) {
                        cur = cur.getRootNode().host;
                    } else {
                        break;
                    }
                }
                return false;
            }

            function findDirectFilesLeaf(root) {
                var all = queryAllDeep(root, '*');
                for (var i = all.length - 1; i >= 0; i--) {
                    var el = all[i];
                    if (el.getAttribute && el.getAttribute('data-ag-injected')) continue;
                    if (el.childElementCount > 0) continue;
                    // Never match chat message prose / markdown code spans
                    if (el.closest && el.closest('code, pre, p, article, blockquote, textarea')) continue;
                    var t = (el.textContent || '').trim();
                    if (!/^(files|文件)$/i.test(t)) continue;
                    var rect = el.getBoundingClientRect();
                    if (rect.width <= 0 || rect.height <= 0) continue;

                    // Walk up to find the interactive menu row whose parent also contains Folder & Mentions/Actions
                    // Note: parent.textContent concatenates sibling labels without spaces ("FilesFolderMentionsActions"),
                    // so do NOT use \b word boundaries here.
                    var row = el;
                    for (var depth = 0; depth < 6 && row && row.parentElement; depth++) {
                        var parent = row.parentElement;
                        var parentText = (parent.textContent || '').trim();
                        if (parentText.length <= 260 &&
                            /folder/i.test(parentText) &&
                            (/mentions/i.test(parentText) || /actions/i.test(parentText))) {
                            var rowText = (row.textContent || '').trim();
                            var rowTag = (row.tagName || '').toUpperCase();
                            var isInteractiveRow = rowTag === 'BUTTON' ||
                                row.getAttribute('role') === 'menuitem' ||
                                row.getAttribute('role') === 'button' ||
                                Boolean(row.querySelector && row.querySelector('button, [role="button"], svg'));
                            if (rowText.length <= 24 && !/folder/i.test(rowText) && isInteractiveRow && isInsideFloatingOverlay(parent)) {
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
                newIcon.setAttribute('width', '24');
                newIcon.setAttribute('height', '24');
                var oldSvg = row.querySelector('svg');
                if (oldSvg && oldSvg.parentNode) {
                    oldSvg.parentNode.replaceChild(newIcon, oldSvg);
                } else {
                    var oldIcon = row.querySelector('mat-icon, i, [class*="icon"], [class*="material-symbols"]');
                    if (oldIcon && oldIcon.parentNode) {
                        oldIcon.parentNode.replaceChild(newIcon, oldIcon);
                    } else if (row.firstChild) {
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

                    ensureAddContextCardStyle();
                    var filesRow = found.row;
                    var listContainer = found.listContainer;
                    var photosRow = listContainer.querySelector('[data-ag-injected="photos"]');
                    var cameraRow = listContainer.querySelector('[data-ag-injected="camera"]');

                    // Ensure direct finger tap on original Files row always opens file manager
                    if (!filesRow.getAttribute('data-ag-files-hooked')) {
                        filesRow.setAttribute('data-ag-files-hooked', '1');
                        filesRow.addEventListener('pointerdown', function() {
                            try { bridge.setNextUploadMode('files'); } catch (e) {}
                        }, true);
                    }

                    if (!photosRow || !cameraRow) {
                        if (photosRow) photosRow.remove();
                        if (cameraRow) cameraRow.remove();
                        photosRow = cloneNativeMenuRow(filesRow, 'photos', 'Photos', 'photos', 'photos');
                        cameraRow = cloneNativeMenuRow(filesRow, 'camera', 'Camera', 'camera', 'camera');
                        filesRow.insertAdjacentElement('afterend', cameraRow);
                        filesRow.insertAdjacentElement('afterend', photosRow);
                    }

                    // Apply 3-column upload card grid + full-width workspace context rows (zero React reparenting)
                    listContainer.setAttribute('data-ag-ctx-grid', '1');
                    filesRow.setAttribute('data-ag-ctx-card', '1');
                    photosRow.setAttribute('data-ag-ctx-card', '1');
                    cameraRow.setAttribute('data-ag-ctx-card', '1');

                    var kids = listContainer.children;
                    var firstContextRowTagged = false;
                    for (var c = 0; c < kids.length; c++) {
                        var ch = kids[c];
                        if (ch === filesRow || ch === photosRow || ch === cameraRow) continue;
                        var chTxt = (ch.textContent || '').trim();
                        if (/^add\s*context$/i.test(chTxt)) {
                            ch.setAttribute('data-ag-ctx-title', '1');
                        } else {
                            ch.setAttribute('data-ag-ctx-row', '1');
                            if (!firstContextRowTagged) {
                                ch.setAttribute('data-ag-ctx-row-first', '1');
                                firstContextRowTagged = true;
                            }
                        }
                    }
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

            // 8. Mobile-adapted Project Settings sheet: keep mobile layout everywhere,
            //    use a seamless transition curtain on enter/exit (zero desktop flash),
            //    and clamp ALL sub-dialogs/popovers (e.g. Add GitHub resources) strictly to phone width.
            (function initMobileProjectSettingsAdapter() {
                var psModeActive = false;
                var psEnteredAt = 0;
                var psDesktopSeen = false;
                var psTier2Applied = false;
                var psAutoClickedProject = false;
                var psPreferFirstProject = false;
                var psClosingRequested = false;
                var psWatchInterval = null;
                var psDomObserver = null;
                var psAdaptRaf = null;
                var psCurtainTimer = null;
                var psOriginalViewport = null;
                var psCreatedViewportMeta = false;
                var savedMobileWidth = 390;
                var activeZoomFactor = 1;
                var lastTouchedProjectName = '';
                var lastTouchedProjectAt = 0;

                var ignoreProjectLabelRe = /^(projects|customizations|remote control|conversations|copy project name|project settings|archive project|delete project|settings|general|appearance|shortcuts|models|give feedback|new conversation|now|\+|\d+[smhdw])$/i;

                function getThemeBgColor() {
                    try {
                        var bg = window.getComputedStyle(document.body).backgroundColor;
                        if (bg && bg !== 'rgba(0, 0, 0, 0)' && bg !== 'transparent') {
                            return bg;
                        }
                    } catch (e) {}
                    try {
                        if (window.matchMedia && window.matchMedia('(prefers-color-scheme: dark)').matches) {
                            return '#0f172a';
                        }
                    } catch (e) {}
                    return '#ffffff';
                }

                function showCurtain(maxMs) {
                    try {
                        if (psCurtainTimer !== null) {
                            clearTimeout(psCurtainTimer);
                            psCurtainTimer = null;
                        }
                        var curtain = document.getElementById('ag-ps-curtain');
                        if (!curtain) {
                            curtain = document.createElement('div');
                            curtain.id = 'ag-ps-curtain';
                            curtain.style.position = 'fixed';
                            curtain.style.top = '0';
                            curtain.style.left = '0';
                            curtain.style.right = '0';
                            curtain.style.bottom = '0';
                            curtain.style.width = '100vw';
                            curtain.style.height = '100dvh';
                            curtain.style.zIndex = '2147483647';
                            curtain.style.pointerEvents = 'none';
                            curtain.style.transition = 'opacity 140ms ease';
                            (document.body || document.documentElement).appendChild(curtain);
                        }
                        curtain.style.backgroundColor = getThemeBgColor();
                        curtain.style.display = 'block';
                        curtain.style.opacity = '1';
                        psCurtainTimer = setTimeout(function() {
                            hideCurtain();
                        }, maxMs || 1500);
                    } catch (e) {}
                }

                function hideCurtain() {
                    try {
                        if (psCurtainTimer !== null) {
                            clearTimeout(psCurtainTimer);
                            psCurtainTimer = null;
                        }
                        var curtain = document.getElementById('ag-ps-curtain');
                        if (!curtain) return;
                        curtain.style.opacity = '0';
                        curtain.style.pointerEvents = 'none';
                        setTimeout(function() {
                            try {
                                var c = document.getElementById('ag-ps-curtain');
                                if (c && c.style.opacity === '0') {
                                    c.style.display = 'none';
                                }
                            } catch (e2) {}
                        }, 160);
                    } catch (e) {}
                }

                function updateZoomMetrics() {
                    try {
                        var z = psTier2Applied ? activeZoomFactor : 1;
                        var realLayoutW = (document.documentElement && document.documentElement.clientWidth)
                            ? document.documentElement.clientWidth
                            : savedMobileWidth;
                        var effW = psTier2Applied
                            ? Math.max(300, Math.floor(realLayoutW / z))
                            : Math.max(300, Math.min(savedMobileWidth, realLayoutW));
                        var vh = window.innerHeight || 800;
                        var effH = Math.max(400, Math.floor(vh / z));
                        document.documentElement.style.setProperty('--ag-ps-zoom', z.toFixed(4));
                        document.documentElement.style.setProperty('--ag-ps-real-w', effW + 'px');
                        document.documentElement.style.setProperty('--ag-ps-real-h', effH + 'px');
                        try { window.scrollTo(0, 0); } catch (e2) {}
                    } catch (e) {}
                }

                function rememberTouchedProject(target) {
                    try {
                        if (!target || !target.closest) return;
                        if (target.closest('[role="menu"], [role="dialog"], [aria-modal="true"]')) return;
                        var el = target.closest('button, [role="button"], [role="treeitem"], li, a, div');
                        for (var depth = 0; depth < 4 && el; depth++) {
                            var rect = el.getBoundingClientRect ? el.getBoundingClientRect() : null;
                            if (rect && rect.height >= 24 && rect.height <= 64 && rect.width >= 60) {
                                var txt = (el.innerText || el.textContent || '').trim().replace(/\s+/g, ' ');
                                txt = txt.replace(/\s*\+\s*$/, '').trim();
                                if (txt.length >= 1 && txt.length <= 48 && !ignoreProjectLabelRe.test(txt)) {
                                    var bodyTxt = (document.body && document.body.innerText) ? document.body.innerText : '';
                                    if (/projects/i.test(bodyTxt)) {
                                        lastTouchedProjectName = txt;
                                        lastTouchedProjectAt = Date.now();
                                        return;
                                    }
                                }
                            }
                            el = el.parentElement;
                        }
                    } catch (e) {}
                }

                function ensureProjectSettingsStyle() {
                    if (document.getElementById('ag-ps-mobile-style')) return;
                    var style = document.createElement('style');
                    style.id = 'ag-ps-mobile-style';
                    style.textContent =
                        'html.ag-ps-active, html.ag-ps-active body {' +
                        '  overflow: hidden !important;' +
                        '  max-width: 100vw !important;' +
                        '  overscroll-behavior-x: none !important;' +
                        '}' +
                        '[data-ag-ps-bg-hidden="1"] {' +
                        '  visibility: hidden !important;' +
                        '  opacity: 0 !important;' +
                        '  pointer-events: none !important;' +
                        '}' +
                        '[data-ag-ps-dialog="1"] {' +
                        '  position: fixed !important;' +
                        '  inset: 0 !important;' +
                        '  top: 0 !important;' +
                        '  left: 0 !important;' +
                        '  right: 0 !important;' +
                        '  bottom: 0 !important;' +
                        '  width: 100vw !important;' +
                        '  max-width: 100vw !important;' +
                        '  min-width: 0 !important;' +
                        '  height: 100dvh !important;' +
                        '  max-height: 100dvh !important;' +
                        '  margin: 0 !important;' +
                        '  padding: 0 !important;' +
                        '  border-radius: 0 !important;' +
                        '  transform: none !important;' +
                        '  overflow: hidden !important;' +
                        '  box-sizing: border-box !important;' +
                        '  z-index: 2147483000 !important;' +
                        '}' +
                        '[data-ag-ps-wrap="1"] {' +
                        '  width: 100% !important;' +
                        '  max-width: 100% !important;' +
                        '  min-width: 0 !important;' +
                        '  height: 100% !important;' +
                        '  max-height: 100% !important;' +
                        '  margin: 0 !important;' +
                        '  padding: 0 !important;' +
                        '  border-radius: 0 !important;' +
                        '  box-sizing: border-box !important;' +
                        '}' +
                        'html.ag-ps-tier2 [data-ag-ps-layout="1"] {' +
                        '  zoom: var(--ag-ps-zoom, 2) !important;' +
                        '  width: var(--ag-ps-real-w, 390px) !important;' +
                        '  max-width: var(--ag-ps-real-w, 390px) !important;' +
                        '  height: var(--ag-ps-real-h, 780px) !important;' +
                        '  max-height: var(--ag-ps-real-h, 780px) !important;' +
                        '}' +
                        '[data-ag-ps-layout="1"] {' +
                        '  display: flex !important;' +
                        '  flex-direction: column !important;' +
                        '  width: 100% !important;' +
                        '  max-width: 100% !important;' +
                        '  min-width: 0 !important;' +
                        '  height: 100% !important;' +
                        '  max-height: 100% !important;' +
                        '  overflow: hidden !important;' +
                        '  box-sizing: border-box !important;' +
                        '}' +
                        '[data-ag-ps-nav="1"] {' +
                        '  width: calc(100% - 56px) !important;' +
                        '  min-width: 0 !important;' +
                        '  max-width: calc(100% - 56px) !important;' +
                        '  height: auto !important;' +
                        '  min-height: 54px !important;' +
                        '  max-height: 68px !important;' +
                        '  flex: 0 0 auto !important;' +
                        '  display: flex !important;' +
                        '  flex-direction: row !important;' +
                        '  flex-wrap: nowrap !important;' +
                        '  align-items: center !important;' +
                        '  gap: 8px !important;' +
                        '  overflow-x: auto !important;' +
                        '  overflow-y: hidden !important;' +
                        '  padding: 8px 12px !important;' +
                        '  box-sizing: border-box !important;' +
                        '  border-right: 1px solid rgba(128, 128, 128, 0.16) !important;' +
                        '  border-bottom: none !important;' +
                        '  -webkit-overflow-scrolling: touch !important;' +
                        '}' +
                        '[data-ag-ps-nav="1"] img {' +
                        '  display: none !important;' +
                        '}' +
                        '[data-ag-ps-nav="1"] div, [data-ag-ps-nav="1"] nav, [data-ag-ps-nav="1"] ul, [data-ag-ps-nav="1"] section {' +
                        '  display: flex !important;' +
                        '  flex-direction: row !important;' +
                        '  flex-wrap: nowrap !important;' +
                        '  align-items: center !important;' +
                        '  gap: 8px !important;' +
                        '  width: auto !important;' +
                        '  min-width: 0 !important;' +
                        '  max-width: none !important;' +
                        '  height: auto !important;' +
                        '  min-height: 0 !important;' +
                        '  max-height: none !important;' +
                        '  flex: 0 0 auto !important;' +
                        '  margin: 0 !important;' +
                        '  padding: 0 !important;' +
                        '  overflow: visible !important;' +
                        '}' +
                        '[data-ag-ps-nav="1"] button, [data-ag-ps-nav="1"] a, [data-ag-ps-nav="1"] [role="tab"], [data-ag-ps-nav="1"] [role="button"] {' +
                        '  white-space: nowrap !important;' +
                        '  flex: 0 0 auto !important;' +
                        '  width: auto !important;' +
                        '  min-width: 0 !important;' +
                        '  min-height: 38px !important;' +
                        '  padding: 8px 12px !important;' +
                        '  font-size: 13.5px !important;' +
                        '  line-height: 1.25 !important;' +
                        '}' +
                        '[data-ag-ps-nav-footer="1"] {' +
                        '  display: none !important;' +
                        '}' +
                        '[data-ag-ps-close="1"] {' +
                        '  position: fixed !important;' +
                        '  top: 7px !important;' +
                        '  right: 8px !important;' +
                        '  width: 40px !important;' +
                        '  height: 40px !important;' +
                        '  min-width: 40px !important;' +
                        '  min-height: 40px !important;' +
                        '  padding: 0 !important;' +
                        '  display: flex !important;' +
                        '  align-items: center !important;' +
                        '  justify-content: center !important;' +
                        '  background-color: rgba(128, 128, 128, 0.14) !important;' +
                        '  z-index: 2147483100 !important;' +
                        '  border-radius: 50% !important;' +
                        '}' +
                        '[data-ag-ps-close="1"] svg {' +
                        '  width: 22px !important;' +
                        '  height: 22px !important;' +
                        '  min-width: 22px !important;' +
                        '  min-height: 22px !important;' +
                        '}' +
                        '[data-ag-ps-close="1"] mat-icon, [data-ag-ps-close="1"] .material-icons, [data-ag-ps-close="1"] [class*="material-symbols"], [data-ag-ps-close="1"] [class*="google-symbols"] {' +
                        '  font-size: 22px !important;' +
                        '  width: 22px !important;' +
                        '  height: 22px !important;' +
                        '  line-height: 22px !important;' +
                        '}' +
                        'html.ag-ps-tier2 [data-ag-ps-close-outer="1"] {' +
                        '  zoom: var(--ag-ps-zoom, 2) !important;' +
                        '}' +
                        '[data-ag-ps-body="1"] {' +
                        '  width: 100% !important;' +
                        '  min-width: 0 !important;' +
                        '  max-width: 100% !important;' +
                        '  flex: 1 1 auto !important;' +
                        '  height: auto !important;' +
                        '  overflow-y: auto !important;' +
                        '  overflow-x: hidden !important;' +
                        '  padding: 16px !important;' +
                        '  border-top: 1px solid rgba(128, 128, 128, 0.22) !important;' +
                        '  box-sizing: border-box !important;' +
                        '  -webkit-overflow-scrolling: touch !important;' +
                        '}' +
                        '[data-ag-ps-body="1"] * {' +
                        '  max-width: 100% !important;' +
                        '  box-sizing: border-box !important;' +
                        '}' +
                        '[data-ag-ps-body="1"] button, [data-ag-ps-subdialog="1"] button, [data-ag-ps-inner-pop="1"] button {' +
                        '  min-width: 36px !important;' +
                        '  min-height: 38px !important;' +
                        '}' +
                        '[data-ag-ps-body="1"] button svg {' +
                        '  min-width: 18px !important;' +
                        '  min-height: 18px !important;' +
                        '}' +
                        '[data-ag-ps-body="1"] textarea {' +
                        '  width: 100% !important;' +
                        '  min-height: 110px !important;' +
                        '  font-size: 13px !important;' +
                        '}' +
                        '[data-ag-ps-wrap-row="1"] {' +
                        '  flex-wrap: wrap !important;' +
                        '  gap: 10px !important;' +
                        '}' +
                        'html.ag-ps-tier2 [data-ag-ps-subdialog="1"] {' +
                        '  zoom: var(--ag-ps-zoom, 2) !important;' +
                        '}' +
                        '[data-ag-ps-subdialog="1"], [data-ag-ps-inner-pop="1"] {' +
                        '  position: fixed !important;' +
                        '  top: 64px !important;' +
                        '  left: 10px !important;' +
                        '  right: auto !important;' +
                        '  bottom: auto !important;' +
                        '  width: calc(var(--ag-ps-real-w, 390px) - 20px) !important;' +
                        '  max-width: calc(var(--ag-ps-real-w, 390px) - 20px) !important;' +
                        '  min-width: 0 !important;' +
                        '  max-height: calc(var(--ag-ps-real-h, 780px) - 104px) !important;' +
                        '  overflow-y: auto !important;' +
                        '  overflow-x: hidden !important;' +
                        '  transform: none !important;' +
                        '  margin: 0 !important;' +
                        '  box-sizing: border-box !important;' +
                        '  z-index: 2147483200 !important;' +
                        '  -webkit-overflow-scrolling: touch !important;' +
                        '}' +
                        '[data-ag-ps-subdialog="1"] *, [data-ag-ps-inner-pop="1"] * {' +
                        '  max-width: 100% !important;' +
                        '  min-width: 0 !important;' +
                        '  box-sizing: border-box !important;' +
                        '}' +
                        '[data-ag-ps-pop-ancestor="1"] {' +
                        '  transform: none !important;' +
                        '  left: 0 !important;' +
                        '  top: 0 !important;' +
                        '}' +
                        '[data-ag-ps-subdialog="1"] input, [data-ag-ps-inner-pop="1"] input {' +
                        '  max-width: 100% !important;' +
                        '}';
                    (document.head || document.documentElement).appendChild(style);
                }

                function clearPsTags() {
                    var attrs = [
                        'data-ag-ps-dialog', 'data-ag-ps-wrap', 'data-ag-ps-layout',
                        'data-ag-ps-nav', 'data-ag-ps-nav-footer', 'data-ag-ps-body',
                        'data-ag-ps-close', 'data-ag-ps-close-outer', 'data-ag-ps-bg-hidden',
                        'data-ag-ps-subdialog', 'data-ag-ps-inner-pop', 'data-ag-ps-pop-ancestor', 'data-ag-ps-wrap-row'
                    ];
                    for (var i = 0; i < attrs.length; i++) {
                        try {
                            var els = document.querySelectorAll('[' + attrs[i] + ']');
                            for (var j = 0; j < els.length; j++) {
                                els[j].removeAttribute(attrs[i]);
                                if (attrs[i] === 'data-ag-ps-dialog') {
                                    els[j].style.removeProperty('background-color');
                                }
                            }
                        } catch (e) {}
                    }
                }

                function getVisibleDialogs() {
                    var result = [];
                    var candidates = document.querySelectorAll('[role="dialog"], [aria-modal="true"]');
                    for (var i = 0; i < candidates.length; i++) {
                        var el = candidates[i];
                        if (el.id === 'ag-ps-curtain') continue;
                        if (isElVisible(el)) {
                            var r = el.getBoundingClientRect();
                            if (r.width >= 140 && r.height >= 80) {
                                result.push(el);
                            }
                        }
                    }
                    return result;
                }

                function looksLikeDesktopSettings(el) {
                    var txt = (el.innerText || el.textContent || '');
                    var hasProjectPanel = /resources/i.test(txt) && (/add resource/i.test(txt) || /setup script/i.test(txt) || /delete project/i.test(txt) || /manage project/i.test(txt));
                    var hasProjectsSection = /\bprojects\b/i.test(txt) && /\bgeneral\b/i.test(txt) && /\bappearance\b/i.test(txt);
                    return hasProjectPanel || hasProjectsSection;
                }

                function findTwoColumnLayout(dialog) {
                    var all = [dialog];
                    var desc = dialog.querySelectorAll('div, section, main');
                    for (var i = 0; i < desc.length; i++) all.push(desc[i]);

                    for (var k = 0; k < all.length; k++) {
                        var box = all[k];
                        if (!isElVisible(box)) continue;
                        var kids = [];
                        for (var c = 0; c < box.children.length; c++) {
                            var ch = box.children[c];
                            if (isElVisible(ch)) kids.push(ch);
                        }
                        if (kids.length !== 2) continue;

                        var r0 = kids[0].getBoundingClientRect();
                        var r1 = kids[1].getBoundingClientRect();
                        var sideBySide = (r0.left + r0.width * 0.5 < r1.left + 16) && Math.abs(r0.top - r1.top) < 80;
                        var alreadyTagged = box.getAttribute('data-ag-ps-layout') === '1';
                        if (!sideBySide && !alreadyTagged) continue;

                        var t0 = (kids[0].innerText || kids[0].textContent || '');
                        var t1 = (kids[1].innerText || kids[1].textContent || '');
                        var leftLooksLikeNav = (/\bgeneral\b/i.test(t0) || /\bprojects\b/i.test(t0)) && (/\bappearance\b/i.test(t0) || /\bmodels\b/i.test(t0));
                        var rightLooksLikeBody = /resources|setup script|manage project|general|appearance|shortcuts|models/i.test(t1);
                        if (leftLooksLikeNav && rightLooksLikeBody) {
                            return { container: box, nav: kids[0], body: kids[1] };
                        }
                    }
                    return null;
                }

                function tagCloseButton(mainDialog, layoutContainer) {
                    try {
                        var btns = mainDialog.querySelectorAll('button, [role="button"]');
                        var mRect = mainDialog.getBoundingClientRect();
                        for (var i = 0; i < btns.length; i++) {
                            var b = btns[i];
                            if (!isElVisible(b)) continue;
                            if (b.closest && b.closest('[data-ag-ps-body="1"]')) continue;
                            var aria = (b.getAttribute('aria-label') || '').toLowerCase();
                            var txt = (b.innerText || b.textContent || '').trim();
                            var br = b.getBoundingClientRect();
                            var isNearTopRight = br.top <= mRect.top + 140 && br.right >= mRect.right - 140 && br.width <= 96 && br.height <= 96;
                            var isClose = aria.indexOf('close') !== -1 || aria.indexOf('关闭') !== -1 || txt === '×' || txt === '✕' || txt === 'X' || (isNearTopRight && b.querySelector('svg') && txt.length <= 2);
                            if (isClose) {
                                b.setAttribute('data-ag-ps-close', '1');
                                if (!layoutContainer || !layoutContainer.contains(b)) {
                                    b.setAttribute('data-ag-ps-close-outer', '1');
                                }
                                return;
                            }
                        }
                    } catch (e) {}
                }

                function tagNavFooters(nav) {
                    try {
                        var nodes = nav.querySelectorAll('div, section, footer, a, button');
                        for (var i = 0; i < nodes.length; i++) {
                            var el = nodes[i];
                            var txt = (el.innerText || el.textContent || '').trim();
                            if (!txt) continue;
                            if (/give feedback/i.test(txt) || /@[a-z0-9.-]+\.[a-z]{2,}/i.test(txt)) {
                                if (!/\bprojects\b/i.test(txt) && !/\bgeneral\b/i.test(txt) && !/\bappearance\b/i.test(txt)) {
                                    el.setAttribute('data-ag-ps-nav-footer', '1');
                                }
                            }
                        }
                    } catch (e) {}
                }

                function tagDangerRowWrap(body) {
                    try {
                        var btns = body.querySelectorAll('button, [role="button"]');
                        for (var i = 0; i < btns.length; i++) {
                            var t = (btns[i].innerText || btns[i].textContent || '').trim();
                            if (/^delete project$/i.test(t) && btns[i].parentElement) {
                                btns[i].parentElement.setAttribute('data-ag-ps-wrap-row', '1');
                            }
                        }
                    } catch (e) {}
                }

                var psNonProjectTabRe = /^(settings|general|appearance|shortcuts|models|give feedback|feedback|projects|project settings|account|billing|customizations|remote control|client settings|profile|close|×|✕|x)$/i;

                function maybeAutoSelectTouchedProject(nav, body) {
                    if (psAutoClickedProject) return;
                    var hasFreshTouched = Boolean(lastTouchedProjectName && (Date.now() - lastTouchedProjectAt) <= 25000);
                    if (!hasFreshTouched && !psPreferFirstProject) return;

                    var bodyTxt = (body.innerText || body.textContent || '');
                    if (hasFreshTouched && /resources/i.test(bodyTxt) && /setup script/i.test(bodyTxt)) {
                        psAutoClickedProject = true;
                        // Scroll active item in nav into view
                        try {
                            var items0 = nav.querySelectorAll('button, a, [role="tab"], [role="button"]');
                            var tl0 = lastTouchedProjectName.toLowerCase();
                            for (var k = 0; k < items0.length; k++) {
                                if ((items0[k].innerText || '').trim().toLowerCase() === tl0) {
                                    items0[k].scrollIntoView({ inline: 'center', block: 'nearest' });
                                    break;
                                }
                            }
                        } catch (e) {}
                        return;
                    }

                    if (hasFreshTouched) {
                        var items = nav.querySelectorAll('button, a, [role="tab"], [role="button"], li, div');
                        var targetLower = lastTouchedProjectName.toLowerCase();
                        for (var i = 0; i < items.length; i++) {
                            var it = items[i];
                            if (it.childElementCount > 3) continue;
                            var itTxt = (it.innerText || it.textContent || '').trim().toLowerCase();
                            if (itTxt === targetLower) {
                                psAutoClickedProject = true;
                                try { it.click(); } catch (e) {}
                                try { it.scrollIntoView({ inline: 'center', block: 'nearest' }); } catch (e) {}
                                setTimeout(function() {
                                    try { it.scrollIntoView({ inline: 'center', block: 'nearest' }); } catch (e2) {}
                                }, 140);
                                return;
                            }
                        }
                    }

                    if (psPreferFirstProject) {
                        var navBtns = nav.querySelectorAll('button, a, [role="tab"], [role="button"]');
                        for (var j = 0; j < navBtns.length; j++) {
                            var btn = navBtns[j];
                            if (btn.getAttribute('data-ag-ps-nav-footer') === '1' || btn.getAttribute('data-ag-ps-close') === '1') continue;
                            if (btn.closest && btn.closest('[data-ag-ps-nav-footer="1"]')) continue;
                            if (btn.querySelector && btn.querySelector('img, picture, canvas')) continue;
                            var bTxt = (btn.innerText || btn.textContent || '').trim().replace(/\s+/g, ' ');
                            if (bTxt.length < 1 || bTxt.length > 48) continue;
                            if (psNonProjectTabRe.test(bTxt)) continue;
                            if (/@/.test(bTxt)) continue;
                            psAutoClickedProject = true;
                            try { btn.click(); } catch (e) {}
                            try { btn.scrollIntoView({ inline: 'center', block: 'nearest' }); } catch (e) {}
                            (function(selectedBtn) {
                                setTimeout(function() {
                                    try { selectedBtn.scrollIntoView({ inline: 'center', block: 'nearest' }); } catch (e2) {}
                                }, 150);
                            })(btn);
                            return;
                        }
                    }
                }

                function unwrapBackdropCard(el) {
                    try {
                        var vw = (document.documentElement && document.documentElement.clientWidth) ? document.documentElement.clientWidth : 860;
                        var vh = window.innerHeight || 1600;
                        var r = el.getBoundingClientRect();
                        if (r.width >= vw * 0.85 && r.height >= vh * 0.85) {
                            var visibleKids = [];
                            for (var i = 0; i < el.children.length; i++) {
                                if (isElVisible(el.children[i])) visibleKids.push(el.children[i]);
                            }
                            if (visibleKids.length === 1) {
                                var kr = visibleKids[0].getBoundingClientRect();
                                if (kr.width < vw * 0.95 && kr.height < vh * 0.95 && kr.width > 120) {
                                    return visibleKids[0];
                                }
                            }
                        }
                    } catch (e) {}
                    return el;
                }

                function isMainAppShell(el) {
                    if (!el) return true;
                    var id = (el.id || '').toLowerCase();
                    if (id === 'root' || id === 'app' || id === '__next' || id === 'ag-ps-curtain') return true;
                    var tag = (el.tagName || '').toUpperCase();
                    if (tag === 'MAIN' || tag === 'NAV' || tag === 'ASIDE' || tag === 'HEADER') return true;
                    try {
                        if (el.querySelector && el.querySelector('nav, aside, [role="navigation"]')) return true;
                        var t = (el.innerText || el.textContent || '');
                        if (/\bnew conversation\b/i.test(t) && (/\bcustomizations\b/i.test(t) || /\bremote control\b/i.test(t) || /\bwelcome back\b/i.test(t))) {
                            return true;
                        }
                    } catch (e) {}
                    return false;
                }

                function adaptSubPopups(mainDialog, layoutContainer) {
                    try {
                        // Clear stale subdialog tags first so unmounted/changed nodes re-evaluate cleanly
                        var oldSubs = document.querySelectorAll('[data-ag-ps-subdialog="1"], [data-ag-ps-inner-pop="1"], [data-ag-ps-pop-ancestor="1"]');
                        for (var o = 0; o < oldSubs.length; o++) {
                            oldSubs[o].removeAttribute('data-ag-ps-subdialog');
                            oldSubs[o].removeAttribute('data-ag-ps-inner-pop');
                            oldSubs[o].removeAttribute('data-ag-ps-pop-ancestor');
                        }

                        var popupHintsRe = /add github|filter resources|google drive|upload file|upload files|missing a repository|configure on github|confirm delete|permanently delete|are you sure|github|repository|repositories|add resource/i;
                        var candidates = [];

                        // 1. Explicit semantic popups/dialogs/menus/portals (never generic data-state="open")
                        var semantic = document.querySelectorAll(
                            '[role="dialog"], [aria-modal="true"], [role="menu"], [role="listbox"], ' +
                            '[data-radix-popper-content-wrapper], [data-floating-ui-portal]'
                        );
                        for (var i = 0; i < semantic.length; i++) candidates.push(semantic[i]);

                        // 2. Portal overlays directly under document.body (strictly excluding main app shell)
                        var bodyKids = document.body ? document.body.children : [];
                        for (var b = 0; b < bodyKids.length; b++) {
                            var bk = bodyKids[b];
                            if (!bk || bk === mainDialog || bk.contains(mainDialog) || isMainAppShell(bk)) continue;
                            if (!isElVisible(bk)) continue;
                            var bStyle = window.getComputedStyle(bk);
                            var bPos = bStyle ? bStyle.position : '';
                            var bZ = parseInt(bStyle && bStyle.zIndex ? bStyle.zIndex : '0', 10) || 0;
                            if (bPos === 'fixed' || bPos === 'absolute' || bZ >= 10) {
                                candidates.push(bk);
                            }
                        }

                        // 3. Floating popovers nested inside mainDialog (e.g. Add GitHub resources popover)
                        var nested = mainDialog.querySelectorAll('div, section, form');
                        for (var n = 0; n < nested.length; n++) {
                            var nel = nested[n];
                            if (nel === mainDialog || nel === layoutContainer || isMainAppShell(nel)) continue;
                            if (nel.getAttribute('data-ag-ps-nav') === '1' || nel.getAttribute('data-ag-ps-body') === '1' || nel.getAttribute('data-ag-ps-wrap') === '1') continue;
                            if (!isElVisible(nel)) continue;
                            var ns = window.getComputedStyle(nel);
                            if (!ns) continue;
                            if (ns.position === 'fixed' || ns.position === 'absolute') {
                                var nr = nel.getBoundingClientRect();
                                var nTxt = (nel.innerText || nel.textContent || '');
                                var looksLikePopover = (nr.width >= 180 && nr.height >= 90 && popupHintsRe.test(nTxt) && (nel.querySelector('input') || /add github|filter resources|google drive|upload/i.test(nTxt)));
                                if (looksLikePopover) {
                                    candidates.push(nel);
                                }
                            }
                        }

                        var tagged = [];
                        for (var c = 0; c < candidates.length; c++) {
                            var el = candidates[c];
                            if (!el || el === mainDialog || el.contains(mainDialog) || isMainAppShell(el)) continue;
                            if (!isElVisible(el)) continue;

                            var rect = el.getBoundingClientRect();
                            if (rect.width < 150 || rect.height < 64) continue;
                            if (el.getAttribute('data-ag-ps-nav') === '1' || el.getAttribute('data-ag-ps-body') === '1' || el.getAttribute('data-ag-ps-layout') === '1') continue;

                            var txt = (el.innerText || el.textContent || '');
                            var isExplicitDialog = el.getAttribute('role') === 'dialog' || el.getAttribute('aria-modal') === 'true' || el.getAttribute('role') === 'menu';
                            if (!isExplicitDialog && !popupHintsRe.test(txt) && !el.querySelector('input[type="checkbox"], input[placeholder*="Filter" i]')) continue;

                            var target = unwrapBackdropCard(el);
                            if (isMainAppShell(target)) continue;

                            // Avoid tagging both parent and child
                            var duplicate = false;
                            for (var t = 0; t < tagged.length; t++) {
                                if (tagged[t] === target || tagged[t].contains(target) || target.contains(tagged[t])) {
                                    duplicate = true;
                                    break;
                                }
                            }
                            if (duplicate) continue;

                            // Neutralize any FloatingUI/Radix transform wrapper ancestor that would shift position:fixed
                            var anc = target.parentElement;
                            for (var a = 0; a < 3 && anc && anc !== document.body && anc !== mainDialog && anc !== layoutContainer; a++) {
                                try {
                                    var ancStyle = window.getComputedStyle(anc);
                                    if (ancStyle && ancStyle.transform && ancStyle.transform !== 'none') {
                                        anc.setAttribute('data-ag-ps-pop-ancestor', '1');
                                    }
                                } catch (eA) {}
                                anc = anc.parentElement;
                            }

                            var isInsideZoomedLayout = Boolean(layoutContainer && layoutContainer.contains(target));
                            if (isInsideZoomedLayout) {
                                target.setAttribute('data-ag-ps-inner-pop', '1');
                            } else {
                                target.setAttribute('data-ag-ps-subdialog', '1');
                            }
                            tagged.push(target);
                        }
                    } catch (e) {}
                }

                function applyTier2ViewportFallback() {
                    if (psTier2Applied || !psModeActive) return;
                    psTier2Applied = true;
                    try {
                        var meta = document.querySelector('meta[name="viewport"]');
                        if (meta) {
                            psOriginalViewport = meta.getAttribute('content') || 'width=device-width, initial-scale=1.0';
                            psCreatedViewportMeta = false;
                        } else {
                            meta = document.createElement('meta');
                            meta.setAttribute('name', 'viewport');
                            (document.head || document.documentElement).appendChild(meta);
                            psOriginalViewport = 'width=device-width, initial-scale=1.0';
                            psCreatedViewportMeta = true;
                        }
                        var targetW = 860;
                        var initScale = (savedMobileWidth / targetW).toFixed(4);
                        activeZoomFactor = Math.min(2.4, Math.max(1.75, targetW / savedMobileWidth));
                        meta.setAttribute('content', 'width=' + targetW + ', initial-scale=' + initScale);
                        document.documentElement.classList.add('ag-ps-tier2');
                        updateZoomMetrics();
                        if (typeof window.__agSetWideBreakpoint === 'function') {
                            window.__agSetWideBreakpoint(true, targetW);
                        }
                    } catch (e) {}
                }

                function adaptOpenDialogs() {
                    if (!psModeActive) return;
                    updateZoomMetrics();
                    var dialogs = getVisibleDialogs();
                    if (dialogs.length === 0) return;

                    var mainDialog = null;
                    for (var i = 0; i < dialogs.length; i++) {
                        if (looksLikeDesktopSettings(dialogs[i])) {
                            mainDialog = dialogs[i];
                            break;
                        }
                    }

                    if (mainDialog) {
                        var firstTimeSeen = !psDesktopSeen;
                        psDesktopSeen = true;
                        mainDialog.setAttribute('data-ag-ps-dialog', '1');
                        var layout = findTwoColumnLayout(mainDialog);
                        var layoutContainer = layout ? layout.container : null;
                        if (layout) {
                            layout.container.setAttribute('data-ag-ps-layout', '1');
                            layout.nav.setAttribute('data-ag-ps-nav', '1');
                            layout.body.setAttribute('data-ag-ps-body', '1');
                            try {
                                var bodyBg = window.getComputedStyle(layout.body).backgroundColor;
                                if (bodyBg && bodyBg !== 'rgba(0, 0, 0, 0)' && bodyBg !== 'transparent') {
                                    mainDialog.style.setProperty('background-color', bodyBg, 'important');
                                } else {
                                    mainDialog.style.setProperty('background-color', getThemeBgColor(), 'important');
                                }
                            } catch (e) {}
                            var p = layout.container.parentElement;
                            while (p && p !== mainDialog && p !== document.body) {
                                p.setAttribute('data-ag-ps-wrap', '1');
                                p = p.parentElement;
                            }
                            tagNavFooters(layout.nav);
                            tagDangerRowWrap(layout.body);
                            maybeAutoSelectTouchedProject(layout.nav, layout.body);
                        }
                        tagCloseButton(mainDialog, layoutContainer);
                        adaptSubPopups(mainDialog, layoutContainer);

                        // Hide underlying desktop headers & any stray top-right account avatar while Project Settings is open
                        try {
                            var vwPs = (document.documentElement && document.documentElement.clientWidth) || window.innerWidth || 860;
                            var bKids = document.body ? document.body.children : [];
                            for (var bkIdx = 0; bkIdx < bKids.length; bkIdx++) {
                                var bEl = bKids[bkIdx];
                                if (!bEl || bEl === mainDialog || bEl.contains(mainDialog) || bEl.id === 'ag-ps-curtain') continue;
                                if (isMainAppShell(bEl)) {
                                    bEl.setAttribute('data-ag-ps-bg-hidden', '1');
                                }
                            }
                            var bgHeaders = document.querySelectorAll('header');
                            for (var bh = 0; bh < bgHeaders.length; bh++) {
                                var hdr = bgHeaders[bh];
                                if (!hdr || hdr === mainDialog || hdr.contains(mainDialog) || mainDialog.contains(hdr)) continue;
                                hdr.setAttribute('data-ag-ps-bg-hidden', '1');
                            }
                            var strayAvatars = document.querySelectorAll('img, [aria-label*="Google Account" i], [aria-label*="Account" i], [data-ogsr-up]');
                            for (var sa = 0; sa < strayAvatars.length; sa++) {
                                var av = strayAvatars[sa];
                                if (!av || av === mainDialog || av.contains(mainDialog)) continue;
                                if (av.closest && av.closest('[data-ag-ps-body="1"], [data-ag-ps-subdialog="1"], [data-ag-ps-inner-pop="1"]')) continue;
                                var avr = av.getBoundingClientRect();
                                var isTopRightCorner = avr.width > 4 && avr.height > 4 && avr.width <= 96 && avr.height <= 96 &&
                                    avr.top >= -10 && avr.top <= 90 && avr.right >= vwPs - 120;
                                var isGoogleAcc = /google account/i.test(av.getAttribute('aria-label') || '') || av.hasAttribute('data-ogsr-up');
                                if (isTopRightCorner || isGoogleAcc) {
                                    var targetAv = (av.closest && av.closest('button, a, [role="button"]')) || av;
                                    if (targetAv !== mainDialog && !targetAv.contains(mainDialog) && targetAv.getAttribute('data-ag-ps-close') !== '1') {
                                        targetAv.setAttribute('data-ag-ps-bg-hidden', '1');
                                    }
                                }
                            }
                        } catch (eBg) {}

                        if (firstTimeSeen) {
                            requestAnimationFrame(function() {
                                updateZoomMetrics();
                                setTimeout(hideCurtain, 50);
                            });
                        }
                    }
                }

                var psMissingTicks = 0;
                var lastPsTriggerAt = 0;

                function scheduleAdapt() {
                    if (!psModeActive || psAdaptRaf !== null) return;
                    psAdaptRaf = requestAnimationFrame(function() {
                        psAdaptRaf = null;
                        if (!psModeActive) return;
                        var dialogs = getVisibleDialogs();
                        if (dialogs.length === 0 && psClosingRequested) {
                            exitProjectSettingsMode();
                            return;
                        }
                        adaptOpenDialogs();
                    });
                }

                function prepareExitProjectSettings() {
                    if (!psModeActive) return;
                    psClosingRequested = true;
                    showCurtain(900);
                }

                function exitProjectSettingsMode() {
                    if (!psModeActive && !psTier2Applied) return;
                    var hadTier2 = psTier2Applied;
                    if (hadTier2) {
                        showCurtain(700);
                    }
                    psModeActive = false;
                    psDesktopSeen = false;
                    psAutoClickedProject = false;
                    psPreferFirstProject = false;
                    psClosingRequested = false;
                    psMissingTicks = 0;
                    if (psWatchInterval !== null) {
                        clearInterval(psWatchInterval);
                        psWatchInterval = null;
                    }
                    if (psDomObserver) {
                        try { psDomObserver.disconnect(); } catch (e) {}
                        psDomObserver = null;
                    }
                    if (psAdaptRaf !== null) {
                        cancelAnimationFrame(psAdaptRaf);
                        psAdaptRaf = null;
                    }
                    clearPsTags();
                    try {
                        document.documentElement.classList.remove('ag-ps-active');
                        document.documentElement.classList.remove('ag-ps-tier2');
                        document.documentElement.style.removeProperty('--ag-ps-zoom');
                        document.documentElement.style.removeProperty('--ag-ps-real-w');
                        document.documentElement.style.removeProperty('--ag-ps-real-h');
                    } catch (e) {}
                    if (psTier2Applied) {
                        psTier2Applied = false;
                        activeZoomFactor = 1;
                        try {
                            var meta = document.querySelector('meta[name="viewport"]');
                            if (meta) {
                                if (psCreatedViewportMeta) {
                                    meta.remove();
                                } else {
                                    meta.setAttribute('content', psOriginalViewport || 'width=device-width, initial-scale=1.0');
                                }
                            }
                        } catch (e) {}
                    }
                    try {
                        if (typeof window.__agSetWideBreakpoint === 'function') {
                            window.__agSetWideBreakpoint(false);
                        }
                    } catch (e) {}
                    try { window.scrollTo(0, 0); } catch (e) {}
                    setTimeout(hideCurtain, hadTier2 ? 120 : 40);
                }

                window.__agPrepareExitProjectSettings = prepareExitProjectSettings;
                window.__agExitProjectSettingsMode = exitProjectSettingsMode;

                function enterProjectSettingsMode() {
                    ensureProjectSettingsStyle();
                    if (!psModeActive) {
                        savedMobileWidth = Math.max(320, Math.min(
                            (document.documentElement && document.documentElement.clientWidth) || window.innerWidth || (window.screen ? window.screen.width : 390),
                            480
                        ));
                    }
                    psModeActive = true;
                    psEnteredAt = Date.now();
                    psDesktopSeen = false;
                    psAutoClickedProject = false;
                    psClosingRequested = false;
                    psMissingTicks = 0;
                    activeZoomFactor = 1;
                    document.documentElement.classList.add('ag-ps-active');

                    // Remove any injected mobile-settings rows cleanly before React transitions
                    try {
                        var oldRows = document.querySelectorAll('[data-ag-ps-mobile-entry="1"], [data-ag-client-settings-entry="1"]');
                        for (var r = 0; r < oldRows.length; r++) oldRows[r].remove();
                    } catch (e) {}

                    try {
                        if (typeof window.__agSetWideBreakpoint === 'function') {
                            window.__agSetWideBreakpoint(true, 1024);
                        }
                    } catch (e) {}

                    if (psDomObserver) {
                        try { psDomObserver.disconnect(); } catch (e) {}
                    }
                    try {
                        if (typeof MutationObserver !== 'undefined' && document.body) {
                            psDomObserver = new MutationObserver(function() {
                                scheduleAdapt();
                            });
                            psDomObserver.observe(document.body, {
                                childList: true,
                                subtree: true,
                                attributes: true,
                                attributeFilter: ['style', 'class', 'data-state', 'aria-hidden']
                            });
                        }
                    } catch (e) {}

                    setTimeout(adaptOpenDialogs, 50);
                    setTimeout(function() {
                        adaptOpenDialogs();
                        if (psModeActive && !psDesktopSeen && !psTier2Applied) {
                            applyTier2ViewportFallback();
                            setTimeout(adaptOpenDialogs, 90);
                            setTimeout(adaptOpenDialogs, 240);
                            setTimeout(adaptOpenDialogs, 500);
                            setTimeout(adaptOpenDialogs, 900);
                        }
                    }, 150);

                    if (psWatchInterval !== null) clearInterval(psWatchInterval);
                    psWatchInterval = setInterval(function() {
                        if (!psModeActive) {
                            clearInterval(psWatchInterval);
                            psWatchInterval = null;
                            return;
                        }
                        adaptOpenDialogs();
                        var elapsed = Date.now() - psEnteredAt;
                        if (!psDesktopSeen && elapsed >= 2200) {
                            exitProjectSettingsMode();
                            setTimeout(injectProjectsRowIntoMobileSettings, 120);
                            return;
                        }
                        var grace = psDesktopSeen ? 400 : 2000;
                        if (!psClosingRequested && elapsed < grace) return;
                        if (getVisibleDialogs().length === 0) {
                            psMissingTicks++;
                            if (psClosingRequested || psMissingTicks >= 2) {
                                exitProjectSettingsMode();
                            }
                        } else {
                            psMissingTicks = 0;
                        }
                    }, 180);
                }

                function triggerProjectSettingsEnter(preferFirstProject) {
                    var now = Date.now();
                    if (now - lastPsTriggerAt < 500) return;
                    lastPsTriggerAt = now;
                    psPreferFirstProject = Boolean(preferFirstProject);
                    showCurtain(1800);
                    setTimeout(enterProjectSettingsMode, 35);
                }

                function isProjectSettingsMenuItem(target) {
                    var el = target;
                    for (var d = 0; d < 6 && el && el !== document.body; d++) {
                        var txt = (el.innerText || el.textContent || '').trim().replace(/\s+/g, ' ');
                        if (txt.length >= 4 && txt.length <= 52 &&
                            (/\bproject\s+settings\b|项目设置/i.test(txt)) &&
                            !(/copy project|archive project|delete project/i.test(txt))) {
                            var rect = el.getBoundingClientRect ? el.getBoundingClientRect() : null;
                            if (rect && rect.height >= 16 && rect.height <= 88 && rect.width >= 60 && rect.width <= 380) {
                                return true;
                            }
                        }
                        el = el.parentElement;
                    }
                    return false;
                }

                // Also inject native-styled "Projects" & "Client Settings" entry rows inside the Mobile Settings Sheet
                // so users can reach Project Settings and the native Android Control Center naturally.
                function injectProjectsRowIntoMobileSettings() {
                    try {
                        if (psModeActive) return;
                        var isChildFrame = false;
                        try { isChildFrame = (window !== window.top); } catch (e) { isChildFrame = true; }
                        var needProjectsEntry = !isChildFrame;
                        var hasProjectsEntry = Boolean(document.querySelector('[data-ag-ps-mobile-entry="1"]'));
                        var hasClientEntry = Boolean(document.querySelector('[data-ag-client-settings-entry="1"]'));
                        if ((!needProjectsEntry || hasProjectsEntry) && hasClientEntry) return;
                        var dialogs = getVisibleDialogs();
                        for (var i = 0; i < dialogs.length; i++) {
                            var dlg = dialogs[i];
                            if (looksLikeDesktopSettings(dlg)) continue;
                            var dTxt = (dlg.innerText || dlg.textContent || '');
                            if (!/\bgeneral\b/i.test(dTxt) || !/\bmodels\b/i.test(dTxt) || !/\bappearance\b/i.test(dTxt)) continue;

                            var rows = dlg.querySelectorAll('button, [role="button"], a, li, div');
                            var modelsRow = null;
                            for (var r = 0; r < rows.length; r++) {
                                var cand = rows[r];
                                if (cand.getAttribute('data-ag-ps-mobile-entry') || cand.getAttribute('data-ag-client-settings-entry')) continue;
                                var ct = (cand.innerText || cand.textContent || '').trim().replace(/\s+/g, ' ');
                                if (/^models(\s*[>›])?$/i.test(ct)) {
                                    var cr = cand.getBoundingClientRect();
                                    if (cr.height >= 32 && cr.height <= 84 && cr.width >= 180) {
                                        modelsRow = cand;
                                        break;
                                    }
                                }
                            }
                            if (!modelsRow || !modelsRow.parentElement) continue;
                            // Walk up one level if Models text is inside a row wrapper whose sibling is Appearance/Give Feedback
                            var rowEl = modelsRow;
                            if (rowEl.parentElement && rowEl.parentElement !== dlg) {
                                var pTxt = (rowEl.parentElement.innerText || '');
                                if (!/appearance/i.test(pTxt) && !/give feedback/i.test(pTxt)) {
                                    rowEl = rowEl.parentElement;
                                }
                            }
                            if (!rowEl.parentElement) continue;

                            var anchorAfterModels = rowEl;
                            if (needProjectsEntry) {
                                var existingProj = rowEl.parentElement.querySelector('[data-ag-ps-mobile-entry="1"]');
                                if (!existingProj) {
                                    var cloned = rowEl.cloneNode(true);
                                    cloned.setAttribute('data-ag-ps-mobile-entry', '1');
                                    if (cloned.id) cloned.removeAttribute('id');
                                    var walker = document.createTreeWalker(cloned, NodeFilter.SHOW_TEXT, null);
                                    var tn = walker.nextNode();
                                    while (tn) {
                                        if (/^models$/i.test((tn.nodeValue || '').trim())) {
                                            tn.nodeValue = 'Projects';
                                            break;
                                        }
                                        tn = walker.nextNode();
                                    }
                                    cloned.addEventListener('click', function(ev) {
                                        ev.preventDefault();
                                        ev.stopPropagation();
                                        triggerProjectSettingsEnter(true);
                                    });
                                    rowEl.insertAdjacentElement('afterend', cloned);
                                    existingProj = cloned;
                                }
                                anchorAfterModels = existingProj;
                            }

                            if (!rowEl.parentElement.querySelector('[data-ag-client-settings-entry="1"]') &&
                                bridge && typeof bridge.openClientSettings === 'function') {
                                var clientRow = rowEl.cloneNode(true);
                                clientRow.setAttribute('data-ag-client-settings-entry', '1');
                                if (clientRow.id) clientRow.removeAttribute('id');
                                var cWalker = document.createTreeWalker(clientRow, NodeFilter.SHOW_TEXT, null);
                                var ctn = cWalker.nextNode();
                                while (ctn) {
                                    if (/^models$/i.test((ctn.nodeValue || '').trim())) {
                                        ctn.nodeValue = 'Client Settings';
                                        break;
                                    }
                                    ctn = cWalker.nextNode();
                                }
                                // Keep the exact native '>' chevron and push the native sub-page smoothly over Settings (zero flash)
                                clientRow.addEventListener('click', function(ev) {
                                    ev.preventDefault();
                                    ev.stopPropagation();
                                    try { bridge.openClientSettings(); } catch (e) {}
                                });
                                anchorAfterModels.insertAdjacentElement('afterend', clientRow);
                            }
                            return;
                        }
                    } catch (e) {}
                }

                try {
                    if (typeof MutationObserver !== 'undefined' && document.documentElement) {
                        var mobileSheetInjectTimer = null;
                        new MutationObserver(function() {
                            if (psModeActive || mobileSheetInjectTimer !== null) return;
                            mobileSheetInjectTimer = setTimeout(function() {
                                mobileSheetInjectTimer = null;
                                injectProjectsRowIntoMobileSettings();
                            }, 100);
                        }).observe(document.documentElement, {
                            childList: true,
                            subtree: true
                        });
                    }
                } catch (e) {}

                try {
                    window.addEventListener('resize', function() {
                        if (psModeActive) {
                            updateZoomMetrics();
                            scheduleAdapt();
                        }
                    });
                } catch (e) {}

                try {
                    document.addEventListener('pointerdown', function(ev) {
                        rememberTouchedProject(ev.target);
                    }, true);
                    document.addEventListener('touchstart', function(ev) {
                        rememberTouchedProject(ev.target);
                    }, true);
                    document.addEventListener('pointerup', function(ev) {
                        if (isProjectSettingsMenuItem(ev.target)) {
                            triggerProjectSettingsEnter();
                        }
                    }, true);
                } catch (e) {}

                try {
                    document.addEventListener('click', function(ev) {
                        var target = ev.target;
                        // 1. Intercept click on Close (×) button inside Project Settings to raise exit curtain at t=0ms
                        if (psModeActive && target && target.closest) {
                            var closeEl = target.closest('[data-ag-ps-close="1"]');
                            if (closeEl) {
                                prepareExitProjectSettings();
                                return;
                            }
                        }

                        // 2. Intercept click on "Project Settings" menu row (text, icon, or full row)
                        if (isProjectSettingsMenuItem(target)) {
                            triggerProjectSettingsEnter();
                            return;
                        }

                        if (psModeActive) {
                            setTimeout(adaptOpenDialogs, 60);
                            setTimeout(adaptOpenDialogs, 200);
                        } else {
                            setTimeout(injectProjectsRowIntoMobileSettings, 120);
                        }
                    }, true);
                } catch (e) {}

                try {
                    window.addEventListener('popstate', function() {
                        if (psModeActive) {
                            setTimeout(function() {
                                if (getVisibleDialogs().length === 0) exitProjectSettingsMode();
                            }, 120);
                        }
                    });
                } catch (e) {}
            })();

            // 9. Balanced Mobile Touch Comfort Engine (v2):
            //    - Strictly excludes avatar/profile buttons so avatar rings are never distorted
            //    - Strips sr-only & icon-font ligature names before checking icon-only buttons
            //      so +, permission shield, and feedback icons are accurately matched
            //    - Unifies composer +, shield, and send buttons to balanced 40x40 circles with 10px gap
            //    - Enlarges header, approval, conversation/sidebar, and menu controls with safe hit-slop
            (function initMobileTouchComfort() {
                var touchEnabled = true;
                try {
                    if (bridge && typeof bridge.isTouchComfortEnabled === 'function') {
                        touchEnabled = Boolean(bridge.isTouchComfortEnabled());
                    }
                } catch (e) {}

                var touchScanTimer = null;
                var touchRaf = null;

                function ensureTouchComfortStyle() {
                    if (document.getElementById('ag-touch-comfort-style')) return;
                    var style = document.createElement('style');
                    style.id = 'ag-touch-comfort-style';
                    style.textContent =
                        'html[data-ag-touch-enabled="1"] * {' +
                        '  -webkit-tap-highlight-color: transparent;' +
                        '}' +
                        'html[data-ag-touch-enabled="1"] button,' +
                        'html[data-ag-touch-enabled="1"] a,' +
                        'html[data-ag-touch-enabled="1"] [role="button"],' +
                        'html[data-ag-touch-enabled="1"] [role="menuitem"],' +
                        'html[data-ag-touch-enabled="1"] [role="option"],' +
                        'html[data-ag-touch-enabled="1"] [role="tab"] {' +
                        '  touch-action: manipulation;' +
                        '}' +
                        'html[data-ag-touch-enabled="1"] [data-ag-touch-rel="1"] {' +
                        '  position: relative !important;' +
                        '}' +
                        'html[data-ag-touch-enabled="1"] [data-ag-touch] {' +
                        '  box-sizing: border-box !important;' +
                        '  transition: transform 90ms ease, opacity 90ms ease;' +
                        '}' +
                        'html[data-ag-touch-enabled="1"] [data-ag-touch]:active {' +
                        '  transform: scale(0.95);' +
                        '  opacity: 0.84;' +
                        '}' +
                        'html[data-ag-touch-enabled="1"] [data-ag-touch="header-icon"],' +
                        'html[data-ag-touch-enabled="1"] [data-ag-touch="composer-send"],' +
                        'html[data-ag-touch-enabled="1"] [data-ag-touch="composer-icon"],' +
                        'html[data-ag-touch-enabled="1"] [data-ag-touch="queued-icon"],' +
                        'html[data-ag-touch-enabled="1"] [data-ag-touch="approval-chevron"],' +
                        'html[data-ag-touch-enabled="1"] [data-ag-touch="sidebar-icon"],' +
                        'html[data-ag-touch-enabled="1"] [data-ag-touch="dialog-close"] {' +
                        '  align-items: center !important;' +
                        '  justify-content: center !important;' +
                        '  vertical-align: middle !important;' +
                        '  line-height: 1 !important;' +
                        '}' +
                        'html[data-ag-touch-enabled="1"] [data-ag-touch-flex="1"] {' +
                        '  display: inline-flex !important;' +
                        '}' +
                        'html[data-ag-touch-enabled="1"] [data-ag-touch-wrap="1"] {' +
                        '  width: auto !important;' +
                        '  height: auto !important;' +
                        '  min-width: 38px !important;' +
                        '  min-height: 38px !important;' +
                        '  display: inline-flex !important;' +
                        '  align-items: center !important;' +
                        '  justify-content: center !important;' +
                        '  vertical-align: middle !important;' +
                        '  flex-shrink: 0 !important;' +
                        '}' +
                        /* Reset child margins only — NEVER force display on children so hidden desktop labels stay hidden */
                        'html[data-ag-touch-enabled="1"] [data-ag-touch="header-icon"] > svg,' +
                        'html[data-ag-touch-enabled="1"] [data-ag-touch="composer-icon"] > svg,' +
                        'html[data-ag-touch-enabled="1"] [data-ag-touch="composer-send"] > svg,' +
                        'html[data-ag-touch-enabled="1"] [data-ag-touch="queued-icon"] > svg,' +
                        'html[data-ag-touch-enabled="1"] [data-ag-touch="dialog-close"] > svg {' +
                        '  margin: 0 !important;' +
                        '}' +
                        /* Top Header Bar (never touches Avatar) */
                        'html[data-ag-touch-enabled="1"] [data-ag-touch="header-icon"] {' +
                        '  width: auto !important;' +
                        '  height: auto !important;' +
                        '  min-width: 38px !important;' +
                        '  min-height: 38px !important;' +
                        '  padding: 6px !important;' +
                        '  border-radius: 10px !important;' +
                        '  flex-shrink: 0 !important;' +
                        '}' +
                        'html[data-ag-touch-enabled="1"] [data-ag-touch="header-icon"] svg {' +
                        '  width: 22px !important;' +
                        '  height: 22px !important;' +
                        '  min-width: 22px !important;' +
                        '  min-height: 22px !important;' +
                        '  flex-shrink: 0 !important;' +
                        '}' +
                        'html[data-ag-touch-enabled="1"] [data-ag-touch="header-icon"] mat-icon,' +
                        'html[data-ag-touch-enabled="1"] [data-ag-touch="header-icon"] .material-icons,' +
                        'html[data-ag-touch-enabled="1"] [data-ag-touch="header-icon"] [class*="material-symbols"],' +
                        'html[data-ag-touch-enabled="1"] [data-ag-touch="header-icon"] [class*="google-symbols"] {' +
                        '  font-size: 22px !important;' +
                        '  width: 22px !important;' +
                        '  height: 22px !important;' +
                        '  line-height: 22px !important;' +
                        '}' +
                        'html[data-ag-touch-enabled="1"] [data-ag-touch="header-icon"][data-ag-touch-slop="1"]::after,' +
                        'html[data-ag-touch-enabled="1"] [data-ag-touch="header-slop-only"][data-ag-touch-slop="1"]::after {' +
                        '  content: "" !important;' +
                        '  position: absolute !important;' +
                        '  inset: -6px !important;' +
                        '  background: transparent !important;' +
                        '  border: none !important;' +
                        '  pointer-events: auto !important;' +
                        '}' +
                        'html[data-ag-touch-enabled="1"] [data-ag-touch="header-pill"] {' +
                        '  min-height: 40px !important;' +
                        '  padding-top: 6px !important;' +
                        '  padding-bottom: 6px !important;' +
                        '}' +
                        'html[data-ag-touch-enabled="1"] [data-ag-touch="header-pill"][data-ag-touch-slop="1"]::after {' +
                        '  content: "" !important;' +
                        '  position: absolute !important;' +
                        '  inset: -4px -2px !important;' +
                        '  background: transparent !important;' +
                        '  border: none !important;' +
                        '  pointer-events: auto !important;' +
                        '}' +
                        'html[data-ag-touch-enabled="1"] [data-ag-touch-row="header"] {' +
                        '  gap: 6px !important;' +
                        '  align-items: center !important;' +
                        '}' +
                        /* Composer Attach (+), Permission Shield, Mic, Send/Stop & Chips */
                        'html[data-ag-touch-enabled="1"] [data-ag-touch="composer-send"] {' +
                        '  width: 40px !important;' +
                        '  height: 40px !important;' +
                        '  min-width: 40px !important;' +
                        '  min-height: 40px !important;' +
                        '  padding: 0 !important;' +
                        '  border-radius: 9999px !important;' +
                        '  flex-shrink: 0 !important;' +
                        '}' +
                        'html[data-ag-touch-enabled="1"] [data-ag-touch="composer-send"] svg {' +
                        '  width: 22px !important;' +
                        '  height: 22px !important;' +
                        '  min-width: 22px !important;' +
                        '  min-height: 22px !important;' +
                        '  flex-shrink: 0 !important;' +
                        '}' +
                        'html[data-ag-touch-enabled="1"] [data-ag-touch="composer-send"] [data-ag-stop-dot="1"] {' +
                        '  width: 12px !important;' +
                        '  height: 12px !important;' +
                        '  min-width: 12px !important;' +
                        '  min-height: 12px !important;' +
                        '  border-radius: 2.5px !important;' +
                        '  flex-shrink: 0 !important;' +
                        '  margin: 0 !important;' +
                        '}' +
                        'html[data-ag-touch-enabled="1"] [data-ag-touch="composer-send"] mat-icon,' +
                        'html[data-ag-touch-enabled="1"] [data-ag-touch="composer-send"] .material-icons,' +
                        'html[data-ag-touch-enabled="1"] [data-ag-touch="composer-send"] [class*="material-symbols"],' +
                        'html[data-ag-touch-enabled="1"] [data-ag-touch="composer-send"] [class*="google-symbols"] {' +
                        '  font-size: 22px !important;' +
                        '  width: 22px !important;' +
                        '  height: 22px !important;' +
                        '  line-height: 22px !important;' +
                        '}' +
                        'html[data-ag-touch-enabled="1"] [data-ag-touch="composer-send"][data-ag-touch-slop="1"]::after {' +
                        '  content: "" !important;' +
                        '  position: absolute !important;' +
                        '  inset: -5px !important;' +
                        '  background: transparent !important;' +
                        '  border: none !important;' +
                        '  pointer-events: auto !important;' +
                        '}' +
                        'html[data-ag-touch-enabled="1"] [data-ag-touch="composer-icon"] {' +
                        '  width: auto !important;' +
                        '  height: auto !important;' +
                        '  min-width: 40px !important;' +
                        '  min-height: 40px !important;' +
                        '  padding: 0 8px !important;' +
                        '  gap: 4px !important;' +
                        '  border-radius: 9999px !important;' +
                        '  background-color: rgba(128, 128, 128, 0.14) !important;' +
                        '  flex-shrink: 0 !important;' +
                        '}' +
                        'html[data-ag-touch-enabled="1"] [data-ag-touch="composer-icon"] svg:first-of-type {' +
                        '  width: 22px !important;' +
                        '  height: 22px !important;' +
                        '  min-width: 22px !important;' +
                        '  min-height: 22px !important;' +
                        '  flex-shrink: 0 !important;' +
                        '}' +
                        'html[data-ag-touch-enabled="1"] [data-ag-touch="composer-icon"] mat-icon,' +
                        'html[data-ag-touch-enabled="1"] [data-ag-touch="composer-icon"] .material-icons,' +
                        'html[data-ag-touch-enabled="1"] [data-ag-touch="composer-icon"] [class*="material-symbols"],' +
                        'html[data-ag-touch-enabled="1"] [data-ag-touch="composer-icon"] [class*="google-symbols"] {' +
                        '  font-size: 22px !important;' +
                        '  width: 22px !important;' +
                        '  height: 22px !important;' +
                        '  line-height: 22px !important;' +
                        '}' +
                        'html[data-ag-touch-enabled="1"] [data-ag-touch="composer-icon"][data-ag-touch-slop="1"]::after {' +
                        '  content: "" !important;' +
                        '  position: absolute !important;' +
                        '  inset: -5px !important;' +
                        '  background: transparent !important;' +
                        '  border: none !important;' +
                        '  pointer-events: auto !important;' +
                        '}' +
                        'html[data-ag-touch-enabled="1"] [data-ag-touch="composer-chip"] {' +
                        '  min-height: 38px !important;' +
                        '  padding-top: 6px !important;' +
                        '  padding-bottom: 6px !important;' +
                        '  padding-left: 10px !important;' +
                        '  padding-right: 10px !important;' +
                        '  border-radius: 10px !important;' +
                        '  font-size: 14px !important;' +
                        '}' +
                        'html[data-ag-touch-enabled="1"] [data-ag-touch="composer-chip"] svg {' +
                        '  width: 18px !important;' +
                        '  height: 18px !important;' +
                        '  flex-shrink: 0 !important;' +
                        '}' +
                        'html[data-ag-touch-enabled="1"] [data-ag-touch="composer-chip"][data-ag-touch-slop="1"]::after {' +
                        '  content: "" !important;' +
                        '  position: absolute !important;' +
                        '  inset: -5px -2px !important;' +
                        '  background: transparent !important;' +
                        '  border: none !important;' +
                        '  pointer-events: auto !important;' +
                        '}' +
                        'html[data-ag-touch-enabled="1"] [data-ag-touch-row="composer"] {' +
                        '  gap: 10px !important;' +
                        '  align-items: center !important;' +
                        '}' +
                        'html[data-ag-touch-enabled="1"] [data-ag-touch-row="composer-bar"] {' +
                        '  gap: 10px !important;' +
                        '  align-items: center !important;' +
                        '  padding-top: 4px !important;' +
                        '  padding-bottom: 4px !important;' +
                        '}' +
                        /* Permission & Approval Actions */
                        'html[data-ag-touch-enabled="1"] [data-ag-touch="approval-btn"] {' +
                        '  min-height: 42px !important;' +
                        '  min-width: 68px !important;' +
                        '  padding: 8px 16px !important;' +
                        '  font-size: 14px !important;' +
                        '  line-height: 1.25 !important;' +
                        '  border-radius: 10px !important;' +
                        '}' +
                        'html[data-ag-touch-enabled="1"] [data-ag-touch="approval-btn"][data-ag-touch-slop="1"]::after {' +
                        '  content: "" !important;' +
                        '  position: absolute !important;' +
                        '  inset: -5px -2px !important;' +
                        '  background: transparent !important;' +
                        '  border: none !important;' +
                        '  pointer-events: auto !important;' +
                        '}' +
                        'html[data-ag-touch-enabled="1"] [data-ag-touch="approval-chevron"] {' +
                        '  min-width: 40px !important;' +
                        '  min-height: 42px !important;' +
                        '  padding: 8px !important;' +
                        '  flex-shrink: 0 !important;' +
                        '}' +
                        'html[data-ag-touch-enabled="1"] [data-ag-touch="approval-chevron"] svg {' +
                        '  width: 19px !important;' +
                        '  height: 19px !important;' +
                        '}' +
                        'html[data-ag-touch-enabled="1"] [data-ag-touch-row="approval"] {' +
                        '  gap: 10px !important;' +
                        '  row-gap: 8px !important;' +
                        '  flex-wrap: wrap !important;' +
                        '  align-items: center !important;' +
                        '}' +
                        /* Conversations & Sidebar */
                        'html[data-ag-touch-enabled="1"] [data-ag-touch="sidebar-icon"] {' +
                        '  width: 38px !important;' +
                        '  height: 38px !important;' +
                        '  min-width: 38px !important;' +
                        '  min-height: 38px !important;' +
                        '  padding: 0 !important;' +
                        '  border-radius: 8px !important;' +
                        '  flex-shrink: 0 !important;' +
                        '}' +
                        'html[data-ag-touch-enabled="1"] [data-ag-touch="sidebar-icon"] svg {' +
                        '  width: 20px !important;' +
                        '  height: 20px !important;' +
                        '  min-width: 20px !important;' +
                        '  min-height: 20px !important;' +
                        '  flex-shrink: 0 !important;' +
                        '}' +
                        'html[data-ag-touch-enabled="1"] [data-ag-touch="sidebar-icon"] mat-icon,' +
                        'html[data-ag-touch-enabled="1"] [data-ag-touch="sidebar-icon"] .material-icons,' +
                        'html[data-ag-touch-enabled="1"] [data-ag-touch="sidebar-icon"] [class*="material-symbols"],' +
                        'html[data-ag-touch-enabled="1"] [data-ag-touch="sidebar-icon"] [class*="google-symbols"] {' +
                        '  font-size: 20px !important;' +
                        '  width: 20px !important;' +
                        '  height: 20px !important;' +
                        '  line-height: 20px !important;' +
                        '}' +
                        'html[data-ag-touch-enabled="1"] [data-ag-touch="sidebar-icon"][data-ag-touch-slop="1"]::after {' +
                        '  content: "" !important;' +
                        '  position: absolute !important;' +
                        '  inset: -5px !important;' +
                        '  background: transparent !important;' +
                        '  border: none !important;' +
                        '  pointer-events: auto !important;' +
                        '}' +
                        'html[data-ag-touch-enabled="1"] [data-ag-touch="sidebar-row"] {' +
                        '  min-height: 44px !important;' +
                        '}' +
                        'html[data-ag-touch-enabled="1"] [data-ag-touch="sidebar-row"]:active {' +
                        '  transform: none;' +
                        '}' +
                        /* Menus, Add Context & Dialog Close */
                        'html[data-ag-touch-enabled="1"] [role="menu"] [role="menuitem"]:not([data-ag-ctx-card="1"]),' +
                        'html[data-ag-touch-enabled="1"] [role="listbox"] [role="option"]:not([data-ag-ctx-card="1"]),' +
                        'html[data-ag-touch-enabled="1"] [data-ag-injected="photos"]:not([data-ag-ctx-card="1"]),' +
                        'html[data-ag-touch-enabled="1"] [data-ag-injected="camera"]:not([data-ag-ctx-card="1"]),' +
                        'html[data-ag-touch-enabled="1"] [data-ag-files-hooked="1"]:not([data-ag-ctx-card="1"]),' +
                        'html[data-ag-touch-enabled="1"] [data-ag-ps-mobile-entry="1"],' +
                        'html[data-ag-touch-enabled="1"] [data-ag-client-settings-entry="1"],' +
                        'html[data-ag-touch-enabled="1"] [data-ag-touch="menu-item"] {' +
                        '  min-height: 46px !important;' +
                        '  padding-top: 10px !important;' +
                        '  padding-bottom: 10px !important;' +
                        '}' +
                        'html[data-ag-touch-enabled="1"] [role="menu"] [role="menuitem"]:not([data-ag-ctx-card="1"]) svg,' +
                        'html[data-ag-touch-enabled="1"] [data-ag-injected="photos"]:not([data-ag-ctx-card="1"]) svg,' +
                        'html[data-ag-touch-enabled="1"] [data-ag-injected="camera"]:not([data-ag-ctx-card="1"]) svg,' +
                        'html[data-ag-touch-enabled="1"] [data-ag-files-hooked="1"]:not([data-ag-ctx-card="1"]) svg,' +
                        'html[data-ag-touch-enabled="1"] [data-ag-touch="menu-item"] svg {' +
                        '  width: 21px !important;' +
                        '  height: 21px !important;' +
                        '  flex-shrink: 0 !important;' +
                        '}' +
                        'html[data-ag-touch-enabled="1"] [data-ag-touch="menu-item"]:active {' +
                        '  transform: none;' +
                        '}' +
                        'html[data-ag-touch-enabled="1"] [data-ag-touch="dialog-close"] {' +
                        '  width: 40px !important;' +
                        '  height: 40px !important;' +
                        '  min-width: 40px !important;' +
                        '  min-height: 40px !important;' +
                        '  padding: 0 !important;' +
                        '  border-radius: 10px !important;' +
                        '  flex-shrink: 0 !important;' +
                        '}' +
                        'html[data-ag-touch-enabled="1"] [data-ag-touch="dialog-close"] svg {' +
                        '  width: 21px !important;' +
                        '  height: 21px !important;' +
                        '}' +
                        'html[data-ag-touch-enabled="1"] [data-ag-touch="dialog-close"][data-ag-touch-slop="1"]::after {' +
                        '  content: "" !important;' +
                        '  position: absolute !important;' +
                        '  inset: -6px !important;' +
                        '  background: transparent !important;' +
                        '  border: none !important;' +
                        '  pointer-events: auto !important;' +
                        '}' +
                        /* Queued Messages Card Action Icons (Send Now / Edit / Delete / Collapse) */
                        'html[data-ag-touch-enabled="1"] [data-ag-touch="queued-icon"] {' +
                        '  width: 34px !important;' +
                        '  height: 34px !important;' +
                        '  min-width: 34px !important;' +
                        '  min-height: 34px !important;' +
                        '  padding: 0 !important;' +
                        '  border-radius: 9px !important;' +
                        '  flex-shrink: 0 !important;' +
                        '}' +
                        'html[data-ag-touch-enabled="1"] [data-ag-touch="queued-icon"] svg {' +
                        '  width: 19px !important;' +
                        '  height: 19px !important;' +
                        '  min-width: 19px !important;' +
                        '  min-height: 19px !important;' +
                        '  flex-shrink: 0 !important;' +
                        '}' +
                        'html[data-ag-touch-enabled="1"] [data-ag-touch="queued-icon"] mat-icon,' +
                        'html[data-ag-touch-enabled="1"] [data-ag-touch="queued-icon"] .material-icons,' +
                        'html[data-ag-touch-enabled="1"] [data-ag-touch="queued-icon"] [class*="material-symbols"],' +
                        'html[data-ag-touch-enabled="1"] [data-ag-touch="queued-icon"] [class*="google-symbols"] {' +
                        '  font-size: 19px !important;' +
                        '  width: 19px !important;' +
                        '  height: 19px !important;' +
                        '  line-height: 19px !important;' +
                        '}' +
                        'html[data-ag-touch-enabled="1"] [data-ag-touch="queued-icon"][data-ag-touch-slop="1"]::after {' +
                        '  content: "" !important;' +
                        '  position: absolute !important;' +
                        '  inset: -4px !important;' +
                        '  background: transparent !important;' +
                        '  border: none !important;' +
                        '  pointer-events: auto !important;' +
                        '}' +
                        'html[data-ag-touch-enabled="1"] [data-ag-touch-row="queued-actions"] {' +
                        '  gap: 6px !important;' +
                        '  align-items: center !important;' +
                        '  flex-shrink: 0 !important;' +
                        '}' +
                        /* Ask-Question Floating Prompt Card (Header controls separation + 2-row Footer + crisp Skip/Submit) */
                        'html[data-ag-touch-enabled="1"] [data-ag-touch="aq-nav"],' +
                        'html[data-ag-touch-enabled="1"] [data-ag-touch="aq-toggle"],' +
                        'html[data-ag-touch-enabled="1"] [data-ag-touch="aq-close"],' +
                        'html[data-ag-touch-enabled="1"] [data-ag-touch="aq-mic"] {' +
                        '  display: inline-flex !important;' +
                        '  align-items: center !important;' +
                        '  justify-content: center !important;' +
                        '  padding: 0 !important;' +
                        '  flex-shrink: 0 !important;' +
                        '  line-height: 1 !important;' +
                        '}' +
                        'html[data-ag-touch-enabled="1"] [data-ag-aq-state="collapsed"] [data-ag-aq-header="1"] {' +
                        '  flex-wrap: nowrap !important;' +
                        '  align-items: center !important;' +
                        '  gap: 6px !important;' +
                        '}' +
                        'html[data-ag-touch-enabled="1"] [data-ag-aq-state="collapsed"] [data-ag-aq-controls="1"] {' +
                        '  display: inline-flex !important;' +
                        '  align-items: center !important;' +
                        '  flex-shrink: 0 !important;' +
                        '  gap: 2px !important;' +
                        '}' +
                        'html[data-ag-touch-enabled="1"] [data-ag-aq-state="collapsed"] [data-ag-aq-title="1"] {' +
                        '  min-width: 0 !important;' +
                        '  flex: 1 1 auto !important;' +
                        '}' +
                        'html[data-ag-touch-enabled="1"] [data-ag-aq-state="collapsed"] [data-ag-touch="aq-nav"] {' +
                        '  width: 28px !important;' +
                        '  height: 28px !important;' +
                        '  min-width: 28px !important;' +
                        '  min-height: 28px !important;' +
                        '  border-radius: 7px !important;' +
                        '}' +
                        'html[data-ag-touch-enabled="1"] [data-ag-aq-state="collapsed"] [data-ag-touch="aq-nav"] svg {' +
                        '  width: 15px !important;' +
                        '  height: 15px !important;' +
                        '  flex-shrink: 0 !important;' +
                        '}' +
                        'html[data-ag-touch-enabled="1"] [data-ag-aq-state="collapsed"] [data-ag-touch="aq-toggle"] {' +
                        '  width: 30px !important;' +
                        '  height: 30px !important;' +
                        '  min-width: 30px !important;' +
                        '  min-height: 30px !important;' +
                        '  border-radius: 8px !important;' +
                        '  background-color: rgba(128, 128, 128, 0.14) !important;' +
                        '}' +
                        'html[data-ag-touch-enabled="1"] [data-ag-aq-state="collapsed"] [data-ag-touch="aq-toggle"] svg {' +
                        '  width: 16px !important;' +
                        '  height: 16px !important;' +
                        '  flex-shrink: 0 !important;' +
                        '}' +
                        'html[data-ag-touch-enabled="1"] [data-ag-aq-state="collapsed"] [data-ag-touch="aq-toggle"][data-ag-aq-after-nav="1"] {' +
                        '  margin-left: 6px !important;' +
                        '}' +
                        'html[data-ag-touch-enabled="1"] [data-ag-aq-state="collapsed"] [data-ag-touch="aq-close"] {' +
                        '  width: 30px !important;' +
                        '  height: 30px !important;' +
                        '  min-width: 30px !important;' +
                        '  min-height: 30px !important;' +
                        '  border-radius: 8px !important;' +
                        '  background-color: rgba(128, 128, 128, 0.14) !important;' +
                        '  margin-left: 8px !important;' +
                        '}' +
                        'html[data-ag-touch-enabled="1"] [data-ag-aq-state="collapsed"] [data-ag-touch="aq-close"] svg {' +
                        '  width: 16px !important;' +
                        '  height: 16px !important;' +
                        '  flex-shrink: 0 !important;' +
                        '}' +
                        'html[data-ag-touch-enabled="1"] [data-ag-aq-state="expanded"] [data-ag-aq-header="1"] {' +
                        '  display: flex !important;' +
                        '  flex-wrap: wrap !important;' +
                        '  align-items: center !important;' +
                        '  row-gap: 6px !important;' +
                        '  height: auto !important;' +
                        '}' +
                        'html[data-ag-touch-enabled="1"] [data-ag-aq-state="expanded"] [data-ag-aq-controls="1"] {' +
                        '  order: -1 !important;' +
                        '  flex: 1 0 100% !important;' +
                        '  width: 100% !important;' +
                        '  display: flex !important;' +
                        '  align-items: center !important;' +
                        '  justify-content: flex-end !important;' +
                        '  gap: 4px !important;' +
                        '  margin-left: 0 !important;' +
                        '}' +
                        'html[data-ag-touch-enabled="1"] [data-ag-aq-state="expanded"] [data-ag-aq-title="1"] {' +
                        '  order: 2 !important;' +
                        '  flex: 1 0 100% !important;' +
                        '  width: 100% !important;' +
                        '  min-width: 0 !important;' +
                        '}' +
                        'html[data-ag-touch-enabled="1"] [data-ag-aq-state="expanded"] [data-ag-aq-header="1"] > :not([data-ag-aq-controls="1"]) {' +
                        '  min-width: 0 !important;' +
                        '}' +
                        'html[data-ag-touch-enabled="1"] [data-ag-aq-state="expanded"] [data-ag-touch="aq-nav"] {' +
                        '  width: 30px !important;' +
                        '  height: 30px !important;' +
                        '  min-width: 30px !important;' +
                        '  min-height: 30px !important;' +
                        '  border-radius: 8px !important;' +
                        '}' +
                        'html[data-ag-touch-enabled="1"] [data-ag-aq-state="expanded"] [data-ag-touch="aq-nav"] svg {' +
                        '  width: 16px !important;' +
                        '  height: 16px !important;' +
                        '  flex-shrink: 0 !important;' +
                        '}' +
                        'html[data-ag-touch-enabled="1"] [data-ag-aq-state="expanded"] [data-ag-touch="aq-toggle"] {' +
                        '  width: 32px !important;' +
                        '  height: 32px !important;' +
                        '  min-width: 32px !important;' +
                        '  min-height: 32px !important;' +
                        '  border-radius: 8px !important;' +
                        '  background-color: rgba(128, 128, 128, 0.14) !important;' +
                        '}' +
                        'html[data-ag-touch-enabled="1"] [data-ag-aq-state="expanded"] [data-ag-touch="aq-toggle"] svg {' +
                        '  width: 17px !important;' +
                        '  height: 17px !important;' +
                        '  flex-shrink: 0 !important;' +
                        '}' +
                        'html[data-ag-touch-enabled="1"] [data-ag-aq-state="expanded"] [data-ag-touch="aq-toggle"][data-ag-aq-after-nav="1"] {' +
                        '  margin-left: 6px !important;' +
                        '}' +
                        'html[data-ag-touch-enabled="1"] [data-ag-aq-state="expanded"] [data-ag-touch="aq-close"] {' +
                        '  width: 32px !important;' +
                        '  height: 32px !important;' +
                        '  min-width: 32px !important;' +
                        '  min-height: 32px !important;' +
                        '  border-radius: 8px !important;' +
                        '  background-color: rgba(128, 128, 128, 0.14) !important;' +
                        '  margin-left: 8px !important;' +
                        '}' +
                        'html[data-ag-touch-enabled="1"] [data-ag-aq-state="expanded"] [data-ag-touch="aq-close"] svg {' +
                        '  width: 17px !important;' +
                        '  height: 17px !important;' +
                        '  flex-shrink: 0 !important;' +
                        '}' +
                        'html[data-ag-touch-enabled="1"] [data-ag-aq-card="1"] [data-ag-aq-footer="1"] {' +
                        '  display: flex !important;' +
                        '  flex-wrap: wrap !important;' +
                        '  align-items: center !important;' +
                        '  row-gap: 10px !important;' +
                        '  column-gap: 8px !important;' +
                        '  height: auto !important;' +
                        '}' +
                        'html[data-ag-touch-enabled="1"] [data-ag-aq-card="1"] [data-ag-aq-other="1"] {' +
                        '  flex: 1 0 100% !important;' +
                        '  width: 100% !important;' +
                        '  min-width: 0 !important;' +
                        '  display: flex !important;' +
                        '  align-items: center !important;' +
                        '  gap: 8px !important;' +
                        '}' +
                        'html[data-ag-touch-enabled="1"] [data-ag-aq-card="1"] [data-ag-aq-other-input="1"] {' +
                        '  flex: 1 1 calc(100% - 96px) !important;' +
                        '  min-width: 140px !important;' +
                        '  max-width: 100% !important;' +
                        '}' +
                        'html[data-ag-touch-enabled="1"] [data-ag-aq-card="1"] [data-ag-aq-actions="1"] {' +
                        '  flex: 1 0 100% !important;' +
                        '  width: 100% !important;' +
                        '  display: flex !important;' +
                        '  align-items: center !important;' +
                        '  justify-content: flex-end !important;' +
                        '  gap: 10px !important;' +
                        '  margin-left: 0 !important;' +
                        '}' +
                        'html[data-ag-touch-enabled="1"] [data-ag-aq-card="1"] [data-ag-aq-push-right="1"] {' +
                        '  margin-left: auto !important;' +
                        '}' +
                        'html[data-ag-touch-enabled="1"] [data-ag-aq-card="1"] [data-ag-aq-actions="1"] [data-ag-touch="aq-mic"] {' +
                        '  margin-right: auto !important;' +
                        '}' +
                        'html[data-ag-touch-enabled="1"] [data-ag-aq-card="1"] [data-ag-touch="aq-mic"] {' +
                        '  width: 32px !important;' +
                        '  height: 32px !important;' +
                        '  min-width: 32px !important;' +
                        '  min-height: 32px !important;' +
                        '  border-radius: 9999px !important;' +
                        '  background-color: rgba(128, 128, 128, 0.14) !important;' +
                        '}' +
                        'html[data-ag-touch-enabled="1"] [data-ag-aq-card="1"] [data-ag-touch="aq-mic"] svg {' +
                        '  width: 17px !important;' +
                        '  height: 17px !important;' +
                        '  flex-shrink: 0 !important;' +
                        '}' +
                        'html[data-ag-touch-enabled="1"] [data-ag-aq-card="1"] [data-ag-touch="aq-skip"] {' +
                        '  width: auto !important;' +
                        '  min-width: 60px !important;' +
                        '  height: 34px !important;' +
                        '  min-height: 34px !important;' +
                        '  padding: 0 14px !important;' +
                        '  border-radius: 9999px !important;' +
                        '  display: inline-flex !important;' +
                        '  align-items: center !important;' +
                        '  justify-content: center !important;' +
                        '  white-space: nowrap !important;' +
                        '  flex-shrink: 0 !important;' +
                        '  font-size: 13.5px !important;' +
                        '  line-height: 1 !important;' +
                        '}' +
                        'html[data-ag-touch-enabled="1"] [data-ag-aq-card="1"] [data-ag-touch="aq-submit"] {' +
                        '  width: auto !important;' +
                        '  min-width: 76px !important;' +
                        '  height: 34px !important;' +
                        '  min-height: 34px !important;' +
                        '  padding: 0 16px !important;' +
                        '  border-radius: 9999px !important;' +
                        '  display: inline-flex !important;' +
                        '  align-items: center !important;' +
                        '  justify-content: center !important;' +
                        '  gap: 5px !important;' +
                        '  white-space: nowrap !important;' +
                        '  flex-shrink: 0 !important;' +
                        '  font-size: 13.5px !important;' +
                        '  font-weight: 500 !important;' +
                        '  line-height: 1 !important;' +
                        '}' +
                        'html[data-ag-touch-enabled="1"] [data-ag-aq-card="1"] [data-ag-touch="aq-submit"] svg {' +
                        '  width: 15px !important;' +
                        '  height: 15px !important;' +
                        '  flex-shrink: 0 !important;' +
                        '}';
                    (document.head || document.documentElement).appendChild(style);
                }

                function clearTouchTags() {
                    var attrs = [
                        'data-ag-touch', 'data-ag-touch-slop', 'data-ag-touch-rel', 'data-ag-touch-flex',
                        'data-ag-touch-wrap', 'data-ag-touch-row', 'data-ag-stop-dot',
                        'data-ag-aq-card', 'data-ag-aq-state', 'data-ag-aq-header', 'data-ag-aq-controls',
                        'data-ag-aq-title', 'data-ag-aq-after-nav', 'data-ag-aq-footer', 'data-ag-aq-other',
                        'data-ag-aq-other-input', 'data-ag-aq-actions', 'data-ag-aq-push-right'
                    ];
                    for (var i = 0; i < attrs.length; i++) {
                        try {
                            var els = document.querySelectorAll('[' + attrs[i] + ']');
                            for (var j = 0; j < els.length; j++) {
                                els[j].removeAttribute(attrs[i]);
                            }
                        } catch (e) {}
                    }
                }

                function setAttrIfDiff(el, name, val) {
                    if (el.getAttribute(name) !== val) {
                        el.setAttribute(name, val);
                    }
                }

                function isInsideProjectSettings(el) {
                    return Boolean(el && el.closest && el.closest('[data-ag-ps-dialog="1"], [data-ag-ps-subdialog="1"], [data-ag-ps-inner-pop="1"]'));
                }

                function isFormToggle(el) {
                    var role = (el.getAttribute && el.getAttribute('role') || '').toLowerCase();
                    var tag = (el.tagName || '').toUpperCase();
                    return tag === 'INPUT' || role === 'switch' || role === 'checkbox' || role === 'radio';
                }

                var avatarMetaRe = /\b(account|profile|avatar|user menu|google account)\b|账号|头像|个人资料/i;

                function isAvatarOrProfileButton(el) {
                    if (!el) return false;
                    try {
                        if (el.querySelector && el.querySelector('img, picture, canvas')) return true;
                        var meta = [
                            el.getAttribute('aria-label') || '',
                            el.getAttribute('title') || '',
                            el.getAttribute('data-testid') || ''
                        ].join(' ');
                        if (avatarMetaRe.test(meta)) return true;
                        var cs = window.getComputedStyle(el);
                        if (cs && cs.backgroundImage && cs.backgroundImage.indexOf('url(') !== -1) return true;
                    } catch (e) {}
                    return false;
                }

                var iconFontClassRe = /(material-icons|material-symbols|google-symbols|mat-icon|lucide|codicon)/i;
                var srHiddenClassRe = /\b(sr-only|visually-hidden|cdk-visually-hidden|screen-reader)\b/i;

                function isIconFontElement(node) {
                    if (!node || node.nodeType !== 1) return false;
                    var tag = (node.tagName || '').toUpperCase();
                    if (tag === 'MAT-ICON' || tag === 'SVG') return true;
                    var cls = typeof node.className === 'string' ? node.className : '';
                    if (iconFontClassRe.test(cls)) return true;
                    try {
                        var cs = window.getComputedStyle(node);
                        if (cs && cs.fontFamily && /(material|symbols|icons)/i.test(cs.fontFamily)) return true;
                    } catch (e) {}
                    return false;
                }

                function isVisuallyHiddenNode(node) {
                    if (!node || node.nodeType !== 1) return false;
                    var cls = typeof node.className === 'string' ? node.className : '';
                    if (srHiddenClassRe.test(cls)) return true;
                    try {
                        var cs = window.getComputedStyle(node);
                        if (!cs || cs.display === 'none' || cs.visibility === 'hidden' || parseFloat(cs.opacity || '1') < 0.05) {
                            return true;
                        }
                        if (cs.clip === 'rect(0px, 0px, 0px, 0px)') return true;
                        var r = node.getBoundingClientRect();
                        if (r.width <= 2 || r.height <= 2) return true;
                    } catch (e) {}
                    return false;
                }

                function getVisibleLabelText(el) {
                    if (!el) return '';
                    var parts = [];
                    try {
                        var walker = document.createTreeWalker(el, NodeFilter.SHOW_TEXT, null);
                        var tn = walker.nextNode();
                        while (tn) {
                            var raw = (tn.nodeValue || '').trim();
                            if (raw) {
                                var p = tn.parentElement;
                                var skip = false;
                                while (p && p !== el) {
                                    if ((p.tagName || '').toUpperCase() === 'SVG' || isIconFontElement(p) || isVisuallyHiddenNode(p)) {
                                        skip = true;
                                        break;
                                    }
                                    p = p.parentElement;
                                }
                                if (!skip && p === el && isIconFontElement(el)) {
                                    skip = true;
                                }
                                if (!skip) parts.push(raw);
                            }
                            tn = walker.nextNode();
                        }
                    } catch (e) {
                        return (el.innerText || '').trim();
                    }
                    return parts.join(' ').replace(/\s+/g, ' ').trim();
                }

                function findPureCssStopDot(el) {
                    if (!el || !el.querySelectorAll) return null;
                    if (getVisibleLabelText(el).length > 0) return null;
                    try {
                        var nodes = el.querySelectorAll('div, span');
                        for (var i = 0; i < nodes.length && i < 4; i++) {
                            var n = nodes[i];
                            if (isVisuallyHiddenNode(n)) continue;
                            var nr = n.getBoundingClientRect();
                            if (nr.width >= 6 && nr.width <= 24 && nr.height >= 6 && nr.height <= 24) {
                                var ncs = window.getComputedStyle(n);
                                var bg = (ncs && ncs.backgroundColor) || '';
                                if (bg && bg !== 'transparent' && bg !== 'rgba(0, 0, 0, 0)') {
                                    return n;
                                }
                            }
                        }
                    } catch (e) {}
                    return null;
                }

                function hasVisualIcon(el) {
                    if (el.querySelector && el.querySelector('svg, mat-icon, .material-icons, [class*="material-symbols"], [class*="google-symbols"], [class*="icon"]')) {
                        return true;
                    }
                    if (isIconFontElement(el)) return true;
                    var t = getVisibleLabelText(el);
                    if (/^[+×✕x←→↑↓⋮⋯▾▸≡⚙]$/i.test(t)) return true;
                    return Boolean(findPureCssStopDot(el));
                }

                function isIconOnlyButton(el, rect) {
                    if (!el || !rect || isFormToggle(el) || isAvatarOrProfileButton(el)) return false;
                    if (rect.width > 58 || rect.height > 58) return false;
                    var visTxt = getVisibleLabelText(el);
                    if (visTxt.length > 2) return false;
                    return hasVisualIcon(el);
                }

                var iconTouchKinds = {
                    'header-icon': 1,
                    'composer-icon': 1,
                    'composer-send': 1,
                    'queued-icon': 1,
                    'approval-chevron': 1,
                    'sidebar-icon': 1,
                    'dialog-close': 1,
                    'aq-nav': 1,
                    'aq-toggle': 1,
                    'aq-close': 1,
                    'aq-mic': 1
                };

                var scanGen = 0;

                function markTouch(el, kind, allowSlop) {
                    if (!el || isFormToggle(el) || isInsideProjectSettings(el) || isAvatarOrProfileButton(el)) return;
                    el.__agTouchGen = scanGen;
                    setAttrIfDiff(el, 'data-ag-touch', kind);
                    try {
                        var cs = window.getComputedStyle(el);
                        if (iconTouchKinds[kind] && cs && cs.display !== 'flex' && cs.display !== 'inline-flex' && cs.display !== 'none') {
                            setAttrIfDiff(el, 'data-ag-touch-flex', '1');
                        } else if (!iconTouchKinds[kind] && el.getAttribute('data-ag-touch-flex')) {
                            el.removeAttribute('data-ag-touch-flex');
                        }
                        if (!allowSlop) {
                            if (el.getAttribute('data-ag-touch-slop')) el.removeAttribute('data-ag-touch-slop');
                            if (el.getAttribute('data-ag-touch-rel')) el.removeAttribute('data-ag-touch-rel');
                            return;
                        }
                        if (cs && cs.position === 'static') {
                            setAttrIfDiff(el, 'data-ag-touch-rel', '1');
                        }
                        if (el.getAttribute('data-ag-touch-slop') !== '1') {
                            var afterStyle = window.getComputedStyle(el, '::after');
                            var afterContent = afterStyle ? afterStyle.content : 'none';
                            if (!afterContent || afterContent === 'none' || afterContent === 'normal' || afterContent === '""' || afterContent === "''") {
                                setAttrIfDiff(el, 'data-ag-touch-slop', '1');
                            }
                        }
                    } catch (e) {}
                }

                function markRowSpacing(parent, rowKind, maxHeight) {
                    if (!parent || parent === document.body || isInsideProjectSettings(parent)) return;
                    try {
                        var cs = window.getComputedStyle(parent);
                        if (!cs || (cs.display !== 'flex' && cs.display !== 'inline-flex')) return;
                        var pr = parent.getBoundingClientRect();
                        if (pr.height > maxHeight) return;
                        parent.__agTouchRowGen = scanGen;
                        setAttrIfDiff(parent, 'data-ag-touch-row', rowKind);
                    } catch (e) {}
                }

                var sendBtnRe = /\b(send|submit|stop|cancel generation|abort)\b|发送|提交|停止/i;
                var approvalActionRe = /^(approve|allow|allow once|allow always|always allow|accept|accept all|proceed|continue|run|run command|execute|confirm|reject|deny|decline|cancel|ask every time|never allow|skip|dismiss|review|grant|enable|authorize|批准|允许|本次允许|始终允许|总是允许|同意|接受|继续|继续执行|运行|执行|确认|确认执行|拒绝|取消|授权)$/i;
                var permissionContextRe = /(permission|approve|allow|run command|terminal|authorization|confirm|trust|consent|权限|审批|授权|确认执行|允许运行)/i;
                var closeActionRe = /\b(close|dismiss)\b|关闭/i;

                function scanAskQuestionCards(vw) {
                    try {
                        var vh = (document.documentElement && document.documentElement.clientHeight) || window.innerHeight || 800;

                        function markAqAttr(el, attr, val) {
                            if (!el) return;
                            el.__agAqGen = scanGen;
                            setAttrIfDiff(el, attr, val);
                        }

                        var mainComposerInput = null;
                        var allInputs = document.querySelectorAll('textarea, [contenteditable="true"]');
                        var maxCompBottom = -Infinity;
                        for (var ai = 0; ai < allInputs.length; ai++) {
                            var aInp = allInputs[ai];
                            if (!isElVisible(aInp) || isInsideProjectSettings(aInp)) continue;
                            if (aInp.closest && aInp.closest('[role="dialog"], [role="menu"]')) continue;
                            var aMeta = [
                                aInp.getAttribute('placeholder') || '',
                                aInp.getAttribute('aria-placeholder') || '',
                                aInp.getAttribute('aria-label') || ''
                            ].join(' ');
                            if (/ask anything|@ to mention|\/ for actions/i.test(aMeta)) {
                                mainComposerInput = aInp;
                                break;
                            }
                            var aR = aInp.getBoundingClientRect();
                            if (aR.bottom >= vh - 180 && aR.bottom > maxCompBottom) {
                                maxCompBottom = aR.bottom;
                                mainComposerInput = aInp;
                            }
                        }

                        function containsMainComposer(el) {
                            return Boolean(mainComposerInput && el && el.contains && el.contains(mainComposerInput));
                        }

                        function isStrictSubmitBtnNode(b) {
                            return /^(submit|提交)$/i.test(getVisibleLabelText(b));
                        }

                        function isSubmitBtnNode(b) {
                            var t = getVisibleLabelText(b).replace(/[↵⏎↩\s]+/g, ' ').trim();
                            return /^(submit|continue|next|提交|继续|下一步)$/i.test(t);
                        }

                        function isSkipBtnNode(b) {
                            return /^(skip|跳过)$/i.test(getVisibleLabelText(b));
                        }

                        function isOtherInputNode(inp) {
                            if (!inp || !isElVisible(inp) || inp === mainComposerInput) return false;
                            var meta = [
                                inp.getAttribute('placeholder') || '',
                                inp.getAttribute('aria-placeholder') || '',
                                inp.getAttribute('aria-label') || ''
                            ].join(' ');
                            if (/ask anything|@ to mention|\/ for actions/i.test(meta)) return false;
                            return true;
                        }

                        function hasSubmitOrOtherInside(el) {
                            if (!el || !el.querySelectorAll) return false;
                            var btns = el.querySelectorAll('button, [role="button"]');
                            for (var i = 0; i < btns.length; i++) {
                                if (isElVisible(btns[i]) && (isSubmitBtnNode(btns[i]) || isSkipBtnNode(btns[i]))) return true;
                            }
                            var inps = el.querySelectorAll('input, textarea, [contenteditable="true"]');
                            for (var j = 0; j < inps.length; j++) {
                                if (isOtherInputNode(inps[j])) return true;
                            }
                            return false;
                        }

                        function hasVisibleCardChrome(el) {
                            try {
                                var cs = window.getComputedStyle(el);
                                if (!cs) return false;
                                var br = parseFloat(cs.borderTopLeftRadius || '0') || 0;
                                var bg = cs.backgroundColor || '';
                                var bw = parseFloat(cs.borderTopWidth || '0') || 0;
                                return br >= 8 && ((bg && bg !== 'transparent' && bg !== 'rgba(0, 0, 0, 0)') || bw >= 0.5);
                            } catch (e) {
                                return false;
                            }
                        }

                        function getVisibleKids(el) {
                            var out = [];
                            var kids = (el && el.children) || [];
                            for (var i = 0; i < kids.length; i++) {
                                if (isElVisible(kids[i])) out.push(kids[i]);
                            }
                            return out;
                        }

                        var aqCards = [];
                        var aqHeaders = [];
                        function addAqCard(cardEl, hdrEl) {
                            if (!cardEl || aqCards.indexOf(cardEl) !== -1) return;
                            aqCards.push(cardEl);
                            aqHeaders.push(hdrEl || null);
                        }

                        // Signal 1: Multi-question pager (1/2, 2/2)
                        var pagerRe = /^(\d+)\s*\/\s*(\d+)$/;
                        var pagerEls = document.querySelectorAll('span, div, p');
                        for (var pi = 0; pi < pagerEls.length; pi++) {
                            var pEl = pagerEls[pi];
                            if (pEl.childElementCount > 1 || !isElVisible(pEl) || isInsideProjectSettings(pEl)) continue;
                            if (pEl.closest && pEl.closest('code, pre, article, blockquote, header, nav, [role="menu"], [role="listbox"]')) continue;
                            var pm = (pEl.textContent || '').trim().match(pagerRe);
                            if (!pm) continue;
                            var curNum = parseInt(pm[1], 10);
                            var totNum = parseInt(pm[2], 10);
                            if (curNum < 1 || totNum < 1 || curNum > totNum || totNum > 30) continue;

                            var hdr = null;
                            var curH = pEl.parentElement;
                            for (var hd = 0; hd < 5 && curH && curH !== document.body; hd++) {
                                if (containsMainComposer(curH)) break;
                                var hr = curH.getBoundingClientRect();
                                if (hr.width >= vw * 0.55 && hr.height <= 180) {
                                    var hBtns = curH.querySelectorAll('button, [role="button"]');
                                    var hIconCount = 0;
                                    for (var hb = 0; hb < hBtns.length; hb++) {
                                        var hbr = hBtns[hb].getBoundingClientRect();
                                        if (isElVisible(hBtns[hb]) && isIconOnlyButton(hBtns[hb], hbr)) {
                                            hIconCount++;
                                        }
                                    }
                                    if (hIconCount >= 3) {
                                        hdr = curH;
                                        break;
                                    }
                                }
                                curH = curH.parentElement;
                            }
                            if (!hdr) continue;

                            var chosenCard = hdr;
                            var cand = hdr.parentElement;
                            for (var cd = 0; cd < 5 && cand && cand !== document.body; cd++) {
                                var cTag = (cand.tagName || '').toUpperCase();
                                if (cTag === 'MAIN' || containsMainComposer(cand)) break;
                                if (cand.querySelector && cand.querySelector('article, pre')) break;
                                var cr = cand.getBoundingClientRect();
                                if (cr.width >= vw * 0.65 && cr.height <= vh * 0.88) {
                                    var candHasExp = hasSubmitOrOtherInside(cand);
                                    if (candHasExp) {
                                        chosenCard = cand;
                                        if (hasVisibleCardChrome(cand)) break;
                                    } else if (!hasSubmitOrOtherInside(chosenCard) && cr.height <= 96) {
                                        chosenCard = cand;
                                        if (hasVisibleCardChrome(cand)) break;
                                    }
                                }
                                cand = cand.parentElement;
                            }
                            addAqCard(chosenCard, hdr);
                        }

                        // Signal 2: Expanded card with Submit + (Skip or Other input) — covers single-question cards without 1/2
                        var allPageBtns = document.querySelectorAll('button, [role="button"]');
                        for (var si = 0; si < allPageBtns.length; si++) {
                            var sBtn = allPageBtns[si];
                            if (!isElVisible(sBtn) || isInsideProjectSettings(sBtn)) continue;
                            if (sBtn.closest && sBtn.closest('header, nav, [role="menu"], [role="listbox"]')) continue;
                            if (!isStrictSubmitBtnNode(sBtn)) continue;

                            var sCand = sBtn.parentElement;
                            for (var sd = 0; sd < 6 && sCand && sCand !== document.body; sd++) {
                                var sTag = (sCand.tagName || '').toUpperCase();
                                if (sTag === 'MAIN' || containsMainComposer(sCand)) break;
                                var alreadyMatched = false;
                                for (var ex = 0; ex < aqCards.length; ex++) {
                                    if (aqCards[ex] === sCand || aqCards[ex].contains(sCand) || sCand.contains(aqCards[ex])) {
                                        alreadyMatched = true;
                                        break;
                                    }
                                }
                                if (alreadyMatched) break;

                                var scr = sCand.getBoundingClientRect();
                                if (scr.width >= vw * 0.65 && scr.height >= 90 && scr.height <= vh * 0.88) {
                                    var hasSkipOrOther = false;
                                    var subBtns = sCand.querySelectorAll('button, [role="button"]');
                                    var topIconCount = 0;
                                    for (var sb2 = 0; sb2 < subBtns.length; sb2++) {
                                        var b2 = subBtns[sb2];
                                        if (!isElVisible(b2)) continue;
                                        if (isSkipBtnNode(b2)) hasSkipOrOther = true;
                                        var b2r = b2.getBoundingClientRect();
                                        if (b2r.top <= scr.top + 96 && isIconOnlyButton(b2, b2r)) {
                                            topIconCount++;
                                        }
                                    }
                                    if (!hasSkipOrOther) {
                                        var subInps = sCand.querySelectorAll('input, textarea, [contenteditable="true"]');
                                        for (var si2 = 0; si2 < subInps.length; si2++) {
                                            if (isOtherInputNode(subInps[si2])) {
                                                hasSkipOrOther = true;
                                                break;
                                            }
                                        }
                                    }
                                    if (hasSkipOrOther && topIconCount >= 2) {
                                        addAqCard(sCand, null);
                                        break;
                                    }
                                }
                                sCand = sCand.parentElement;
                            }
                        }

                        // Signal 3: Collapsed single-question card directly above main composer (no 1/2 pager)
                        if (aqCards.length === 0 && mainComposerInput) {
                            var compWalk = mainComposerInput.parentElement;
                            for (var cw = 0; cw < 5 && compWalk && compWalk !== document.body; cw++) {
                                var cwr = compWalk.getBoundingClientRect();
                                if (cwr.width >= vw * 0.65 && cwr.height >= 44 && cwr.height <= 220) {
                                    var prev = compWalk.previousElementSibling;
                                    while (prev && !isElVisible(prev)) {
                                        prev = prev.previousElementSibling;
                                    }
                                    if (prev && !isInsideProjectSettings(prev) && !containsMainComposer(prev)) {
                                        var pvr = prev.getBoundingClientRect();
                                        var pvTxt = (prev.textContent || '').trim();
                                        if (pvr.width >= vw * 0.65 && pvr.height >= 32 && pvr.height <= 92 &&
                                            Math.abs(cwr.top - pvr.bottom) <= 28 &&
                                            !/queued\s+messages|排队消息|tasks?\s+running/i.test(pvTxt)
                                        ) {
                                            var pvBtns = prev.querySelectorAll('button, [role="button"]');
                                            var rightIcons = 0;
                                            var hasAqMeta = false;
                                            for (var pb = 0; pb < pvBtns.length; pb++) {
                                                var pbb = pvBtns[pb];
                                                if (!isElVisible(pbb)) continue;
                                                var pbbr = pbb.getBoundingClientRect();
                                                if (isIconOnlyButton(pbb, pbbr) && pbbr.left >= pvr.left + pvr.width * 0.5) {
                                                    rightIcons++;
                                                    var pba = (pbb.getAttribute('aria-label') || '') + ' ' + (pbb.getAttribute('title') || '');
                                                    if (/expand|collapse|close|dismiss|question|展开|收起|关闭/i.test(pba)) {
                                                        hasAqMeta = true;
                                                    }
                                                }
                                            }
                                            if (rightIcons >= 2 && (hasAqMeta || /^\d+\.\s/.test(pvTxt))) {
                                                addAqCard(prev, null);
                                                break;
                                            }
                                        }
                                    }
                                }
                                compWalk = compWalk.parentElement;
                            }
                        }

                        // Tag each detected ask_question card
                        for (var ci = 0; ci < aqCards.length; ci++) {
                            var card = aqCards[ci];
                            var cardRect = card.getBoundingClientRect();
                            var isExpanded = cardRect.height > 110 || hasSubmitOrOtherInside(card);
                            markAqAttr(card, 'data-ag-aq-card', '1');
                            markAqAttr(card, 'data-ag-aq-state', isExpanded ? 'expanded' : 'collapsed');

                            // 1) Header row & controls
                            var headerRow = aqHeaders[ci];
                            if (!headerRow || !card.contains(headerRow)) {
                                if (!isExpanded) {
                                    // Collapsed bar: pick inner row containing >= 2 icons (or card itself)
                                    var cBtns = card.querySelectorAll('button, [role="button"]');
                                    for (var cb = 0; cb < cBtns.length; cb++) {
                                        var cr0 = cBtns[cb].getBoundingClientRect();
                                        if (isElVisible(cBtns[cb]) && isIconOnlyButton(cBtns[cb], cr0) && cr0.left >= cardRect.left + cardRect.width * 0.35) {
                                            var hTry = cBtns[cb].parentElement;
                                            for (var ht = 0; ht < 4 && hTry && card.contains(hTry); ht++) {
                                                var htr = hTry.getBoundingClientRect();
                                                if (htr.width >= cardRect.width * 0.7 && htr.height <= 92 &&
                                                    getVisibleLabelText(hTry).length >= 2
                                                ) {
                                                    headerRow = hTry;
                                                }
                                                if (hTry === card) break;
                                                hTry = hTry.parentElement;
                                            }
                                            break;
                                        }
                                    }
                                    if (!headerRow) headerRow = card;
                                } else {
                                    // Expanded card without 1/2: locate topmost row holding >= 2 right-side icons + title
                                    var tBtns = card.querySelectorAll('button, [role="button"]');
                                    var topRightBtn = null;
                                    var topBtnY = Infinity;
                                    for (var tb = 0; tb < tBtns.length; tb++) {
                                        var tbr = tBtns[tb].getBoundingClientRect();
                                        if (isElVisible(tBtns[tb]) && isIconOnlyButton(tBtns[tb], tbr) &&
                                            tbr.top <= cardRect.top + 96 && tbr.left >= cardRect.left + cardRect.width * 0.35
                                        ) {
                                            if (tbr.top < topBtnY) {
                                                topBtnY = tbr.top;
                                                topRightBtn = tBtns[tb];
                                            }
                                        }
                                    }
                                    if (topRightBtn) {
                                        var walkH = topRightBtn.parentElement;
                                        for (var wh = 0; wh < 5 && walkH && walkH !== card; wh++) {
                                            var whr = walkH.getBoundingClientRect();
                                            if (whr.width >= cardRect.width * 0.7 && whr.height <= 180 &&
                                                !hasSubmitOrOtherInside(walkH) && getVisibleLabelText(walkH).length >= 2
                                            ) {
                                                headerRow = walkH;
                                                break;
                                            }
                                            walkH = walkH.parentElement;
                                        }
                                    }
                                }
                            }

                            if (headerRow) {
                                var hdrRect = headerRow.getBoundingClientRect();
                                var allHdrBtns = headerRow.querySelectorAll('button, [role="button"]');
                                var ctrlBtns = [];
                                for (var hbi = 0; hbi < allHdrBtns.length; hbi++) {
                                    var hbtn = allHdrBtns[hbi];
                                    if (!isElVisible(hbtn)) continue;
                                    var hbr = hbtn.getBoundingClientRect();
                                    if (hbr.top <= hdrRect.top + 96 && hbr.left >= hdrRect.left + hdrRect.width * 0.32 && isIconOnlyButton(hbtn, hbr)) {
                                        ctrlBtns.push({ el: hbtn, left: hbr.left });
                                    }
                                }
                                ctrlBtns.sort(function(a, b) { return a.left - b.left; });

                                if (ctrlBtns.length >= 2) {
                                    var closeBtn = ctrlBtns[ctrlBtns.length - 1].el;
                                    var toggleBtn = ctrlBtns[ctrlBtns.length - 2].el;
                                    markTouch(closeBtn, 'aq-close', false);
                                    markTouch(toggleBtn, 'aq-toggle', false);
                                    if (ctrlBtns.length >= 3) {
                                        markAqAttr(toggleBtn, 'data-ag-aq-after-nav', '1');
                                    }
                                    for (var nb = 0; nb < ctrlBtns.length - 2; nb++) {
                                        markTouch(ctrlBtns[nb].el, 'aq-nav', false);
                                    }

                                    markAqAttr(headerRow, 'data-ag-aq-header', '1');

                                    var hKids = getVisibleKids(headerRow);
                                    var controlsWrap = null;
                                    for (var hk = 0; hk < hKids.length; hk++) {
                                        if (hKids[hk].contains(toggleBtn) && hKids[hk].contains(closeBtn) &&
                                            hKids[hk] !== closeBtn && getVisibleLabelText(hKids[hk]).length <= 16
                                        ) {
                                            controlsWrap = hKids[hk];
                                            break;
                                        }
                                    }

                                    if (controlsWrap && controlsWrap.contains(ctrlBtns[0].el)) {
                                        markAqAttr(controlsWrap, 'data-ag-aq-controls', '1');
                                        if (!isExpanded) {
                                            for (var tk = 0; tk < hKids.length; tk++) {
                                                if (hKids[tk] !== controlsWrap && getVisibleLabelText(hKids[tk]).length >= 2) {
                                                    markAqAttr(hKids[tk], 'data-ag-aq-title', '1');
                                                    break;
                                                }
                                            }
                                        }
                                    } else {
                                        var firstCtrlEl = ctrlBtns[0].el;
                                        for (var fc = 0; fc < hKids.length; fc++) {
                                            if (hKids[fc] === firstCtrlEl || hKids[fc].contains(firstCtrlEl)) {
                                                markAqAttr(hKids[fc], 'data-ag-aq-push-right', '1');
                                                break;
                                            }
                                        }
                                        for (var tc = 0; tc < hKids.length; tc++) {
                                            var child = hKids[tc];
                                            if (!child.contains(firstCtrlEl) && !child.contains(toggleBtn) &&
                                                !child.contains(closeBtn) && getVisibleLabelText(child).length >= 2
                                            ) {
                                                markAqAttr(child, 'data-ag-aq-title', '1');
                                                break;
                                            }
                                        }
                                    }
                                }
                            }

                            // 2) Footer (Other + Mic + Skip + Submit) when expanded
                            if (isExpanded) {
                                var cardBtns = card.querySelectorAll('button, [role="button"]');
                                var submitBtn = null;
                                var skipBtn = null;
                                for (var fbi = 0; fbi < cardBtns.length; fbi++) {
                                    var fb = cardBtns[fbi];
                                    if (!isElVisible(fb)) continue;
                                    if (!submitBtn && isSubmitBtnNode(fb)) {
                                        submitBtn = fb;
                                    } else if (!skipBtn && isSkipBtnNode(fb)) {
                                        skipBtn = fb;
                                    }
                                }

                                var otherInput = null;
                                var cardInps = card.querySelectorAll('input, textarea, [contenteditable="true"]');
                                for (var fii = 0; fii < cardInps.length; fii++) {
                                    if (isOtherInputNode(cardInps[fii])) {
                                        otherInput = cardInps[fii];
                                        break;
                                    }
                                }

                                var micBtn = null;
                                var otherRect = otherInput ? otherInput.getBoundingClientRect() : null;
                                for (var mbi = 0; mbi < cardBtns.length; mbi++) {
                                    var mb = cardBtns[mbi];
                                    if (!isElVisible(mb) || mb === submitBtn || mb === skipBtn) continue;
                                    if (headerRow && headerRow.contains(mb)) continue;
                                    var mbr = mb.getBoundingClientRect();
                                    if (isIconOnlyButton(mb, mbr) && mbr.top > cardRect.top + 80) {
                                        if (!otherRect || Math.abs(mbr.top - otherRect.top) <= 48) {
                                            micBtn = mb;
                                            break;
                                        }
                                    }
                                }

                                if (submitBtn) markTouch(submitBtn, 'aq-submit', false);
                                if (skipBtn) markTouch(skipBtn, 'aq-skip', false);
                                if (micBtn) markTouch(micBtn, 'aq-mic', false);

                                var footerTarget = otherInput || skipBtn;
                                var primaryAction = submitBtn || skipBtn;
                                var footerEl = null;
                                if (primaryAction && footerTarget) {
                                    var fWalk = primaryAction.parentElement;
                                    for (var fd = 0; fd < 5 && fWalk && fWalk !== card; fd++) {
                                        if (fWalk.contains(footerTarget)) {
                                            var fwr = fWalk.getBoundingClientRect();
                                            if (fwr.height <= 160 && fwr.width >= cardRect.width * 0.6) {
                                                footerEl = fWalk;
                                                break;
                                            }
                                        }
                                        fWalk = fWalk.parentElement;
                                    }
                                }

                                if (footerEl) {
                                    markAqAttr(footerEl, 'data-ag-aq-footer', '1');
                                    var fKids = getVisibleKids(footerEl);
                                    var actionsWrap = null;
                                    var otherWrap = null;
                                    for (var fk = 0; fk < fKids.length; fk++) {
                                        var fkEl = fKids[fk];
                                        if (primaryAction && (fkEl === primaryAction || fkEl.contains(primaryAction)) &&
                                            (!otherInput || !fkEl.contains(otherInput))
                                        ) {
                                            actionsWrap = fkEl;
                                        } else if (otherInput && (fkEl === otherInput || fkEl.contains(otherInput)) &&
                                            (!primaryAction || !fkEl.contains(primaryAction))
                                        ) {
                                            otherWrap = fkEl;
                                        }
                                    }

                                    var hasActionsWrap = false;
                                    if (actionsWrap && actionsWrap !== primaryAction &&
                                        (!skipBtn || actionsWrap.contains(skipBtn)) &&
                                        (!submitBtn || actionsWrap.contains(submitBtn))
                                    ) {
                                        markAqAttr(actionsWrap, 'data-ag-aq-actions', '1');
                                        hasActionsWrap = true;
                                    }

                                    if (otherWrap) {
                                        if (otherWrap !== otherInput && (!micBtn || otherWrap.contains(micBtn))) {
                                            markAqAttr(otherWrap, 'data-ag-aq-other', '1');
                                        } else {
                                            markAqAttr(otherWrap, 'data-ag-aq-other-input', '1');
                                        }
                                    }

                                    if (!hasActionsWrap) {
                                        if (!otherWrap && otherInput) {
                                            markAqAttr(otherInput, 'data-ag-aq-other-input', '1');
                                        }
                                        var firstAct = skipBtn || submitBtn;
                                        if (firstAct) {
                                            for (var fa = 0; fa < fKids.length; fa++) {
                                                if (fKids[fa] === firstAct || fKids[fa].contains(firstAct)) {
                                                    markAqAttr(fKids[fa], 'data-ag-aq-push-right', '1');
                                                    break;
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    } catch (e) {}
                }

                function scanAndTagTouchTargets() {
                    if (!touchEnabled || !document.body) return;
                    try {
                        // Self-heal style & root activation attribute in case SPA hydration touched <head> or <html>
                        ensureTouchComfortStyle();
                        if (document.documentElement && document.documentElement.getAttribute('data-ag-touch-enabled') !== '1') {
                            document.documentElement.setAttribute('data-ag-touch-enabled', '1');
                        }
                        scanGen++;
                        var vw = (document.documentElement && document.documentElement.clientWidth) || window.innerWidth || 390;

                        // 0. Ask-Question Floating Prompt Card (must run BEFORE Composer so Other/Submit/Mic are isolated)
                        scanAskQuestionCards(vw);

                        // 1. Composer toolbar (attach image/file +, permission shield, mic, model chip, right-side Send/Stop)
                        var composerContainers = [];
                        var inputs = document.querySelectorAll('textarea, [contenteditable="true"]');
                        for (var i = 0; i < inputs.length; i++) {
                            var inp = inputs[i];
                            if (!isElVisible(inp) || isInsideProjectSettings(inp)) continue;
                            if (inp.closest && inp.closest('[data-ag-aq-card="1"]')) continue;
                            var p = inp.parentElement;
                            var chosen = null;
                            for (var d = 0; d < 6 && p && p !== document.body; d++) {
                                if (p.querySelector && p.querySelector('[data-ag-aq-card="1"]')) break;
                                var pr = p.getBoundingClientRect();
                                if (pr.width >= vw * 0.55 && pr.height >= 44 && pr.height <= 420) {
                                    if (p.querySelector('button, [role="button"]')) {
                                        chosen = p;
                                    }
                                }
                                p = p.parentElement;
                            }
                            if (chosen && composerContainers.indexOf(chosen) === -1) {
                                composerContainers.push(chosen);
                            }
                        }

                        for (var c = 0; c < composerContainers.length; c++) {
                            var comp = composerContainers[c];
                            var compRect = comp.getBoundingClientRect();
                            var compBtns = comp.querySelectorAll('button, [role="button"]');
                            var rightmostIcon = null;
                            var rightmostX = -Infinity;
                            var compBtnList = [];

                            for (var cb = 0; cb < compBtns.length; cb++) {
                                var b = compBtns[cb];
                                if (!isElVisible(b) || isFormToggle(b) || isAvatarOrProfileButton(b)) continue;
                                if (b.closest && b.closest('[role="menu"], [role="listbox"], [data-ag-aq-card="1"]')) continue;
                                var br = b.getBoundingClientRect();
                                if (br.width < 12 || br.height < 12 || br.height > 68) continue;
                                compBtnList.push({ el: b, rect: br });
                                if (isIconOnlyButton(b, br) && br.right >= compRect.right - 76 && br.right > rightmostX) {
                                    rightmostX = br.right;
                                    rightmostIcon = b;
                                }
                            }

                            var compRows = [];
                            for (var k = 0; k < compBtnList.length; k++) {
                                var item = compBtnList[k];
                                var el = item.el;
                                var br2 = item.rect;
                                var meta = [
                                    el.getAttribute('aria-label') || '',
                                    el.getAttribute('title') || '',
                                    el.getAttribute('data-testid') || '',
                                    getVisibleLabelText(el)
                                ].join(' ');

                                if ((sendBtnRe.test(meta) && isIconOnlyButton(el, br2)) || el === rightmostIcon) {
                                    markTouch(el, 'composer-send', true);
                                    var stopDot = findPureCssStopDot(el);
                                    if (stopDot) {
                                        stopDot.__agAqGen = scanGen;
                                        setAttrIfDiff(stopDot, 'data-ag-stop-dot', '1');
                                    }
                                } else if (isIconOnlyButton(el, br2)) {
                                    markTouch(el, 'composer-icon', true);
                                } else if (br2.height <= (el.getAttribute('data-ag-touch') === 'composer-chip' ? 70 : 56) && br2.width <= 260) {
                                    markTouch(el, 'composer-chip', true);
                                }

                                // Walk up 1..2 parents so tooltip wrappers around buttons still let flex rows get spacing
                                var ancRow = el.parentElement;
                                for (var rDepth = 0; rDepth < 2 && ancRow && ancRow !== comp && ancRow !== document.body; rDepth++) {
                                    if (compRows.indexOf(ancRow) === -1) compRows.push(ancRow);
                                    ancRow = ancRow.parentElement;
                                }
                            }

                            for (var cp = 0; cp < compRows.length; cp++) {
                                var par = compRows[cp];
                                var prRow = par.getBoundingClientRect();
                                if (prRow.height > 68) continue;
                                var taggedInside = par.querySelectorAll('[data-ag-touch^="composer-"]').length;
                                if (taggedInside >= 2) {
                                    if (prRow.width >= compRect.width * 0.72) {
                                        markRowSpacing(par, 'composer-bar', 68);
                                    } else {
                                        markRowSpacing(par, 'composer', 68);
                                    }
                                }
                            }
                        }

                        // 2. Top Header Bar icons & pills (strictly skipping Avatar & scrollable list content)
                        function isInsideVerticalScroller(el) {
                            try {
                                var p = el && el.parentElement;
                                while (p && p !== document.body && p !== document.documentElement) {
                                    var tag = (p.tagName || '').toUpperCase();
                                    if (tag === 'HEADER') return false;
                                    var cs = window.getComputedStyle(p);
                                    if (cs && (cs.overflowY === 'auto' || cs.overflowY === 'scroll') && p.scrollHeight > p.clientHeight + 8) {
                                        return true;
                                    }
                                    p = p.parentElement;
                                }
                            } catch (e) {}
                            return false;
                        }
                        var feedbackHeaderRe = /\b(feedback|give feedback|send feedback|report)\b|反馈/i;
                        var topCandidates = document.querySelectorAll('button, [role="button"], a');
                        var headerRows = [];
                        for (var t = 0; t < topCandidates.length; t++) {
                            var tel = topCandidates[t];
                            if (!isElVisible(tel) || isFormToggle(tel) || isInsideProjectSettings(tel) || isAvatarOrProfileButton(tel)) continue;
                            if (tel.__agTouchGen === scanGen) continue;
                            if (tel.closest && tel.closest('[role="menu"], [role="listbox"]')) continue;
                            if (isInsideVerticalScroller(tel)) continue;
                            var tr = tel.getBoundingClientRect();
                            var inHeaderTag = Boolean(tel.closest && tel.closest('header'));
                            var maxTop = inHeaderTag ? 76 : 52;
                            var maxBottom = inHeaderTag ? 92 : 70;
                            if (tr.top < -4 || tr.top > maxTop || tr.bottom > maxBottom || tr.height > 66) continue;

                            var matchedHeader = false;
                            if (isIconOnlyButton(tel, tr)) {
                                var hMeta = [
                                    tel.getAttribute('aria-label') || '',
                                    tel.getAttribute('title') || '',
                                    tel.getAttribute('data-testid') || '',
                                    (tel.textContent || '').trim()
                                ].join(' ');
                                var usesIconFont = isIconFontElement(tel) ||
                                    Boolean(tel.querySelector && tel.querySelector('mat-icon, .material-icons, [class*="material-symbols"], [class*="google-symbols"]'));
                                if (feedbackHeaderRe.test(hMeta) || (usesIconFont && tr.right >= vw - 110)) {
                                    // Preserve native icon-font/feedback alignment & gap before Avatar; expand invisible hit-slop only
                                    markTouch(tel, 'header-slop-only', true);
                                    matchedHeader = true;
                                } else {
                                    markTouch(tel, 'header-icon', true);
                                    matchedHeader = true;
                                    var wrapEl = tel.parentElement;
                                    if (wrapEl && wrapEl !== document.body && wrapEl.children.length === 1) {
                                        var wr = wrapEl.getBoundingClientRect();
                                        var wcs = window.getComputedStyle(wrapEl);
                                        if (wr.width <= 52 && wr.height <= 52 && wcs && wcs.display !== 'none') {
                                            wrapEl.__agTouchWrapGen = scanGen;
                                            setAttrIfDiff(wrapEl, 'data-ag-touch-wrap', '1');
                                        }
                                    }
                                }
                            } else if (tr.height <= (tel.getAttribute('data-ag-touch') === 'header-pill' ? 66 : 52) && tr.width >= 36 && tr.width <= 220) {
                                markTouch(tel, 'header-pill', true);
                                matchedHeader = true;
                            }
                            if (matchedHeader) {
                                var hAnc = tel.parentElement;
                                for (var hd = 0; hd < 3 && hAnc && hAnc !== document.body; hd++) {
                                    if (headerRows.indexOf(hAnc) === -1) headerRows.push(hAnc);
                                    hAnc = hAnc.parentElement;
                                }
                            }
                        }
                        for (var hp = 0; hp < headerRows.length; hp++) {
                            var hpar = headerRows[hp];
                            var hpr = hpar.getBoundingClientRect();
                            var hCnt = hpar.querySelectorAll('[data-ag-touch^="header-"]').length;
                            if (hpr.height <= 68 && (hCnt >= 2 || (hCnt >= 1 && hpar.querySelector('img')))) {
                                markRowSpacing(hpar, 'header', 68);
                            }
                        }

                        // 3. Permission & Approval buttons (+ split dropdown chevrons + row spacing)
                        var allBtns = document.querySelectorAll('button, [role="button"]');
                        for (var a = 0; a < allBtns.length; a++) {
                            var ab = allBtns[a];
                            if (!isElVisible(ab) || isFormToggle(ab) || isInsideProjectSettings(ab) || isAvatarOrProfileButton(ab)) continue;
                            if (ab.__agTouchGen === scanGen) continue;
                            if (ab.closest && ab.closest('[role="menu"], [role="listbox"], [data-ag-aq-card="1"]')) continue;

                            var ar = ab.getBoundingClientRect();
                            if (ar.width < 28 || ar.height < 20 || ar.height > 64 || ar.width > vw * 0.92) continue;

                            var aTxt = getVisibleLabelText(ab);
                            var aAria = (ab.getAttribute('aria-label') || '').trim();
                            var isApproval = (aTxt.length > 0 && aTxt.length <= 28 && approvalActionRe.test(aTxt)) ||
                                (aAria.length > 0 && aAria.length <= 28 && approvalActionRe.test(aAria));

                            if (!isApproval && aTxt.length >= 2 && aTxt.length <= 28) {
                                var alertWrap = ab.closest && ab.closest('[role="alertdialog"], [role="alert"]');
                                if (alertWrap) {
                                    isApproval = true;
                                } else {
                                    var anc = ab.parentElement;
                                    for (var pa = 0; pa < 4 && anc && anc !== document.body; pa++) {
                                        var ancR = anc.getBoundingClientRect();
                                        if (ancR.height <= 420 && ancR.width >= 180) {
                                            var ancTxt = (anc.innerText || anc.textContent || '');
                                            if (ancTxt.length <= 600 && permissionContextRe.test(ancTxt)) {
                                                isApproval = true;
                                                break;
                                            }
                                        }
                                        anc = anc.parentElement;
                                    }
                                }
                            }

                            if (isApproval) {
                                markTouch(ab, 'approval-btn', true);
                                var aParent = ab.parentElement;
                                if (aParent) {
                                    var sibs = aParent.children;
                                    for (var s = 0; s < sibs.length; s++) {
                                        var sib = sibs[s];
                                        if (sib === ab || !isElVisible(sib)) continue;
                                        var sTag = (sib.tagName || '').toUpperCase();
                                        if (sTag === 'BUTTON' || sib.getAttribute('role') === 'button') {
                                            var sr = sib.getBoundingClientRect();
                                            if (isIconOnlyButton(sib, sr)) {
                                                markTouch(sib, 'approval-chevron', false);
                                            }
                                        }
                                    }
                                    markRowSpacing(aParent, 'approval', 110);
                                    if (aParent.parentElement && aParent.children.length <= 2) {
                                        markRowSpacing(aParent.parentElement, 'approval', 110);
                                    }
                                }
                            }
                        }

                        // 4. Conversations & Sidebar rows and action icons (+, ⋮, expand, etc.)
                        var sidebarRoots = [];
                        var navs = document.querySelectorAll('nav, aside, [role="navigation"]');
                        for (var n = 0; n < navs.length; n++) {
                            if (isElVisible(navs[n]) && !isInsideProjectSettings(navs[n])) {
                                sidebarRoots.push(navs[n]);
                            }
                        }
                        if (sidebarRoots.length === 0) {
                            var bodyTxt = (document.body.innerText || '');
                            var looksLikeMobileHome = /\bprojects\b/i.test(bodyTxt) &&
                                (/\bconversations\b/i.test(bodyTxt) || /\bcustomizations\b/i.test(bodyTxt) || /\bcreate project\b/i.test(bodyTxt));
                            if (looksLikeMobileHome) {
                                sidebarRoots.push(document.body);
                            }
                        }

                        for (var srIdx = 0; srIdx < sidebarRoots.length; srIdx++) {
                            var sRoot = sidebarRoots[srIdx];
                            var sEls = sRoot.querySelectorAll('a, button, [role="button"], [role="treeitem"], [role="listitem"]');
                            for (var se = 0; se < sEls.length; se++) {
                                var sel = sEls[se];
                                if (!isElVisible(sel) || isFormToggle(sel) || isInsideProjectSettings(sel) || isAvatarOrProfileButton(sel)) continue;
                                if (sel.__agTouchGen === scanGen) continue;
                                if (sel.getAttribute('data-ag-proj-more') === '1' || sel.getAttribute('data-ag-proj-native-more') === '1') continue;
                                if (sel.closest && sel.closest('[role="dialog"], [role="menu"], [role="listbox"], [data-ag-aq-card="1"]')) continue;

                                var ser = sel.getBoundingClientRect();
                                var maxRowH = sel.getAttribute('data-ag-touch') === 'sidebar-row' ? 120 : 48;
                                if (isIconOnlyButton(sel, ser)) {
                                    markTouch(sel, 'sidebar-icon', true);
                                } else if (ser.width >= 130 && ser.height >= 22 && ser.height <= maxRowH && sel.childElementCount <= 8) {
                                    markTouch(sel, 'sidebar-row', false);
                                }
                            }
                        }

                        // 5. Popup menus (Add Context, dropdown sheets) & Dialog Close buttons
                        var popMenus = document.querySelectorAll('[role="menu"], [role="listbox"], [data-radix-popper-content-wrapper], [data-floating-ui-portal]');
                        for (var pm = 0; pm < popMenus.length; pm++) {
                            var pMenu = popMenus[pm];
                            if (!isElVisible(pMenu) || isInsideProjectSettings(pMenu)) continue;
                            var mRows = pMenu.querySelectorAll('button, [role="menuitem"], [role="option"], [role="button"], a');
                            for (var mr = 0; mr < mRows.length; mr++) {
                                var mRow = mRows[mr];
                                if (!isElVisible(mRow) || isFormToggle(mRow) || isAvatarOrProfileButton(mRow)) continue;
                                if (mRow.getAttribute('data-ag-ctx-card') === '1' || (mRow.closest && mRow.closest('[data-ag-ctx-card="1"]'))) continue;
                                var mrr = mRow.getBoundingClientRect();
                                if (mrr.width >= 96 && mrr.height >= 24 && mrr.height <= 68) {
                                    markTouch(mRow, 'menu-item', false);
                                }
                            }
                        }

                        var filesHooked = document.querySelector('[data-ag-files-hooked="1"]');
                        if (filesHooked && filesHooked.parentElement) {
                            var sheetRows = filesHooked.parentElement.children;
                            for (var sf = 0; sf < sheetRows.length; sf++) {
                                var sRow = sheetRows[sf];
                                if (sRow.getAttribute('data-ag-ctx-card') === '1' || sRow.getAttribute('data-ag-ctx-title') === '1') continue;
                                if (isElVisible(sRow)) {
                                    markTouch(sRow, 'menu-item', false);
                                }
                            }
                        }

                        var dlgs = document.querySelectorAll('[role="dialog"], [aria-modal="true"]');
                        for (var dl = 0; dl < dlgs.length; dl++) {
                            var dlg = dlgs[dl];
                            if (!isElVisible(dlg) || isInsideProjectSettings(dlg)) continue;
                            if (dlg.getAttribute('data-ag-aq-card') === '1' || (dlg.closest && dlg.closest('[data-ag-aq-card="1"]'))) continue;
                            var dRect = dlg.getBoundingClientRect();
                            var dBtns = dlg.querySelectorAll('button, [role="button"]');
                            for (var db = 0; db < dBtns.length; db++) {
                                var dBtn = dBtns[db];
                                if (!isElVisible(dBtn) || dBtn.__agTouchGen === scanGen || isAvatarOrProfileButton(dBtn)) continue;
                                var dbr = dBtn.getBoundingClientRect();
                                if (!isIconOnlyButton(dBtn, dbr)) continue;
                                var dAria = (dBtn.getAttribute('aria-label') || '') + ' ' + (dBtn.getAttribute('title') || '');
                                var dTxt = getVisibleLabelText(dBtn);
                                var isTopRightClose = dbr.top <= dRect.top + 80 && dbr.right >= dRect.right - 80;
                                if (closeActionRe.test(dAria) || dTxt === '×' || dTxt === '✕' || isTopRightClose) {
                                    markTouch(dBtn, 'dialog-close', true);
                                }
                            }
                        }

                        // 6. Queued Messages card (Send Now / Edit / Delete action icons & collapse chevron)
                        var queuedCards = [];
                        var queuedLabelRe = /^(queued\s+messages|排队消息|队列消息)$/i;
                        var qCandidates = document.querySelectorAll('span, div, p, h2, h3, h4, button');
                        for (var qi = 0; qi < qCandidates.length; qi++) {
                            var qEl = qCandidates[qi];
                            if (qEl.childElementCount > 1) continue;
                            if (qEl.closest && qEl.closest('code, pre, article, blockquote, textarea, [role="dialog"]')) continue;
                            var qTxt = (qEl.textContent || '').trim().replace(/\s+/g, ' ');
                            if (qTxt.length < 4 || qTxt.length > 24 || !queuedLabelRe.test(qTxt)) continue;
                            if (!isElVisible(qEl) || isInsideProjectSettings(qEl)) continue;

                            var qAnc = qEl.parentElement;
                            var bestCard = null;
                            for (var qd = 0; qd < 5 && qAnc && qAnc !== document.body; qd++) {
                                if (qAnc.querySelector && qAnc.querySelector('textarea, [contenteditable="true"]')) break;
                                var qr = qAnc.getBoundingClientRect();
                                if (qr.width >= vw * 0.55 && qr.height >= 44 && qr.height <= 460) {
                                    var btnCount = qAnc.querySelectorAll('button, [role="button"]').length;
                                    if (btnCount >= 2) {
                                        bestCard = qAnc;
                                    }
                                }
                                qAnc = qAnc.parentElement;
                            }
                            if (bestCard && queuedCards.indexOf(bestCard) === -1) {
                                queuedCards.push(bestCard);
                            }
                        }

                        for (var qc = 0; qc < queuedCards.length; qc++) {
                            var qCard = queuedCards[qc];
                            var qBtns = qCard.querySelectorAll('button, [role="button"]');
                            var qActionRows = [];
                            for (var qbIdx = 0; qbIdx < qBtns.length; qbIdx++) {
                                var qb = qBtns[qbIdx];
                                if (!isElVisible(qb) || isFormToggle(qb) || isAvatarOrProfileButton(qb)) continue;
                                if (qb.__agTouchGen === scanGen) continue;
                                var qbr = qb.getBoundingClientRect();
                                if (isIconOnlyButton(qb, qbr)) {
                                    markTouch(qb, 'queued-icon', true);
                                    var qPar = qb.parentElement;
                                    for (var qrd = 0; qrd < 2 && qPar && qPar !== qCard; qrd++) {
                                        if (qActionRows.indexOf(qPar) === -1) qActionRows.push(qPar);
                                        qPar = qPar.parentElement;
                                    }
                                }
                            }
                            for (var qar = 0; qar < qActionRows.length; qar++) {
                                var qRow = qActionRows[qar];
                                var qRowRect = qRow.getBoundingClientRect();
                                if (qRowRect.height <= 68 && qRow.querySelectorAll('[data-ag-touch="queued-icon"]').length >= 2) {
                                    markRowSpacing(qRow, 'queued-actions', 68);
                                }
                            }
                        }

                        // Reconcile: strip stale attributes from elements that left their previous role/view
                        var staleTouch = document.querySelectorAll('[data-ag-touch]');
                        for (var st = 0; st < staleTouch.length; st++) {
                            if (staleTouch[st].__agTouchGen !== scanGen) {
                                staleTouch[st].removeAttribute('data-ag-touch');
                                staleTouch[st].removeAttribute('data-ag-touch-slop');
                                staleTouch[st].removeAttribute('data-ag-touch-rel');
                                staleTouch[st].removeAttribute('data-ag-touch-flex');
                            }
                        }
                        var staleWraps = document.querySelectorAll('[data-ag-touch-wrap]');
                        for (var sw = 0; sw < staleWraps.length; sw++) {
                            if (staleWraps[sw].__agTouchWrapGen !== scanGen) {
                                staleWraps[sw].removeAttribute('data-ag-touch-wrap');
                            }
                        }
                        var staleRows = document.querySelectorAll('[data-ag-touch-row]');
                        for (var sr = 0; sr < staleRows.length; sr++) {
                            if (staleRows[sr].__agTouchRowGen !== scanGen) {
                                staleRows[sr].removeAttribute('data-ag-touch-row');
                            }
                        }
                        var aqAttrList = [
                            'data-ag-stop-dot', 'data-ag-aq-card', 'data-ag-aq-state', 'data-ag-aq-header',
                            'data-ag-aq-controls', 'data-ag-aq-title', 'data-ag-aq-after-nav', 'data-ag-aq-footer',
                            'data-ag-aq-other', 'data-ag-aq-other-input', 'data-ag-aq-actions', 'data-ag-aq-push-right'
                        ];
                        for (var aa = 0; aa < aqAttrList.length; aa++) {
                            var attrName = aqAttrList[aa];
                            var staleAq = document.querySelectorAll('[' + attrName + ']');
                            for (var sa = 0; sa < staleAq.length; sa++) {
                                if (staleAq[sa].__agAqGen !== scanGen) {
                                    staleAq[sa].removeAttribute(attrName);
                                }
                            }
                        }
                    } catch (e) {}
                }

                function scheduleTouchScan(delayMs) {
                    if (!touchEnabled) return;
                    if (touchScanTimer !== null) return;
                    touchScanTimer = setTimeout(function() {
                        touchScanTimer = null;
                        if (!touchEnabled) return;
                        if (touchRaf !== null) cancelAnimationFrame(touchRaf);
                        touchRaf = requestAnimationFrame(function() {
                            touchRaf = null;
                            scanAndTagTouchTargets();
                        });
                    }, delayMs || 100);
                }

                function triggerSettleBurst() {
                    if (!touchEnabled) return;
                    scanAndTagTouchTargets();
                    setTimeout(function() { if (touchEnabled) scanAndTagTouchTargets(); }, 90);
                    setTimeout(function() { if (touchEnabled) scanAndTagTouchTargets(); }, 280);
                    setTimeout(function() { if (touchEnabled) scanAndTagTouchTargets(); }, 650);
                    setTimeout(function() { if (touchEnabled) scanAndTagTouchTargets(); }, 1300);
                }

                var lastKnownHref = window.location ? String(window.location.href || '') : '';
                function checkRouteAndRescan() {
                    if (!touchEnabled) return;
                    var curHref = window.location ? String(window.location.href || '') : '';
                    if (curHref !== lastKnownHref) {
                        lastKnownHref = curHref;
                        triggerSettleBurst();
                    } else if (!document.documentElement || document.documentElement.getAttribute('data-ag-touch-enabled') !== '1') {
                        scanAndTagTouchTargets();
                    }
                }

                window.__agSetTouchComfort = function(enabled) {
                    touchEnabled = Boolean(enabled);
                    ensureTouchComfortStyle();
                    if (touchEnabled) {
                        if (document.documentElement) {
                            document.documentElement.setAttribute('data-ag-touch-enabled', '1');
                        }
                        triggerSettleBurst();
                    } else {
                        if (document.documentElement) {
                            document.documentElement.removeAttribute('data-ag-touch-enabled');
                        }
                        clearTouchTags();
                    }
                    try {
                        var subFrames = document.querySelectorAll('iframe');
                        for (var sf = 0; sf < subFrames.length; sf++) {
                            try {
                                subFrames[sf].contentWindow.postMessage({ __agCmd: 'setTouchComfort', enabled: touchEnabled }, '*');
                            } catch (e2) {}
                        }
                    } catch (e) {}
                };

                try {
                    window.addEventListener('message', function(ev) {
                        var d = ev && ev.data;
                        if (!d || typeof d !== 'object') return;
                        if (d.__agCmd === 'setTouchComfort') {
                            window.__agSetTouchComfort(Boolean(d.enabled));
                        } else if (d.__agCmd === 'setInBackground') {
                            window.__agInBackground = Boolean(d.inBackground);
                        }
                    });
                } catch (e) {}

                ensureTouchComfortStyle();
                if (touchEnabled) {
                    if (document.documentElement) {
                        document.documentElement.setAttribute('data-ag-touch-enabled', '1');
                    }
                    triggerSettleBurst();
                }

                // Hook SPA history transitions so Home <-> Conversation switches immediately re-scan
                try {
                    if (typeof history !== 'undefined' && history) {
                        var origPushState = history.pushState;
                        if (typeof origPushState === 'function') {
                            history.pushState = function() {
                                var r = origPushState.apply(this, arguments);
                                if (touchEnabled) {
                                    lastKnownHref = String(window.location.href || '');
                                    triggerSettleBurst();
                                }
                                return r;
                            };
                        }
                        var origReplaceState = history.replaceState;
                        if (typeof origReplaceState === 'function') {
                            history.replaceState = function() {
                                var r = origReplaceState.apply(this, arguments);
                                if (touchEnabled) {
                                    lastKnownHref = String(window.location.href || '');
                                    triggerSettleBurst();
                                }
                                return r;
                            };
                        }
                    }
                } catch (e) {}

                var lastScrollTs = 0;
                var touchStartX = 0;
                var touchStartY = 0;
                var touchMoved = false;

                try {
                    window.addEventListener('scroll', function() {
                        lastScrollTs = Date.now();
                    }, { capture: true, passive: true });
                } catch (e) {}

                try {
                    if (typeof MutationObserver !== 'undefined' && document.documentElement) {
                        new MutationObserver(function() {
                            if (!touchEnabled) return;
                            var delay = (Date.now() - lastScrollTs < 250) ? 280 : 100;
                            scheduleTouchScan(delay);
                        }).observe(document.documentElement, {
                            childList: true,
                            subtree: true
                        });
                    }
                } catch (e) {}

                try {
                    document.addEventListener('click', function() {
                        if (touchEnabled) {
                            scheduleTouchScan(80);
                            setTimeout(function() { if (touchEnabled) scanAndTagTouchTargets(); }, 300);
                            setTimeout(function() { if (touchEnabled) scanAndTagTouchTargets(); }, 750);
                        }
                    }, true);
                    document.addEventListener('touchstart', function(ev) {
                        var t0 = ev && ev.touches && ev.touches[0];
                        if (t0) {
                            touchStartX = t0.clientX;
                            touchStartY = t0.clientY;
                            touchMoved = false;
                        }
                    }, { capture: true, passive: true });
                    document.addEventListener('touchmove', function(ev) {
                        if (touchMoved) return;
                        var t0 = ev && ev.touches && ev.touches[0];
                        if (t0 && (Math.abs(t0.clientX - touchStartX) >= 10 || Math.abs(t0.clientY - touchStartY) >= 10)) {
                            touchMoved = true;
                        }
                    }, { capture: true, passive: true });
                    document.addEventListener('touchend', function() {
                        if (touchEnabled && !touchMoved && Date.now() - lastScrollTs >= 300) {
                            scheduleTouchScan(140);
                        }
                    }, { capture: true, passive: true });
                    document.addEventListener('transitionend', function() {
                        if (touchEnabled && Date.now() - lastScrollTs >= 400) {
                            scheduleTouchScan(80);
                        }
                    }, true);
                    window.addEventListener('popstate', function() {
                        if (touchEnabled) triggerSettleBurst();
                    });
                    window.addEventListener('hashchange', function() {
                        if (touchEnabled) triggerSettleBurst();
                    });
                    var lastTouchResizeW = window.innerWidth || 0;
                    window.addEventListener('resize', function() {
                        var curW = window.innerWidth || 0;
                        if (touchEnabled && Math.abs(curW - lastTouchResizeW) >= 2) {
                            lastTouchResizeW = curW;
                            scheduleTouchScan(120);
                        }
                    });
                } catch (e) {}

                // Lightweight foreground watchdog: ensures newly loaded views or late SPA hydration
                // never lose touch sizing (completely idle while app is in background)
                try {
                    setInterval(function() {
                        if (!touchEnabled || window.__agInBackground || document.hidden) return;
                        checkRouteAndRescan();
                    }, 750);
                } catch (e) {}
            })();

            // 10. Seamless System Bar Theme Sync:
            //     Samples the page's real top/body surface color and syncs Android status bar & navigation bar
            //     so there is zero blue-grey seam in pure-black dark mode or in-app theme switches.
            (function initThemeColorSync() {
                if (window !== window.top) return;
                if (!bridge || typeof bridge.syncThemeColor !== 'function') return;
                var lastSyncedHex = '';
                var themeTimer = null;

                function parseOpaqueRgb(str) {
                    if (!str || str === 'transparent') return null;
                    var m = String(str).match(/^rgba?\(\s*(\d+)\s*,\s*(\d+)\s*,\s*(\d+)(?:\s*,\s*([0-9.]+))?\s*\)$/i);
                    if (!m) return null;
                    var alpha = typeof m[4] === 'undefined' ? 1 : parseFloat(m[4]);
                    if (isNaN(alpha) || alpha < 0.85) return null;
                    return { r: parseInt(m[1], 10), g: parseInt(m[2], 10), b: parseInt(m[3], 10) };
                }

                function toHex2(n) {
                    var h = Math.max(0, Math.min(255, n)).toString(16);
                    return h.length < 2 ? '0' + h : h;
                }

                function sampleAndSyncThemeColor() {
                    try {
                        var rgb = null;
                        var vw = (document.documentElement && document.documentElement.clientWidth) || window.innerWidth || 390;

                        // Prefer actual rendered surface right under the status bar
                        if (typeof document.elementsFromPoint === 'function') {
                            var stack = document.elementsFromPoint(Math.floor(vw * 0.5), 14);
                            for (var i = 0; i < stack.length; i++) {
                                var el = stack[i];
                                if (!el || el.id === 'ag-ps-curtain') continue;
                                var parsed = parseOpaqueRgb(window.getComputedStyle(el).backgroundColor);
                                if (parsed) {
                                    rgb = parsed;
                                    break;
                                }
                            }
                        }

                        if (!rgb) {
                            var fallbacks = [
                                document.querySelector('header'),
                                document.querySelector('main'),
                                document.getElementById('root'),
                                document.body,
                                document.documentElement
                            ];
                            for (var f = 0; f < fallbacks.length; f++) {
                                if (!fallbacks[f]) continue;
                                var p2 = parseOpaqueRgb(window.getComputedStyle(fallbacks[f]).backgroundColor);
                                if (p2) {
                                    rgb = p2;
                                    break;
                                }
                            }
                        }

                        if (!rgb) return;
                        var hex = '#' + toHex2(rgb.r) + toHex2(rgb.g) + toHex2(rgb.b);
                        var lum = 0.299 * rgb.r + 0.587 * rgb.g + 0.114 * rgb.b;
                        var isDarkBg = lum < 140;
                        var key = hex + ':' + (isDarkBg ? '1' : '0');
                        if (key === lastSyncedHex) return;
                        lastSyncedHex = key;
                        bridge.syncThemeColor(hex, isDarkBg);
                    } catch (e) {}
                }

                function scheduleThemeSync(delayMs) {
                    if (themeTimer !== null) clearTimeout(themeTimer);
                    themeTimer = setTimeout(function() {
                        themeTimer = null;
                        sampleAndSyncThemeColor();
                    }, delayMs || 150);
                }

                setTimeout(sampleAndSyncThemeColor, 60);
                setTimeout(sampleAndSyncThemeColor, 350);
                setTimeout(sampleAndSyncThemeColor, 1000);

                try {
                    if (typeof MutationObserver !== 'undefined') {
                        var obs = new MutationObserver(function() { scheduleThemeSync(120); });
                        if (document.documentElement) {
                            obs.observe(document.documentElement, { attributes: true, attributeFilter: ['class', 'style', 'data-theme'] });
                        }
                        if (document.body) {
                            obs.observe(document.body, { attributes: true, attributeFilter: ['class', 'style', 'data-theme'] });
                        }
                    }
                } catch (e) {}

                try {
                    document.addEventListener('click', function() { scheduleThemeSync(200); }, true);
                    if (window.matchMedia) {
                        var mq = window.matchMedia('(prefers-color-scheme: dark)');
                        if (typeof mq.addEventListener === 'function') {
                            mq.addEventListener('change', function() { scheduleThemeSync(120); });
                        }
                    }
                } catch (e) {}
            })();

            // 11. Subtle Mobile Reading Polish & Top-Bar Declutter:
            //     - Softens <pre> code blocks with 12px radius & prevents accidental edge-back swipe
            //       when scrolling wide code snippets or tables horizontally.
            //     - Hides the redundant top-bar right-side "Send feedback" exclamation icon
            //       (Settings -> Give Feedback remains completely intact).
            //     - 100% non-invasive & Trusted-Types safe (zero innerHTML).
            (function initMobileReadingPolish() {
                try {
                    function ensureReadingPolishStyle() {
                        if (document.getElementById('ag-reading-polish-style')) return;
                        var style = document.createElement('style');
                        style.id = 'ag-reading-polish-style';
                        style.textContent =
                            'body {' +
                            '  -webkit-font-smoothing: antialiased;' +
                            '  text-rendering: optimizeLegibility;' +
                            '}' +
                            'pre {' +
                            '  border-radius: 12px !important;' +
                            '  overscroll-behavior-x: contain;' +
                            '  -webkit-overflow-scrolling: touch;' +
                            '}' +
                            'pre code {' +
                            '  overscroll-behavior-x: contain;' +
                            '}' +
                            'table, [class*="overflow-x-auto"], [class*="overflow-x-scroll"] {' +
                            '  overscroll-behavior-x: contain;' +
                            '  -webkit-overflow-scrolling: touch;' +
                            '}' +
                            '[data-ag-hide-feedback="1"] {' +
                            '  display: none !important;' +
                            '}' +
                            '[data-ag-file-toolbar-wrap="1"] {' +
                            '  height: auto !important;' +
                            '  min-height: 0 !important;' +
                            '  max-height: none !important;' +
                            '  overflow: visible !important;' +
                            '}' +
                            '[data-ag-file-toolbar="1"] {' +
                            '  display: flex !important;' +
                            '  flex-wrap: wrap !important;' +
                            '  align-items: center !important;' +
                            '  height: auto !important;' +
                            '  min-height: 0 !important;' +
                            '  max-height: none !important;' +
                            '  padding-top: 6px !important;' +
                            '  padding-bottom: 6px !important;' +
                            '  row-gap: 6px !important;' +
                            '  overflow: visible !important;' +
                            '}' +
                            '[data-ag-file-path="1"] {' +
                            '  flex: 1 0 100% !important;' +
                            '  width: 100% !important;' +
                            '  max-width: 100% !important;' +
                            '  min-width: 0 !important;' +
                            '  height: auto !important;' +
                            '  max-height: none !important;' +
                            '  overflow: visible !important;' +
                            '  flex-wrap: wrap !important;' +
                            '  justify-content: flex-start !important;' +
                            '  direction: ltr !important;' +
                            '  text-align: left !important;' +
                            '  -webkit-mask-image: none !important;' +
                            '  mask-image: none !important;' +
                            '  white-space: normal !important;' +
                            '  word-break: break-all !important;' +
                            '  overflow-wrap: anywhere !important;' +
                            '  text-overflow: clip !important;' +
                            '  line-height: 1.35 !important;' +
                            '  padding-right: 4px !important;' +
                            '}' +
                            '[data-ag-file-path="1"] * {' +
                            '  flex-wrap: wrap !important;' +
                            '  justify-content: flex-start !important;' +
                            '  direction: ltr !important;' +
                            '  text-align: left !important;' +
                            '  -webkit-mask-image: none !important;' +
                            '  mask-image: none !important;' +
                            '  white-space: normal !important;' +
                            '  word-break: break-all !important;' +
                            '  overflow-wrap: anywhere !important;' +
                            '  text-overflow: clip !important;' +
                            '  overflow: visible !important;' +
                            '  max-width: 100% !important;' +
                            '  height: auto !important;' +
                            '  max-height: none !important;' +
                            '}' +
                            '[data-ag-file-actions="1"] {' +
                            '  flex: 0 1 auto !important;' +
                            '  width: auto !important;' +
                            '  min-width: 0 !important;' +
                            '  max-width: 100% !important;' +
                            '  margin-left: 0 !important;' +
                            '}' +
                            '[data-ag-proj-more="1"] {' +
                            '  width: 30px !important;' +
                            '  height: 30px !important;' +
                            '  min-width: 30px !important;' +
                            '  min-height: 30px !important;' +
                            '  padding: 0 !important;' +
                            '  border: none !important;' +
                            '  border-radius: 8px !important;' +
                            '  background: transparent !important;' +
                            '  color: inherit !important;' +
                            '  opacity: 0.72 !important;' +
                            '  display: inline-flex !important;' +
                            '  align-items: center !important;' +
                            '  justify-content: center !important;' +
                            '  flex-shrink: 0 !important;' +
                            '  cursor: pointer !important;' +
                            '  touch-action: manipulation !important;' +
                            '  -webkit-tap-highlight-color: transparent !important;' +
                            '  transition: background-color 120ms ease, opacity 120ms ease, transform 90ms ease !important;' +
                            '}' +
                            '[data-ag-proj-more="1"]:active {' +
                            '  background-color: rgba(128, 128, 128, 0.16) !important;' +
                            '  opacity: 1 !important;' +
                            '  transform: scale(0.94) !important;' +
                            '}' +
                            '[data-ag-proj-native-more="1"] {' +
                            '  opacity: 0.78 !important;' +
                            '  visibility: visible !important;' +
                            '  pointer-events: auto !important;' +
                            '  width: 30px !important;' +
                            '  height: 30px !important;' +
                            '  min-width: 30px !important;' +
                            '  min-height: 30px !important;' +
                            '  margin-right: 4px !important;' +
                            '  display: inline-flex !important;' +
                            '  align-items: center !important;' +
                            '  justify-content: center !important;' +
                            '  border-radius: 8px !important;' +
                            '  flex-shrink: 0 !important;' +
                            '}';
                        (document.head || document.documentElement).appendChild(style);
                    }
                    ensureReadingPolishStyle();

                    var fbMetaRe = /\b(feedback|give feedback|send feedback|report\s+(?:a\s+)?(?:bug|issue|problem))\b|反馈/i;
                    var fbLigatureRe = /^(feedback|announcement|sms_failed|chat_error|report)$/i;
                    var isTopFrame = true;
                    try { isTopFrame = (window === window.top); } catch (e) { isTopFrame = false; }
                    var syncedAvatarLeft = 0;

                    function broadcastTopBarAvatar(avatarLeft, feedbackHidden, targetWin) {
                        if (!isTopFrame || !avatarLeft) return;
                        var msg = {
                            __agCmd: 'syncTopBarAvatar',
                            avatarLeft: Math.round(avatarLeft),
                            feedbackHidden: Boolean(feedbackHidden)
                        };
                        if (targetWin && typeof targetWin.postMessage === 'function') {
                            try { targetWin.postMessage(msg, '*'); } catch (e) {}
                            return;
                        }
                        try {
                            var frames = document.querySelectorAll('iframe');
                            for (var fi = 0; fi < frames.length; fi++) {
                                try {
                                    if (frames[fi].contentWindow) {
                                        frames[fi].contentWindow.postMessage(msg, '*');
                                    }
                                } catch (e2) {}
                            }
                        } catch (e) {}
                    }

                    function requestTopBarAvatarFromTop() {
                        if (isTopFrame) return;
                        try {
                            if (window.top && typeof window.top.postMessage === 'function') {
                                window.top.postMessage({ __agCmd: 'requestTopBarAvatar' }, '*');
                            }
                        } catch (e) {}
                    }

                    function rebalanceTopBarAfterFeedbackHide() {
                        try {
                            if (document.documentElement && document.documentElement.classList.contains('ag-ps-active')) return;
                            var vw = (document.documentElement && document.documentElement.clientWidth) || window.innerWidth || 390;

                            // 1. Locate top-right Avatar button in this frame (if present)
                            var avatarEl = null;
                            var allTop = document.querySelectorAll('button, [role="button"], a');
                            for (var a = 0; a < allTop.length; a++) {
                                var cand = allTop[a];
                                if (cand.getAttribute('data-ag-hide-feedback') === '1') continue;
                                if (cand.closest && cand.closest('[role="dialog"], [role="menu"], [role="listbox"], [data-ag-ps-dialog="1"]')) continue;
                                var ar = cand.getBoundingClientRect();
                                if (ar.width < 22 || ar.height < 22 || ar.width > 58 || ar.height > 58) continue;
                                if (ar.top < -4 || ar.top > 76 || ar.bottom > 92 || ar.right < vw - 28) continue;
                                if (cand.querySelector && cand.querySelector('img, picture, canvas')) {
                                    avatarEl = cand;
                                    break;
                                }
                                var aMeta = (cand.getAttribute('aria-label') || '') + ' ' + (cand.getAttribute('title') || '');
                                if (/\b(account|profile|avatar|google account)\b|账号|头像/i.test(aMeta)) {
                                    avatarEl = cand;
                                    break;
                                }
                            }
                            if (!avatarEl) {
                                var topImgs = document.querySelectorAll('img');
                                for (var im = 0; im < topImgs.length; im++) {
                                    var img = topImgs[im];
                                    if (img.closest && img.closest('[role="dialog"], [role="menu"], [data-ag-ps-dialog="1"]')) continue;
                                    var ir = img.getBoundingClientRect();
                                    if (ir.width >= 22 && ir.width <= 56 && ir.height >= 22 && ir.height <= 56 &&
                                        ir.top >= -4 && ir.top <= 76 && ir.bottom <= 92 && ir.right >= vw - 28) {
                                        avatarEl = img;
                                        break;
                                    }
                                }
                            }

                            if (avatarEl) {
                                // Step A: Shrink any fixed-width wrapper holding only Avatar + hidden Feedback icon
                                var avCur = avatarEl.parentElement;
                                for (var ad = 0; ad < 4 && avCur && avCur !== document.body; ad++) {
                                    var avTag = (avCur.tagName || '').toUpperCase();
                                    if (avTag === 'HEADER' || avTag === 'NAV' || avTag === 'MAIN') break;
                                    var avr = avCur.getBoundingClientRect();
                                    if (avr.height > 84 || avr.width > 160) break;
                                    if (avCur.querySelector('[data-ag-hide-feedback="1"]') && avr.width >= 68) {
                                        var visBtns = 0;
                                        var subBtns = avCur.querySelectorAll('button, [role="button"], a');
                                        for (var sb = 0; sb < subBtns.length; sb++) {
                                            if (subBtns[sb].getAttribute('data-ag-hide-feedback') !== '1' && subBtns[sb].getBoundingClientRect().width > 2) {
                                                visBtns++;
                                            }
                                        }
                                        if (visBtns <= 1) {
                                            avCur.style.setProperty('width', 'auto', 'important');
                                            avCur.style.setProperty('min-width', '0', 'important');
                                        }
                                    }
                                    avCur = avCur.parentElement;
                                }
                                if (isTopFrame) {
                                    var hasHiddenFb = Boolean(document.querySelector('[data-ag-hide-feedback="1"]'));
                                    broadcastTopBarAvatar(avatarEl.getBoundingClientRect().left, hasHiddenFb, null);
                                }
                            }

                            function getAvatarLeft() {
                                if (avatarEl) return avatarEl.getBoundingClientRect().left;
                                if (!isTopFrame && syncedAvatarLeft > vw * 0.55) return syncedAvatarLeft;
                                return 0;
                            }

                            var avatarLeft = getAvatarLeft();
                            if (!avatarLeft) return;

                            // 2. Locate rightmost visible top-bar action button to the left of Avatar (e.g. Refresh, Settings, or Sidebar toggle)
                            var prevBtn = null;
                            var bestRight = -1;
                            for (var b = 0; b < allTop.length; b++) {
                                var btn = allTop[b];
                                if (btn === avatarEl || btn.getAttribute('data-ag-hide-feedback') === '1') continue;
                                if (btn.closest && btn.closest('[role="dialog"], [role="menu"], [role="listbox"], [data-ag-ps-dialog="1"]')) continue;
                                var br = btn.getBoundingClientRect();
                                if (br.width < 16 || br.height < 16 || br.width > 64 || br.height > 64) continue;
                                if (br.top < -4 || br.top > 76 || br.bottom > 92) continue;
                                if (br.left < vw * 0.35 || br.right > avatarLeft - 8) continue;
                                if (br.right > bestRight) {
                                    bestRight = br.right;
                                    prevBtn = btn;
                                }
                            }
                            if (!prevBtn) return;

                            var targetGap = 10;
                            var currentGap = avatarLeft - prevBtn.getBoundingClientRect().right;
                            var excess = Math.round(currentGap - targetGap);

                            // Step B: Collapse empty spacer sibling or reserved padding-right / margin-right / right offset
                            if (excess >= 12 && excess <= 96) {
                                var pCur = prevBtn;
                                for (var pd = 0; pd < 7 && pCur && pCur !== document.body; pd++) {
                                    var pr = pCur.getBoundingClientRect();
                                    if (pr.height > 96) break;

                                    var sib = pCur.nextElementSibling;
                                    if (sib && (!avatarEl || (sib !== avatarEl && !(sib.contains && sib.contains(avatarEl))))) {
                                        var sr = sib.getBoundingClientRect();
                                        var sibTxt = (sib.textContent || '').trim();
                                        var sibVisInteractive = 0;
                                        var sibEls = sib.querySelectorAll('button, [role="button"], a, img, svg');
                                        for (var si = 0; si < sibEls.length; si++) {
                                            if (sibEls[si].getBoundingClientRect().width > 2 && sibEls[si].getBoundingClientRect().height > 2) {
                                                sibVisInteractive++;
                                            }
                                        }
                                        if (sr.width >= 20 && sr.width <= 128 && sr.height <= 96 && sibTxt.length === 0 && sibVisInteractive === 0) {
                                            var nextW = Math.max(0, Math.round(sr.width - excess));
                                            if (nextW <= 6) {
                                                sib.style.setProperty('display', 'none', 'important');
                                            } else {
                                                sib.style.setProperty('width', nextW + 'px', 'important');
                                                sib.style.setProperty('min-width', '0', 'important');
                                            }
                                            if (getAvatarLeft() - prevBtn.getBoundingClientRect().right <= targetGap + 6) return;
                                        }
                                    }

                                    var cs = window.getComputedStyle(pCur);
                                    if (cs) {
                                        var padR = parseFloat(cs.paddingRight || '0') || 0;
                                        if (padR >= excess) {
                                            var newPadR = Math.max(8, Math.round(padR - excess));
                                            pCur.style.setProperty('padding-right', newPadR + 'px', 'important');
                                            if (getAvatarLeft() - prevBtn.getBoundingClientRect().right <= targetGap + 6) return;
                                        }

                                        var marR = parseFloat(cs.marginRight || '0') || 0;
                                        if (marR >= excess + 2) {
                                            var newMarR = Math.max(0, Math.round(marR - excess));
                                            pCur.style.setProperty('margin-right', newMarR + 'px', 'important');
                                            if (getAvatarLeft() - prevBtn.getBoundingClientRect().right <= targetGap + 6) return;
                                        }

                                        if (cs.position === 'absolute' || cs.position === 'fixed') {
                                            var rightOff = parseFloat(cs.right || '0');
                                            if (!isNaN(rightOff) && rightOff >= excess + 2) {
                                                var newRight = Math.max(0, Math.round(rightOff - excess));
                                                pCur.style.setProperty('right', newRight + 'px', 'important');
                                                if (getAvatarLeft() - prevBtn.getBoundingClientRect().right <= targetGap + 6) return;
                                            }
                                        }
                                    }
                                    pCur = pCur.parentElement;
                                }
                            }

                            // Step C: Idempotent right-side icon cluster alignment so spacing before Avatar matches sibling icon spacing
                            var cluster = null;
                            var cCur = prevBtn.parentElement;
                            for (var cd = 0; cd < 5 && cCur && cCur !== document.body; cd++) {
                                var cTag = (cCur.tagName || '').toUpperCase();
                                if (cTag === 'HEADER' || cTag === 'NAV' || cTag === 'MAIN') break;
                                if (avatarEl && cCur.contains && cCur.contains(avatarEl)) break;
                                var cr = cCur.getBoundingClientRect();
                                if (cr.height > 84 || cr.width > vw * 0.58) break;
                                if (cr.left < vw * 0.35) break;
                                var cBtns = cCur.querySelectorAll('button, [role="button"], a');
                                var cVis = 0;
                                for (var cb = 0; cb < cBtns.length; cb++) {
                                    if (cBtns[cb].getAttribute('data-ag-hide-feedback') !== '1' && cBtns[cb].getBoundingClientRect().width > 2) {
                                        cVis++;
                                    }
                                }
                                if (cVis >= 2) {
                                    cluster = cCur;
                                }
                                cCur = cCur.parentElement;
                            }
                            if (!cluster) {
                                cluster = prevBtn;
                            }
                            if (cluster) {
                                var prevShift = parseFloat(cluster.getAttribute('data-ag-hdr-shift') || '0') || 0;
                                var liveGap = getAvatarLeft() - prevBtn.getBoundingClientRect().right;
                                var unshiftedGap = liveGap + prevShift;
                                var desiredShift = Math.round(unshiftedGap - targetGap);
                                if (desiredShift < 6 || desiredShift > 84) {
                                    desiredShift = 0;
                                }
                                if (Math.abs(desiredShift - prevShift) >= 2) {
                                    if (desiredShift > 0) {
                                        cluster.style.setProperty('transform', 'translateX(' + desiredShift + 'px)', 'important');
                                        cluster.setAttribute('data-ag-hdr-shift', String(desiredShift));
                                    } else {
                                        cluster.style.removeProperty('transform');
                                        cluster.removeAttribute('data-ag-hdr-shift');
                                    }
                                }
                            }
                        } catch (e) {}
                    }

                    function forceHideFeedbackEl(el) {
                        el.setAttribute('data-ag-hide-feedback', '1');
                        el.style.setProperty('display', 'none', 'important');
                        var cur = el.parentElement;
                        for (var d = 0; d < 4 && cur && cur !== document.body; d++) {
                            var tag = (cur.tagName || '').toUpperCase();
                            if (tag === 'HEADER' || tag === 'NAV' || tag === 'MAIN') break;
                            var pr = cur.getBoundingClientRect();
                            if (pr.width > 68 || pr.height > 68) break;
                            if (cur.querySelectorAll('button, [role="button"], a, img, picture, canvas, input').length > 1) break;
                            cur.setAttribute('data-ag-hide-feedback', '1');
                            cur.style.setProperty('display', 'none', 'important');
                            cur = cur.parentElement;
                        }
                    }

                    function hideTopBarFeedbackButtons() {
                        try {
                            ensureReadingPolishStyle();
                            var vw = (document.documentElement && document.documentElement.clientWidth) || window.innerWidth || 390;
                            var btns = document.querySelectorAll('button, [role="button"], a');
                            for (var i = 0; i < btns.length; i++) {
                                var el = btns[i];
                                if (el.getAttribute('data-ag-hide-feedback') === '1') {
                                    var csHid = window.getComputedStyle(el);
                                    if (csHid && csHid.display !== 'none') {
                                        forceHideFeedbackEl(el);
                                    }
                                    continue;
                                }
                                if (el.closest && el.closest('[role="dialog"], [role="menu"], [role="listbox"], [data-ag-ps-dialog="1"]')) continue;
                                if (el.querySelector && el.querySelector('img, picture, canvas')) continue;
                                var r = el.getBoundingClientRect();
                                if (r.width <= 0 || r.height <= 0) continue;
                                if (r.top < -4 || r.top > 76 || r.bottom > 92 || r.width > 58 || r.height > 58 || r.right < vw - 145) {
                                    continue;
                                }
                                var metaParts = [
                                    el.getAttribute('aria-label') || '',
                                    el.getAttribute('title') || '',
                                    el.getAttribute('data-testid') || '',
                                    el.getAttribute('data-tooltip') || '',
                                    el.getAttribute('mattooltip') || ''
                                ];
                                if (el.querySelectorAll) {
                                    var innerLabeled = el.querySelectorAll('[aria-label], [title], [data-testid]');
                                    for (var il = 0; il < innerLabeled.length && il < 4; il++) {
                                        metaParts.push(innerLabeled[il].getAttribute('aria-label') || '');
                                        metaParts.push(innerLabeled[il].getAttribute('title') || '');
                                        metaParts.push(innerLabeled[il].getAttribute('data-testid') || '');
                                    }
                                }
                                var meta = metaParts.join(' ');
                                var rawTxt = (el.textContent || '').trim();
                                if (fbMetaRe.test(meta) || fbLigatureRe.test(rawTxt)) {
                                    forceHideFeedbackEl(el);
                                }
                            }
                            rebalanceTopBarAfterFeedbackHide();
                            enhanceFilePreviewToolbar(vw);
                            enhanceRemoteControlHostList(vw);
                            enhanceProjectRowMenus(vw);
                        } catch (e) {}
                    }

                    var polishShadowObserver = null;
                    function observePolishShadowRoot(sr) {
                        if (!sr || sr.__agPolishObserved || typeof MutationObserver === 'undefined') return;
                        sr.__agPolishObserved = true;
                        try {
                            if (!polishShadowObserver) {
                                var srTimer = null;
                                polishShadowObserver = new MutationObserver(function() {
                                    if (srTimer !== null) return;
                                    srTimer = setTimeout(function() {
                                        srTimer = null;
                                        hideTopBarFeedbackButtons();
                                    }, 120);
                                });
                            }
                            polishShadowObserver.observe(sr, { childList: true, subtree: true });
                        } catch (e) {}
                    }

                    function queryAllDeepForPolish(root, selector, out) {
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
                                    observePolishShadowRoot(all[j].shadowRoot);
                                    queryAllDeepForPolish(all[j].shadowRoot, selector, out);
                                }
                            }
                        } catch (e) {}
                        return out;
                    }

                    function queryButtonsDeepForPolish(root, out) {
                        return queryAllDeepForPolish(root, 'button, [role="button"]', out);
                    }

                    function getDeepText(node, chunks) {
                        chunks = chunks || [];
                        if (!node) return '';
                        try {
                            if (node.nodeType === 3) {
                                var v = (node.nodeValue || '').trim();
                                if (v) chunks.push(v);
                                return chunks.join(' ');
                            }
                            if (node.nodeType === 1) {
                                var tag = (node.tagName || '').toUpperCase();
                                if (tag === 'SCRIPT' || tag === 'STYLE' || tag === 'SVG') {
                                    return chunks.join(' ');
                                }
                                if (node.shadowRoot) {
                                    observePolishShadowRoot(node.shadowRoot);
                                    getDeepText(node.shadowRoot, chunks);
                                }
                            }
                            var kids = node.childNodes || [];
                            for (var i = 0; i < kids.length; i++) {
                                getDeepText(kids[i], chunks);
                            }
                        } catch (e) {}
                        return chunks.join(' ');
                    }

                    function setImp(el, prop, val) {
                        if (el && el.style && el.style.setProperty) {
                            el.style.setProperty(prop, val, 'important');
                        }
                    }

                    function getVisibleDirectChildren(el) {
                        var out = [];
                        var kids = el.children || [];
                        for (var i = 0; i < kids.length; i++) {
                            var kr = kids[i].getBoundingClientRect();
                            if (kr.width > 2 && kr.height > 2) {
                                out.push(kids[i]);
                            }
                        }
                        return out;
                    }

                    function parentOrHost(node) {
                        if (!node) return null;
                        if (node.parentElement) return node.parentElement;
                        var rn = node.getRootNode && node.getRootNode();
                        return (rn && rn.host) ? rn.host : null;
                    }

                    function deepElementFromPoint(x, y) {
                        try {
                            var el = document.elementFromPoint(x, y);
                            var guard = 0;
                            while (el && el.shadowRoot && typeof el.shadowRoot.elementFromPoint === 'function' && guard < 6) {
                                var inner = el.shadowRoot.elementFromPoint(x, y);
                                if (!inner || inner === el) break;
                                el = inner;
                                guard++;
                            }
                            return el;
                        } catch (e) {
                            return null;
                        }
                    }

                    function isValidFilePathSlot(el) {
                        if (!el || el.nodeType !== 1) return false;
                        var tag = (el.tagName || '').toUpperCase();
                        if (tag === 'BUTTON' || tag === 'INPUT' || tag === 'TEXTAREA' || tag === 'SVG' || tag === 'IMG') return false;
                        if (el.getAttribute('role') === 'tab' || el.getAttribute('role') === 'button') return false;
                        if (el.getAttribute('data-ag-touch')) return false;
                        if (el.querySelector && el.querySelector('input, textarea, [data-ag-touch^="header-"]')) {
                            return false;
                        }
                        var r = el.getBoundingClientRect();
                        if (r.width <= 8 || r.height <= 10) return false;
                        var txt = getDeepText(el).replace(/\s+/g, ' ').trim();
                        return txt.length >= 2 && txt.length <= 500;
                    }

                    function extractLeafFilenamePrefix(pathEl) {
                        var raw = getDeepText(pathEl).replace(/\s+/g, ' ').trim();
                        if (!raw) return '';
                        var parts = raw.split(/[\s\/\\›»>|]+/);
                        var chosen = '';
                        for (var i = parts.length - 1; i >= 0; i--) {
                            var tok = (parts[i] || '').trim();
                            if (!tok) continue;
                            if (/[a-z0-9_\u4e00-\u9fa5-]\.[a-z0-9]{1,12}$/i.test(tok)) {
                                chosen = tok;
                                break;
                            }
                        }
                        if (!chosen) {
                            for (var j = parts.length - 1; j >= 0; j--) {
                                var tok2 = (parts[j] || '').trim();
                                if (tok2.length >= 2 && !/^(\{\}|m↓|…|\.+)$/i.test(tok2)) {
                                    chosen = tok2;
                                    break;
                                }
                            }
                        }
                        if (!chosen) return '';
                        return chosen.slice(0, Math.min(chosen.length, 8)).toLowerCase();
                    }

                    function matchesTabBarSignature(tabBar, prefix) {
                        if (!tabBar) return false;
                        if (prefix && prefix.length >= 2) {
                            var tabTxt = getDeepText(tabBar).toLowerCase();
                            if (tabTxt.indexOf(prefix) !== -1) return true;
                        }
                        if (queryAllDeepForPolish(tabBar, '[role="tab"], [role="tablist"]').length > 0) {
                            return true;
                        }
                        return false;
                    }

                    function hasMatchingTabBarAbove(rowEl, pathEl, vw) {
                        try {
                            var rowRect = rowEl.getBoundingClientRect();
                            if (rowRect.top < 58) return false;
                            var prefix = extractLeafFilenamePrefix(pathEl);

                            // Strategy A: Walk up to 8 DOM / Shadow-Host ancestors to find the sibling Tab Bar header above ActiveFilePane
                            var cur = rowEl;
                            for (var d = 0; d < 8 && cur && cur !== document.body && cur !== document.documentElement; d++) {
                                var anc = cur.parentElement || (cur.getRootNode && cur.getRootNode());
                                if (!anc) break;
                                var kids = anc.children || [];
                                for (var i = 0; i < kids.length; i++) {
                                    var sib = kids[i];
                                    if (sib === cur) continue;
                                    var sr = sib.getBoundingClientRect();
                                    if (sr.width >= vw * 0.55 && sr.height >= 20 && sr.height <= 120 &&
                                        sr.top >= 36 && sr.bottom >= rowRect.top - 22 && sr.bottom <= rowRect.top + 14
                                    ) {
                                        if (matchesTabBarSignature(sib, prefix)) return true;
                                    }
                                }
                                cur = anc.host ? anc.host : (anc !== cur ? anc : null);
                            }

                            // Strategy B: Hit-test 18px above the toolbar (directly inside the active Editor Tab Bar)
                            var probeY = rowRect.top - 18;
                            if (probeY >= 44) {
                                var xs = [Math.round(vw * 0.28), Math.round(vw * 0.52), Math.round(vw * 0.72)];
                                for (var xi = 0; xi < xs.length; xi++) {
                                    var hit = deepElementFromPoint(xs[xi], probeY);
                                    var p = hit;
                                    for (var pd = 0; pd < 6 && p && p !== document.body; pd++) {
                                        if (p === rowEl || (p.contains && p.contains(rowEl))) break;
                                        var pr = p.getBoundingClientRect();
                                        if (pr.width >= vw * 0.55 && pr.height >= 24 && pr.height <= 90 &&
                                            pr.top >= 36 && pr.bottom >= rowRect.top - 22 && pr.bottom <= rowRect.top + 14
                                        ) {
                                            if (matchesTabBarSignature(p, prefix)) return true;
                                        }
                                        p = parentOrHost(p);
                                    }
                                }
                            }
                        } catch (e) {}
                        return false;
                    }

                    function stylePathSubtreeInline(node, depth) {
                        if (!node || node.nodeType !== 1 || depth > 6) return;
                        var tag = (node.tagName || '').toUpperCase();
                        if (tag === 'SVG' || tag === 'PATH' || tag === 'IMG' || tag === 'PICTURE' || tag === 'CANVAS') {
                            setImp(node, 'flex-shrink', '0');
                            return;
                        }
                        var cs = window.getComputedStyle(node);
                        var disp = (cs && cs.display) || '';
                        if (disp.indexOf('flex') !== -1) {
                            setImp(node, 'flex-wrap', 'wrap');
                            setImp(node, 'justify-content', 'flex-start');
                            setImp(node, 'align-items', 'center');
                            setImp(node, 'row-gap', '2px');
                        }
                        setImp(node, 'max-width', '100%');
                        setImp(node, 'min-width', '0');
                        setImp(node, 'height', 'auto');
                        setImp(node, 'max-height', 'none');
                        setImp(node, 'overflow', 'visible');
                        setImp(node, 'white-space', 'normal');
                        setImp(node, 'word-break', 'normal');
                        setImp(node, 'overflow-wrap', 'anywhere');
                        setImp(node, 'text-overflow', 'clip');
                        setImp(node, 'direction', 'ltr');
                        setImp(node, 'text-align', 'left');
                        setImp(node, '-webkit-mask-image', 'none');
                        setImp(node, 'mask-image', 'none');
                        if (node.scrollLeft > 0) {
                            node.scrollLeft = 0;
                        }
                        var kids = node.children || [];
                        for (var i = 0; i < kids.length && i < 36; i++) {
                            stylePathSubtreeInline(kids[i], depth + 1);
                        }
                    }

                    function isPreviewOrRawButton(btn) {
                        var t = (btn.textContent || '').trim();
                        return /^preview$/i.test(t) || /^raw$/i.test(t);
                    }

                    function styleSingleIconButton(b, sizePx) {
                        if (!b || isPreviewOrRawButton(b)) return;
                        var txt = (b.textContent || '').trim();
                        var hasIconFont = Boolean(b.querySelector && b.querySelector('mat-icon, .material-icons, [class*="material-symbols"], [class*="google-symbols"]'));
                        if (txt.length > 2 && !hasIconFont) return;
                        var br = b.getBoundingClientRect();
                        if (br.width < 10 || br.width > 58 || br.height < 10 || br.height > 50) return;
                        var sz = sizePx + 'px';
                        setImp(b, 'width', sz);
                        setImp(b, 'height', sz);
                        setImp(b, 'min-width', sz);
                        setImp(b, 'min-height', sz);
                        setImp(b, 'padding', '0');
                        setImp(b, 'border-radius', '8px');
                        setImp(b, 'display', 'inline-flex');
                        setImp(b, 'align-items', 'center');
                        setImp(b, 'justify-content', 'center');
                        setImp(b, 'flex-shrink', '0');
                        var svg = b.querySelector && b.querySelector('svg');
                        if (svg) {
                            setImp(svg, 'width', '18px');
                            setImp(svg, 'height', '18px');
                            setImp(svg, 'flex-shrink', '0');
                        }
                    }

                    function styleToolbarActionButtons(container, sizePx) {
                        var btns = queryButtonsDeepForPolish(container);
                        for (var i = 0; i < btns.length; i++) {
                            styleSingleIconButton(btns[i], sizePx);
                        }
                    }

                    function containsPreviewRaw(el) {
                        var tag = (el.tagName || '').toUpperCase();
                        if ((tag === 'BUTTON' || el.getAttribute('role') === 'button') && isPreviewOrRawButton(el)) {
                            return true;
                        }
                        var btns = queryButtonsDeepForPolish(el);
                        for (var i = 0; i < btns.length; i++) {
                            if (isPreviewOrRawButton(btns[i])) return true;
                        }
                        return false;
                    }

                    function alignActionChildrenRow(items, iconSizePx, gapPx) {
                        var pushedRight = false;
                        for (var a = 0; a < items.length; a++) {
                            var item = items[a];
                            item.setAttribute('data-ag-file-actions', '1');
                            setImp(item, 'flex', '0 0 auto');
                            setImp(item, 'width', 'auto');
                            setImp(item, 'max-width', '100%');
                            setImp(item, 'margin-right', '0');

                            if (containsPreviewRaw(item)) {
                                setImp(item, 'margin-left', '0');
                            } else {
                                if (!pushedRight) {
                                    setImp(item, 'margin-left', 'auto');
                                    pushedRight = true;
                                } else {
                                    setImp(item, 'margin-left', '0');
                                }
                                if (item.children && item.children.length >= 2) {
                                    var cs = window.getComputedStyle(item);
                                    if (cs && cs.display && cs.display.indexOf('flex') !== -1) {
                                        setImp(item, 'display', 'inline-flex');
                                        setImp(item, 'align-items', 'center');
                                        setImp(item, 'gap', gapPx + 'px');
                                    }
                                }
                            }

                            var itemTag = (item.tagName || '').toUpperCase();
                            if (itemTag === 'BUTTON' || item.getAttribute('role') === 'button') {
                                styleSingleIconButton(item, iconSizePx);
                            } else {
                                styleToolbarActionButtons(item, iconSizePx);
                            }
                        }
                    }

                    function markFilePreviewToolbar(row, pathEl) {
                        row.setAttribute('data-ag-file-toolbar', '1');
                        setImp(row, 'display', 'flex');
                        setImp(row, 'flex-direction', 'row');
                        setImp(row, 'flex-wrap', 'wrap');
                        setImp(row, 'align-items', 'center');
                        setImp(row, 'justify-content', 'flex-start');
                        setImp(row, 'width', '100%');
                        setImp(row, 'box-sizing', 'border-box');
                        setImp(row, 'column-gap', '6px');
                        setImp(row, 'row-gap', '6px');
                        setImp(row, 'height', 'auto');
                        setImp(row, 'min-height', '0');
                        setImp(row, 'max-height', 'none');
                        setImp(row, 'padding-top', '6px');
                        setImp(row, 'padding-bottom', '6px');
                        setImp(row, 'overflow', 'visible');

                        // Unlock up to 3 single-child fixed-height wrappers so the 2nd row is never clipped
                        var anc = parentOrHost(row);
                        for (var ad = 0; ad < 3 && anc && anc !== document.body && anc !== document.documentElement; ad++) {
                            var ar = anc.getBoundingClientRect();
                            var alreadyWrap = anc.getAttribute && anc.getAttribute('data-ag-file-toolbar-wrap') === '1';
                            if ((alreadyWrap || (ar.height > 20 && ar.height <= 64)) && getVisibleDirectChildren(anc).length === 1) {
                                anc.setAttribute('data-ag-file-toolbar-wrap', '1');
                                setImp(anc, 'height', 'auto');
                                setImp(anc, 'min-height', '0');
                                setImp(anc, 'max-height', 'none');
                                setImp(anc, 'width', '100%');
                                setImp(anc, 'overflow', 'visible');
                            } else {
                                break;
                            }
                            anc = parentOrHost(anc);
                        }

                        // Row 1: Path takes 100% width and auto-wraps cleanly
                        pathEl.setAttribute('data-ag-file-path', '1');
                        setImp(pathEl, 'flex', '1 0 100%');
                        setImp(pathEl, 'width', '100%');
                        setImp(pathEl, 'line-height', '1.38');
                        setImp(pathEl, 'padding-right', '4px');
                        stylePathSubtreeInline(pathEl, 0);

                        // Row 2: Keep [Preview | Raw] flush left (if present) and push enlarged action buttons flush right!
                        var kids = getVisibleDirectChildren(row);
                        var actionItems = [];
                        for (var k = 0; k < kids.length; k++) {
                            if (kids[k] !== pathEl) {
                                actionItems.push(kids[k]);
                            }
                        }
                        if (actionItems.length === 0) return;

                        var rowHasPreviewRaw = containsPreviewRaw(row);
                        var iconSizePx = rowHasPreviewRaw ? 32 : 34;
                        var gapPx = rowHasPreviewRaw ? 5 : 6;
                        setImp(row, 'column-gap', gapPx + 'px');

                        if (actionItems.length === 1) {
                            // Single right-controls wrapper (visKids = [pathEl, rightControlsWrapper]):
                            // Stretch wrapper across 100% of Row 2 so its internal items can split left (Preview|Raw) vs flush-right (icons)!
                            var onlyWrap = actionItems[0];
                            onlyWrap.setAttribute('data-ag-file-actions', '1');
                            setImp(onlyWrap, 'flex', '1 0 100%');
                            setImp(onlyWrap, 'width', '100%');
                            setImp(onlyWrap, 'max-width', '100%');
                            setImp(onlyWrap, 'margin-left', '0');
                            setImp(onlyWrap, 'margin-right', '0');
                            setImp(onlyWrap, 'display', 'flex');
                            setImp(onlyWrap, 'flex-direction', 'row');
                            setImp(onlyWrap, 'flex-wrap', 'nowrap');
                            setImp(onlyWrap, 'align-items', 'center');
                            setImp(onlyWrap, 'justify-content', rowHasPreviewRaw ? 'space-between' : 'flex-end');
                            setImp(onlyWrap, 'gap', gapPx + 'px');
                            setImp(onlyWrap, 'box-sizing', 'border-box');

                            var subKids = getVisibleDirectChildren(onlyWrap);
                            if (subKids.length >= 1) {
                                alignActionChildrenRow(subKids, iconSizePx, gapPx);
                            } else {
                                styleToolbarActionButtons(onlyWrap, iconSizePx);
                            }
                        } else {
                            alignActionChildrenRow(actionItems, iconSizePx, gapPx);
                        }
                    }

                    function countRightSideControls(kids) {
                        var btnCount = 0;
                        var svgCount = 0;
                        for (var i = 1; i < kids.length; i++) {
                            var el = kids[i];
                            var tag = (el.tagName || '').toUpperCase();
                            if (tag === 'BUTTON' || el.getAttribute('role') === 'button' || tag === 'A') {
                                btnCount++;
                            } else {
                                btnCount += queryButtonsDeepForPolish(el).length;
                            }
                            svgCount += queryAllDeepForPolish(el, 'svg').length;
                        }
                        return Math.max(btnCount, svgCount);
                    }

                    function enhanceFilePreviewToolbar(vw) {
                        try {
                            var allBtns = queryButtonsDeepForPolish(document.documentElement || document);
                            var handledRows = [];

                            // Pass 1: Proven fast-path for Markdown / Rich file previews containing [Preview | Raw]
                            for (var i = 0; i < allBtns.length; i++) {
                                var b = allBtns[i];
                                var bt = (b.textContent || '').trim();
                                if (!/^preview$/i.test(bt)) continue;
                                var br = b.getBoundingClientRect();
                                if (br.width < 20 || br.height < 12 || br.top < 58) continue;

                                var cur = parentOrHost(b);
                                for (var d = 0; d < 6 && cur && cur !== document.body && cur !== document.documentElement; d++) {
                                    var tag = (cur.tagName || '').toUpperCase();
                                    if (tag === 'HEADER' || tag === 'NAV') break;
                                    var cr = cur.getBoundingClientRect();
                                    var maxH = cur.getAttribute('data-ag-file-toolbar') === '1' ? 280 : 88;
                                    if (cr.top >= 58 && cr.width >= vw * 0.65 && cr.height >= 20 && cr.height <= maxH) {
                                        var hasRaw = false;
                                        var rowBtns = queryButtonsDeepForPolish(cur);
                                        for (var rb = 0; rb < rowBtns.length; rb++) {
                                            if (/^raw$/i.test((rowBtns[rb].textContent || '').trim())) {
                                                hasRaw = true;
                                                break;
                                            }
                                        }
                                        if (hasRaw) {
                                            var visKids = getVisibleDirectChildren(cur);
                                            if (visKids.length >= 2) {
                                                var previewIdx = -1;
                                                for (var vk = 0; vk < visKids.length; vk++) {
                                                    if (visKids[vk] === b || (visKids[vk].contains && visKids[vk].contains(b))) {
                                                        previewIdx = vk;
                                                        break;
                                                    }
                                                }
                                                if (previewIdx > 0 && isValidFilePathSlot(visKids[0])) {
                                                    handledRows.push(cur);
                                                    markFilePreviewToolbar(cur, visKids[0]);
                                                    break;
                                                }
                                            }
                                        }
                                    }
                                    cur = parentOrHost(cur);
                                }
                            }

                            // Pass 2: Universal Editor-Tab-Correlated matcher for ALL file types (.kt, .json, .apk, .py, LICENSE, etc.)
                            var candidates = queryAllDeepForPolish(document.documentElement || document, 'button, [role="button"], a, svg');
                            var seenRows = [];
                            for (var j = 0; j < candidates.length; j++) {
                                var cand = candidates[j];
                                if (cand.closest && cand.closest('header, nav, pre, code, textarea, [role="menu"], [role="listbox"], [data-ag-ps-dialog="1"]')) {
                                    continue;
                                }
                                var r2 = cand.getBoundingClientRect();
                                if (r2.width < 10 || r2.width > 110 || r2.height < 10 || r2.height > 52) continue;
                                if (r2.top < 58 || r2.left < vw * 0.42) continue;

                                var p = parentOrHost(cand);
                                for (var pd = 0; pd < 6 && p && p !== document.body && p !== document.documentElement; pd++) {
                                    var pTag = (p.tagName || '').toUpperCase();
                                    if (pTag === 'HEADER' || pTag === 'NAV' || pTag === 'PRE' || pTag === 'CODE') break;
                                    if (seenRows.indexOf(p) !== -1 || handledRows.indexOf(p) !== -1) {
                                        p = parentOrHost(p);
                                        continue;
                                    }
                                    var pr = p.getBoundingClientRect();
                                    var already = p.getAttribute && p.getAttribute('data-ag-file-toolbar') === '1';
                                    if (pr.top >= 58 && pr.width >= vw * 0.65 && pr.height >= 20 && pr.height <= (already ? 280 : 68)) {
                                        seenRows.push(p);
                                        if (p.querySelector && p.querySelector('textarea, input, [contenteditable="true"], [data-ag-touch^="header-"]')) {
                                            p = parentOrHost(p);
                                            continue;
                                        }
                                        var kids2 = getVisibleDirectChildren(p);
                                        if (kids2.length >= 2 && isValidFilePathSlot(kids2[0]) && countRightSideControls(kids2) >= 2) {
                                            if (already || hasMatchingTabBarAbove(p, kids2[0], vw)) {
                                                handledRows.push(p);
                                                markFilePreviewToolbar(p, kids2[0]);
                                                break;
                                            }
                                        }
                                    }
                                    p = parentOrHost(p);
                                }
                            }
                        } catch (e) {}
                    }

                    function showRemoteHostDeleteConfirm(hostLabel, onConfirm) {
                        var existing = document.getElementById('ag-rc-del-confirm-backdrop');
                        if (existing && existing.parentNode) {
                            existing.parentNode.removeChild(existing);
                        }

                        var backdrop = document.createElement('div');
                        backdrop.id = 'ag-rc-del-confirm-backdrop';
                        backdrop.setAttribute('role', 'dialog');
                        backdrop.setAttribute('aria-modal', 'true');
                        backdrop.style.cssText =
                            'position:fixed;inset:0;z-index:99999;display:flex;align-items:center;justify-content:center;' +
                            'padding:24px;background:rgba(0,0,0,0.58);backdrop-filter:blur(3px);-webkit-backdrop-filter:blur(3px);';

                        var card = document.createElement('div');
                        card.style.cssText =
                            'width:100%;max-width:320px;border-radius:20px;padding:20px 20px 16px;' +
                            'background:#1E2026;border:1px solid rgba(255,255,255,0.10);' +
                            'box-shadow:0 16px 40px rgba(0,0,0,0.45);color:#F1F3F5;font-family:system-ui,-apple-system,sans-serif;';

                        var title = document.createElement('div');
                        title.textContent = '移除远程主机？';
                        title.style.cssText = 'font-size:17px;font-weight:600;margin-bottom:8px;letter-spacing:-0.2px;';

                        var desc = document.createElement('div');
                        desc.textContent = hostLabel
                            ? ('确定要从 Remote Control 列表中移除「' + hostLabel + '」吗？')
                            : '确定要从 Remote Control 列表中移除该远程主机吗？';
                        desc.style.cssText = 'font-size:13.5px;line-height:1.5;color:#9AA0A6;margin-bottom:18px;';

                        var btnRow = document.createElement('div');
                        btnRow.style.cssText = 'display:flex;gap:10px;justify-content:flex-end;';

                        var cancelBtn = document.createElement('button');
                        cancelBtn.type = 'button';
                        cancelBtn.textContent = '取消';
                        cancelBtn.style.cssText =
                            'flex:1;height:40px;border-radius:999px;border:1px solid rgba(255,255,255,0.14);' +
                            'background:#282B33;color:#E8EAED;font-size:14px;font-weight:500;cursor:pointer;';

                        var confirmBtn = document.createElement('button');
                        confirmBtn.type = 'button';
                        confirmBtn.textContent = '确认移除';
                        confirmBtn.style.cssText =
                            'flex:1;height:40px;border-radius:999px;border:1px solid rgba(242,139,130,0.35);' +
                            'background:rgba(242,139,130,0.18);color:#F28B82;font-size:14px;font-weight:600;cursor:pointer;';

                        function closeDialog() {
                            if (backdrop.parentNode) {
                                backdrop.parentNode.removeChild(backdrop);
                            }
                        }

                        backdrop.addEventListener('click', function(e) {
                            if (e.target === backdrop) closeDialog();
                        });
                        cancelBtn.addEventListener('click', function(e) {
                            e.stopPropagation();
                            closeDialog();
                        });
                        confirmBtn.addEventListener('click', function(e) {
                            e.stopPropagation();
                            closeDialog();
                            onConfirm();
                        });

                        btnRow.appendChild(cancelBtn);
                        btnRow.appendChild(confirmBtn);
                        card.appendChild(title);
                        card.appendChild(desc);
                        card.appendChild(btnRow);
                        backdrop.appendChild(card);
                        (document.body || document.documentElement).appendChild(backdrop);
                    }

                    /**
                     * Remote Control host selection page polish:
                     * Separates the top-right Refresh button from each host card's Delete (trash) button,
                     * styles each host row as a clean padded card, and guards Delete with a Trusted-Types-safe
                     * Material 3 confirmation dialog (since WebView's default window.confirm returns false silently).
                     */
                    function enhanceRemoteControlHostList(vw) {
                        try {
                            var headings = queryAllDeepForPolish(document.documentElement || document, 'h1, h2, h3, div, span');
                            var titleEl = null;
                            for (var i = 0; i < headings.length; i++) {
                                var h = headings[i];
                                if ((h.textContent || '').trim() !== 'Remote Control') continue;
                                if (h.children && h.children.length > 1) continue;
                                if (h.closest && h.closest('button, a, [role="button"], nav, aside, [role="menuitem"]')) continue;
                                var hr = h.getBoundingClientRect();
                                if (hr.width >= 70 && hr.height >= 16 && hr.height <= 56 && hr.top >= 48 && hr.top <= 240) {
                                    titleEl = h;
                                    break;
                                }
                            }
                            if (!titleEl) return;

                            var headerRow = parentOrHost(titleEl);
                            var pageContainer = null;
                            for (var d = 0; d < 5 && headerRow && headerRow !== document.body; d++) {
                                var hBtns = queryButtonsDeepForPolish(headerRow);
                                var hRect = headerRow.getBoundingClientRect();
                                if (hBtns.length >= 1 && hBtns.length <= 3 && hRect.width >= vw * 0.55 && hRect.height <= 84) {
                                    pageContainer = parentOrHost(headerRow);
                                    setImp(headerRow, 'margin-bottom', '20px');
                                    setImp(headerRow, 'padding-bottom', '14px');
                                    setImp(headerRow, 'border-bottom', '1px solid rgba(128, 134, 139, 0.18)');
                                    setImp(headerRow, 'align-items', 'center');

                                    var refreshBtn = hBtns[hBtns.length - 1];
                                    setImp(refreshBtn, 'width', '40px');
                                    setImp(refreshBtn, 'height', '40px');
                                    setImp(refreshBtn, 'min-width', '40px');
                                    setImp(refreshBtn, 'min-height', '40px');
                                    setImp(refreshBtn, 'border-radius', '999px');
                                    setImp(refreshBtn, 'background', 'rgba(138, 180, 248, 0.14)');
                                    setImp(refreshBtn, 'border', '1px solid rgba(138, 180, 248, 0.28)');
                                    setImp(refreshBtn, 'display', 'inline-flex');
                                    setImp(refreshBtn, 'align-items', 'center');
                                    setImp(refreshBtn, 'justify-content', 'center');
                                    var rSvg = refreshBtn.querySelector && refreshBtn.querySelector('svg');
                                    if (rSvg) {
                                        setImp(rSvg, 'width', '19px');
                                        setImp(rSvg, 'height', '19px');
                                    }
                                    break;
                                }
                                headerRow = parentOrHost(headerRow);
                            }

                            if (!pageContainer) return;

                            var hostBtns = queryButtonsDeepForPolish(pageContainer);
                            for (var j = 0; j < hostBtns.length; j++) {
                                var btn = hostBtns[j];
                                if (headerRow && headerRow.contains && headerRow.contains(btn)) continue;
                                var br = btn.getBoundingClientRect();
                                if (br.width <= 8 || br.width > 56 || br.height <= 8 || br.height > 56) continue;
                                if (br.left < vw * 0.58) continue;

                                var hostRow = parentOrHost(btn);
                                for (var hd = 0; hd < 5 && hostRow && hostRow !== pageContainer && hostRow !== document.body; hd++) {
                                    var rr = hostRow.getBoundingClientRect();
                                    if (rr.width >= vw * 0.55 && rr.height >= 36 && rr.height <= 130) {
                                        setImp(hostRow, 'padding', '14px 14px 14px 16px');
                                        setImp(hostRow, 'margin-top', '12px');
                                        setImp(hostRow, 'margin-bottom', '12px');
                                        setImp(hostRow, 'border-radius', '16px');
                                        setImp(hostRow, 'background', 'rgba(128, 134, 139, 0.09)');
                                        setImp(hostRow, 'border', '1px solid rgba(128, 134, 139, 0.18)');
                                        setImp(hostRow, 'align-items', 'center');
                                        break;
                                    }
                                    hostRow = parentOrHost(hostRow);
                                }

                                setImp(btn, 'width', '38px');
                                setImp(btn, 'height', '38px');
                                setImp(btn, 'min-width', '38px');
                                setImp(btn, 'min-height', '38px');
                                setImp(btn, 'margin-left', '16px');
                                setImp(btn, 'border-radius', '10px');
                                setImp(btn, 'background', 'rgba(242, 139, 130, 0.11)');
                                setImp(btn, 'border', '1px solid rgba(242, 139, 130, 0.25)');
                                setImp(btn, 'color', '#F28B82');
                                setImp(btn, 'display', 'inline-flex');
                                setImp(btn, 'align-items', 'center');
                                setImp(btn, 'justify-content', 'center');
                                setImp(btn, 'flex-shrink', '0');

                                if (btn.getAttribute('data-ag-rc-del-guard') !== '1') {
                                    btn.setAttribute('data-ag-rc-del-guard', '1');
                                    btn.addEventListener('click', function(ev) {
                                        var targetBtn = ev.currentTarget;
                                        if (targetBtn.__agAllowDeleteOnce) {
                                            targetBtn.__agAllowDeleteOnce = false;
                                            return;
                                        }
                                        ev.preventDefault();
                                        ev.stopImmediatePropagation();
                                        ev.stopPropagation();

                                        var rowNode = parentOrHost(targetBtn);
                                        var hostLabel = '';
                                        for (var k = 0; k < 4 && rowNode && rowNode !== document.body; k++) {
                                            var raw = getDeepText(rowNode).split(/\s+/)[0] || '';
                                            if (raw && raw.length <= 60 && raw.toLowerCase() !== 'remote') {
                                                hostLabel = raw;
                                                break;
                                            }
                                            rowNode = parentOrHost(rowNode);
                                        }
                                        showRemoteHostDeleteConfirm(hostLabel, function() {
                                            targetBtn.__agAllowDeleteOnce = true;
                                            targetBtn.click();
                                        });
                                        return false;
                                    }, true);
                                }
                            }
                        } catch (e) {}
                    }

                    function getCleanProjectLabelText(root) {
                        var out = [];
                        var iconRe = /(material-icons|material-symbols|google-symbols|mat-icon|lucide|codicon)/i;
                        var srRe = /\b(sr-only|visually-hidden|cdk-visually-hidden|screen-reader)\b/i;
                        function walk(n) {
                            if (!n) return;
                            try {
                                if (n.nodeType === 3) {
                                    var t = (n.nodeValue || '').trim();
                                    if (t) out.push(t);
                                    return;
                                }
                                if (n.nodeType !== 1) return;
                                var tag = (n.tagName || '').toUpperCase();
                                if (tag === 'SCRIPT' || tag === 'STYLE' || tag === 'SVG' || tag === 'MAT-ICON') return;
                                var cls = typeof n.className === 'string' ? n.className : '';
                                if (iconRe.test(cls) || srRe.test(cls)) return;
                                var cs = window.getComputedStyle(n);
                                if (!cs || cs.display === 'none' || cs.visibility === 'hidden' || parseFloat(cs.opacity || '1') < 0.05) return;
                                if (cs.clip === 'rect(0px, 0px, 0px, 0px)') return;
                                if (cs.fontFamily && /(material|symbols|icons)/i.test(cs.fontFamily)) return;
                                if (n.shadowRoot) {
                                    observePolishShadowRoot(n.shadowRoot);
                                    walk(n.shadowRoot);
                                }
                                var kids = n.childNodes || [];
                                for (var i = 0; i < kids.length; i++) walk(kids[i]);
                            } catch (e) {}
                        }
                        walk(root);
                        return out.join(' ').replace(/\s+/g, ' ').trim();
                    }

                    function deepContainsNode(anc, node) {
                        var cur = node;
                        var guard = 0;
                        while (cur && guard < 40) {
                            if (cur === anc) return true;
                            cur = parentOrHost(cur);
                            guard++;
                        }
                        return false;
                    }

                    function findLowestCommonAnc(a, b) {
                        var chain = [];
                        var curA = a;
                        var gA = 0;
                        while (curA && curA !== document.body && curA !== document.documentElement && gA < 30) {
                            chain.push(curA);
                            curA = parentOrHost(curA);
                            gA++;
                        }
                        var curB = b;
                        var gB = 0;
                        while (curB && curB !== document.body && curB !== document.documentElement && gB < 30) {
                            if (chain.indexOf(curB) !== -1) return curB;
                            curB = parentOrHost(curB);
                            gB++;
                        }
                        return null;
                    }

                    function isAnyNativeMenuVisible() {
                        try {
                            var menus = queryAllDeepForPolish(document.documentElement || document, '[role="menu"], [role="listbox"], [data-radix-popper-content-wrapper], [data-floating-ui-portal]');
                            for (var i = 0; i < menus.length; i++) {
                                var m = menus[i];
                                if (m.id === 'ag-rc-del-confirm-backdrop' || m.id === 'ag-proj-nomenu-backdrop') continue;
                                var mr = m.getBoundingClientRect();
                                if (mr.width <= 20 || mr.height <= 20) continue;
                                var cs = window.getComputedStyle(m);
                                if (cs && cs.display !== 'none' && cs.visibility !== 'hidden' && parseFloat(cs.opacity || '1') >= 0.05) {
                                    return true;
                                }
                            }
                        } catch (e) {}
                        return false;
                    }

                    function showRemoteWorkspaceNoMenuDialog(projectName) {
                        var existing = document.getElementById('ag-proj-nomenu-backdrop');
                        if (existing && existing.parentNode) {
                            existing.parentNode.removeChild(existing);
                        }
                        var isLight = false;
                        try {
                            var bg = window.getComputedStyle(document.body || document.documentElement).backgroundColor || '';
                            var m = bg.match(/rgba?\((\d+),\s*(\d+),\s*(\d+)/);
                            if (m) {
                                var lum = 0.299 * parseInt(m[1], 10) + 0.587 * parseInt(m[2], 10) + 0.114 * parseInt(m[3], 10);
                                isLight = lum > 140;
                            }
                        } catch (e) {}

                        var backdrop = document.createElement('div');
                        backdrop.id = 'ag-proj-nomenu-backdrop';
                        backdrop.setAttribute('role', 'dialog');
                        backdrop.setAttribute('aria-modal', 'true');
                        backdrop.style.cssText =
                            'position:fixed;inset:0;z-index:99999;display:flex;align-items:center;justify-content:center;' +
                            'padding:24px;background:rgba(0,0,0,0.52);backdrop-filter:blur(3px);-webkit-backdrop-filter:blur(3px);';

                        var card = document.createElement('div');
                        card.style.cssText = isLight
                            ? 'width:100%;max-width:332px;border-radius:20px;padding:20px 20px 16px;background:#FFFFFF;border:1px solid rgba(0,0,0,0.08);box-shadow:0 16px 40px rgba(0,0,0,0.18);color:#1F1F1F;font-family:system-ui,-apple-system,sans-serif;'
                            : 'width:100%;max-width:332px;border-radius:20px;padding:20px 20px 16px;background:#1E2026;border:1px solid rgba(255,255,255,0.10);box-shadow:0 16px 40px rgba(0,0,0,0.45);color:#F1F3F5;font-family:system-ui,-apple-system,sans-serif;';

                        var title = document.createElement('div');
                        title.textContent = '无法在前端移除本地工作区';
                        title.style.cssText = 'font-size:16.5px;font-weight:600;margin-bottom:8px;letter-spacing:-0.2px;';

                        var desc = document.createElement('div');
                        var namePart = projectName ? ('「' + projectName + '」') : '该工作区';
                        desc.textContent =
                            '官方网页端仅对云端项目（☁️）提供「Project Settings / Delete Project」右键菜单；' + namePart +
                            ' 这类 📁 本地工作区目录由远程主机本地配置维护，网页端当前未开放前端移除按钮。\n\n' +
                            '如需隐藏，请在远程主机上移除对应本地项目记录后点顶部刷新（↻）。';
                        desc.style.cssText = isLight
                            ? 'font-size:13.5px;line-height:1.55;color:#5F6368;margin-bottom:18px;white-space:pre-line;'
                            : 'font-size:13.5px;line-height:1.55;color:#9AA0A6;margin-bottom:18px;white-space:pre-line;';

                        var btnRow = document.createElement('div');
                        btnRow.style.cssText = 'display:flex;gap:10px;justify-content:flex-end;';

                        function closeDialog() {
                            if (backdrop.parentNode) {
                                backdrop.parentNode.removeChild(backdrop);
                            }
                        }

                        if (projectName) {
                            var copyBtn = document.createElement('button');
                            copyBtn.type = 'button';
                            copyBtn.textContent = '复制名称';
                            copyBtn.style.cssText = isLight
                                ? 'flex:1;height:40px;border-radius:999px;border:1px solid rgba(0,0,0,0.14);background:#F1F3F4;color:#1F1F1F;font-size:14px;font-weight:500;cursor:pointer;'
                                : 'flex:1;height:40px;border-radius:999px;border:1px solid rgba(255,255,255,0.14);background:#282B33;color:#E8EAED;font-size:14px;font-weight:500;cursor:pointer;';
                            copyBtn.addEventListener('click', function(e) {
                                e.stopPropagation();
                                try {
                                    if (navigator.clipboard && navigator.clipboard.writeText) {
                                        navigator.clipboard.writeText(projectName);
                                    }
                                } catch (e0) {}
                                copyBtn.textContent = '已复制';
                                setTimeout(closeDialog, 500);
                            });
                            btnRow.appendChild(copyBtn);
                        }

                        var okBtn = document.createElement('button');
                        okBtn.type = 'button';
                        okBtn.textContent = '知道了';
                        okBtn.style.cssText = isLight
                            ? 'flex:1;height:40px;border-radius:999px;border:1px solid rgba(26,115,232,0.28);background:rgba(26,115,232,0.12);color:#1A73E8;font-size:14px;font-weight:600;cursor:pointer;'
                            : 'flex:1;height:40px;border-radius:999px;border:1px solid rgba(138,180,248,0.32);background:rgba(138,180,248,0.16);color:#8AB4F8;font-size:14px;font-weight:600;cursor:pointer;';
                        okBtn.addEventListener('click', function(e) {
                            e.stopPropagation();
                            closeDialog();
                        });

                        backdrop.addEventListener('click', function(e) {
                            if (e.target === backdrop) closeDialog();
                        });

                        btnRow.appendChild(okBtn);
                        card.appendChild(title);
                        card.appendChild(desc);
                        card.appendChild(btnRow);
                        backdrop.appendChild(card);
                        (document.body || document.documentElement).appendChild(backdrop);
                    }

                    function enhanceProjectRowMenus(vw) {
                        try {
                            if (document.documentElement && document.documentElement.classList.contains('ag-ps-active')) return;
                            var vh = (document.documentElement && document.documentElement.clientHeight) || window.innerHeight || 800;

                            // 1. Locate "Projects" lower bound and optional "Conversations" / Composer upper bounds
                            var projectsBottom = null;
                            var convCandidates = [];
                            var labels = queryAllDeepForPolish(document.documentElement || document, 'button, summary, a, span, div, h1, h2, h3, h4, h5, h6, p, label');
                            for (var li = 0; li < labels.length; li++) {
                                var lbl = labels[li];
                                if (lbl.childElementCount > 4) continue;
                                if (lbl.closest && lbl.closest('header, [role="dialog"], [role="menu"], [role="listbox"], [data-ag-ps-dialog="1"]')) continue;
                                var lt = getCleanProjectLabelText(lbl).replace(/[\s▾⌄∨^<>›‹]+$/g, '').trim();
                                if (!lt || lt.length > 28) continue;
                                var isProjHdr = /^projects$/i.test(lt);
                                var isConvHdr = /^(recent\s+)?conversations$/i.test(lt);
                                if (!isProjHdr && !isConvHdr) continue;
                                var lr = lbl.getBoundingClientRect();
                                if (lr.width < 28 || lr.height < 12 || lr.height > 52 || lr.top < 0 || lr.top > vh - 72 || lr.left > vw * 0.45) continue;
                                if (isProjHdr && (projectsBottom === null || lr.bottom < projectsBottom)) {
                                    projectsBottom = lr.bottom;
                                } else if (isConvHdr) {
                                    convCandidates.push(lr.top);
                                }
                            }
                            if (projectsBottom === null) return;

                            var convTop = null;
                            for (var ci = 0; ci < convCandidates.length; ci++) {
                                if (convCandidates[ci] > projectsBottom && (convTop === null || convCandidates[ci] < convTop)) {
                                    convTop = convCandidates[ci];
                                }
                            }

                            var composerTop = null;
                            var inputs = queryAllDeepForPolish(document.documentElement || document, 'textarea, [contenteditable="true"]');
                            for (var ii = 0; ii < inputs.length; ii++) {
                                var inp = inputs[ii];
                                if (inp.closest && inp.closest('[role="dialog"], [role="menu"], [data-ag-aq-card="1"], [data-ag-ps-dialog="1"]')) continue;
                                var ir = inp.getBoundingClientRect();
                                if (ir.width < 80 || ir.height < 12 || ir.top < vh - 260) continue;
                                var cWalk = parentOrHost(inp);
                                for (var cd = 0; cd < 5 && cWalk && cWalk !== document.body && cWalk !== document.documentElement; cd++) {
                                    var cwr = cWalk.getBoundingClientRect();
                                    if (cwr.width >= vw * 0.65 && cwr.height >= 44 && cwr.height <= 240 && cwr.top >= vh - 260) {
                                        if (composerTop === null || cwr.top < composerTop) composerTop = cwr.top;
                                    }
                                    cWalk = parentOrHost(cWalk);
                                }
                            }

                            var yMin = projectsBottom + 2;
                            var yMax = convTop !== null ? (convTop - 4) : (composerTop !== null ? (composerTop - 4) : (vh - 56));
                            if (yMax <= yMin + 10) return;

                            // 2. Collect geometric left icons (📁/☁️) and right icons (+) within [yMin, yMax]
                            function isInsideExcludedZone(el) {
                                if (el.closest && el.closest(
                                    '[data-ag-proj-more="1"], [data-ag-proj-native-more="1"], header, [role="menu"], [role="listbox"], ' +
                                    '[role="dialog"], [data-ag-ps-dialog="1"], [data-ag-aq-card="1"], [data-ag-remote-card="1"], [data-ag-touch^="composer"]'
                                )) {
                                    return true;
                                }
                                var cur = el;
                                for (var d = 0; d < 6 && cur && cur !== document.body && cur !== document.documentElement; d++) {
                                    if (cur.getAttribute && (cur.getAttribute('data-ag-proj-more') === '1' || cur.getAttribute('data-ag-proj-native-more') === '1')) {
                                        return true;
                                    }
                                    var r = cur.getBoundingClientRect();
                                    if (r.height <= 240 && r.width >= vw * 0.55 && cur.querySelector && cur.querySelector('textarea, [contenteditable="true"]')) {
                                        return true;
                                    }
                                    cur = parentOrHost(cur);
                                }
                                return false;
                            }

                            var iconNodes = queryAllDeepForPolish(
                                document.documentElement || document,
                                'svg, mat-icon, .material-icons, [class*="material-symbols"], [class*="google-symbols"], [class*="codicon"]'
                            );
                            var leftIcons = [];
                            var rightIcons = [];

                            for (var ni = 0; ni < iconNodes.length; ni++) {
                                var node = iconNodes[ni];
                                if (isInsideExcludedZone(node)) continue;
                                // Skip nested icon element if a parent icon element is also in iconNodes
                                var pCheck = parentOrHost(node);
                                var isNestedIcon = false;
                                if (pCheck && iconNodes.indexOf(pCheck) !== -1) isNestedIcon = true;
                                if (isNestedIcon) continue;

                                var cs = null;
                                try { cs = window.getComputedStyle(node); } catch (e) {}
                                if (!cs || cs.display === 'none' || cs.visibility === 'hidden' || parseFloat(cs.opacity || '1') < 0.05) continue;

                                var nr = node.getBoundingClientRect();
                                if (nr.width < 7 || nr.height < 7) continue;
                                var cy = nr.top + nr.height / 2;
                                if (cy < yMin || cy > yMax) continue;

                                if (nr.width <= 34 && nr.height <= 34 && nr.left >= 4 && nr.left <= 72) {
                                    leftIcons.push({ el: node, rect: nr, cy: cy });
                                } else if (nr.width <= 46 && nr.height <= 46 && nr.right >= vw * 0.75 && nr.left >= vw * 0.65) {
                                    rightIcons.push({ el: node, rect: nr, cy: cy });
                                }
                            }

                            // Also include literal '+' text leaf controls if the + button uses plain text instead of SVG
                            var textPlusNodes = queryAllDeepForPolish(document.documentElement || document, 'button, [role="button"], span, div');
                            for (var ti = 0; ti < textPlusNodes.length; ti++) {
                                var tp = textPlusNodes[ti];
                                if (tp.childElementCount > 0 || isInsideExcludedZone(tp)) continue;
                                var tTxt = (tp.textContent || '').trim();
                                if (!/^[+＋]$|^add$/i.test(tTxt)) continue;
                                var tpr = tp.getBoundingClientRect();
                                var tpCy = tpr.top + tpr.height / 2;
                                if (tpr.width < 7 || tpr.width > 46 || tpr.height < 7 || tpr.height > 46) continue;
                                if (tpr.right < vw * 0.75 || tpr.left < vw * 0.65 || tpCy < yMin || tpCy > yMax) continue;
                                rightIcons.push({ el: tp, rect: tpr, cy: tpCy });
                            }

                            // 3. Pair each left folder/cloud icon with the rightmost '+' icon on the same horizontal band
                            for (var li2 = 0; li2 < leftIcons.length; li2++) {
                                var leftItem = leftIcons[li2];
                                var bestRight = null;
                                for (var ri = 0; ri < rightIcons.length; ri++) {
                                    var rItem = rightIcons[ri];
                                    if (Math.abs(rItem.cy - leftItem.cy) <= 14) {
                                        if (!bestRight || rItem.rect.right > bestRight.rect.right) {
                                            bestRight = rItem;
                                        }
                                    }
                                }
                                if (!bestRight) continue;

                                var commonRow = findLowestCommonAnc(leftItem.el, bestRight.el);
                                if (!commonRow) continue;
                                var commonRect = commonRow.getBoundingClientRect();
                                if (commonRect.width < vw * 0.55) continue;

                                // Resolve compact clickable unit around '+' strictly below commonRow
                                var plusUnit = bestRight.el;
                                var pWalk = parentOrHost(bestRight.el);
                                while (pWalk && pWalk !== commonRow && !deepContainsNode(pWalk, leftItem.el)) {
                                    var pwr = pWalk.getBoundingClientRect();
                                    if (pwr.width <= 64 && pwr.height <= 56) {
                                        plusUnit = pWalk;
                                        pWalk = parentOrHost(pWalk);
                                    } else {
                                        break;
                                    }
                                }
                                if (!plusUnit.parentNode) continue;

                                // Resolve left/title header sub-row strictly below commonRow (or commonRow if single header row)
                                var titleRow = leftItem.el;
                                var tWalk = parentOrHost(leftItem.el);
                                while (tWalk && tWalk !== commonRow && !deepContainsNode(tWalk, plusUnit)) {
                                    var twr = tWalk.getBoundingClientRect();
                                    if (twr.height <= 64) {
                                        titleRow = tWalk;
                                        tWalk = parentOrHost(tWalk);
                                    } else {
                                        break;
                                    }
                                }
                                if (titleRow === leftItem.el || commonRect.height <= 64) {
                                    titleRow = commonRow;
                                }

                                var projectName = getCleanProjectLabelText(titleRow);
                                if (!projectName && titleRow !== commonRow) {
                                    projectName = getCleanProjectLabelText(commonRow);
                                }
                                if (!projectName || /^(projects|conversations|automations|plugins|remote control|customizations)$/i.test(projectName)) {
                                    continue;
                                }

                                // Priority 1: Reveal any hidden native hover/more button already mounted in this row's header band
                                var rowBtns = queryButtonsDeepForPolish(commonRow);
                                var hasNativeMore = false;
                                for (var rbi = 0; rbi < rowBtns.length; rbi++) {
                                    var rb = rowBtns[rbi];
                                    if (rb === plusUnit || deepContainsNode(rb, plusUnit) || deepContainsNode(rb, leftItem.el)) continue;
                                    if (rb.getAttribute('data-ag-proj-more') === '1') continue;
                                    var rbMeta = [
                                        rb.getAttribute('aria-label') || '',
                                        rb.getAttribute('title') || '',
                                        typeof rb.className === 'string' ? rb.className : ''
                                    ].join(' ');
                                    var rbCs = null;
                                    try { rbCs = window.getComputedStyle(rb); } catch (e) {}
                                    var rbr = rb.getBoundingClientRect();
                                    var parR = rb.parentElement ? rb.parentElement.getBoundingClientRect() : commonRect;
                                    var inHeaderBand = (rbr.height > 2 ? (rbr.top <= leftItem.cy + 24) : (parR.height <= 64 && parR.top <= leftItem.cy + 24));
                                    if (!inHeaderBand) continue;

                                    var rbVisTxt = getCleanProjectLabelText(rb);
                                    var looksHoverHidden = Boolean(
                                        rbVisTxt.length <= 3 && (
                                            (rbCs && (rbCs.display === 'none' || rbCs.visibility === 'hidden' || parseFloat(rbCs.opacity || '1') < 0.25)) ||
                                            /group-hover|opacity-0|invisible/i.test(rbMeta)
                                        )
                                    );
                                    var isRightAction = Boolean(
                                        rbVisTxt.length <= 3 && rbr.width <= 48 && rbr.height <= 48 &&
                                        rbr.left >= commonRect.left + commonRect.width * 0.45 &&
                                        /more|option|menu|remove|delete|setting|action|更多|删除|移除/i.test(rbMeta)
                                    );
                                    if (looksHoverHidden || isRightAction) {
                                        rb.setAttribute('data-ag-proj-native-more', '1');
                                        setImp(rb, 'display', 'inline-flex');
                                        setImp(rb, 'opacity', '0.78');
                                        setImp(rb, 'visibility', 'visible');
                                        setImp(rb, 'pointer-events', 'auto');
                                        hasNativeMore = true;
                                    }
                                }
                                if (hasNativeMore) {
                                    var staleList = queryAllDeepForPolish(commonRow, '[data-ag-proj-more="1"]');
                                    for (var sl = 0; sl < staleList.length; sl++) {
                                        if (staleList[sl].parentNode) staleList[sl].parentNode.removeChild(staleList[sl]);
                                    }
                                    continue;
                                }

                                // Helper to position injected ⋮ cleanly for all 3 CSS layout modes
                                function positionMoreBtn(btnEl, anchorEl) {
                                    var plusCs = null;
                                    try { plusCs = window.getComputedStyle(anchorEl); } catch (e) {}
                                    var isAbs = Boolean(plusCs && (plusCs.position === 'absolute' || plusCs.position === 'fixed'));
                                    if (isAbs) {
                                        var posAnc = anchorEl.offsetParent || anchorEl.parentElement || commonRow;
                                        var posRect = posAnc.getBoundingClientRect();
                                        var pRect = anchorEl.getBoundingClientRect();
                                        var rOff = Math.max(0, Math.round(posRect.right - pRect.left + 6));
                                        var tOff = Math.round((pRect.top + pRect.height / 2) - posRect.top - 15);
                                        setImp(btnEl, 'position', 'absolute');
                                        setImp(btnEl, 'right', rOff + 'px');
                                        setImp(btnEl, 'top', tOff + 'px');
                                        setImp(btnEl, 'margin', '0');
                                        setImp(btnEl, 'z-index', '5');
                                    } else {
                                        var pParent = anchorEl.parentElement;
                                        var ppRect = pParent ? pParent.getBoundingClientRect() : null;
                                        if (ppRect && ppRect.width > 0 && ppRect.width < vw * 0.45) {
                                            try {
                                                var ppCs = window.getComputedStyle(pParent);
                                                if (ppCs && ppCs.display !== 'flex' && ppCs.display !== 'inline-flex') {
                                                    setImp(pParent, 'display', 'inline-flex');
                                                }
                                                setImp(pParent, 'align-items', 'center');
                                            } catch (e1) {}
                                            setImp(btnEl, 'margin', '0 4px 0 0');
                                        } else {
                                            setImp(btnEl, 'margin', '0 6px 0 auto');
                                        }
                                    }
                                }

                                // Avoid duplicate injection if already connected inside this row
                                var existingMore = null;
                                var rowMores = queryAllDeepForPolish(commonRow, '[data-ag-proj-more="1"]');
                                for (var em = 0; em < rowMores.length; em++) {
                                    if (rowMores[em].parentNode) {
                                        existingMore = rowMores[em];
                                        break;
                                    }
                                }
                                if (existingMore) {
                                    positionMoreBtn(existingMore, plusUnit);
                                    continue;
                                }

                                // Priority 2: Inject a <span role="button"> ⋮ icon next to '+' (avoids nested <button> issues)
                                var moreBtn = document.createElement('span');
                                moreBtn.setAttribute('role', 'button');
                                moreBtn.setAttribute('tabindex', '0');
                                moreBtn.setAttribute('data-ag-proj-more', '1');
                                moreBtn.setAttribute('aria-label', 'Project options');

                                var plusColor = 'inherit';
                                try { plusColor = window.getComputedStyle(plusUnit).color || 'inherit'; } catch (e) {}
                                setImp(moreBtn, 'width', '30px');
                                setImp(moreBtn, 'height', '30px');
                                setImp(moreBtn, 'min-width', '30px');
                                setImp(moreBtn, 'min-height', '30px');
                                setImp(moreBtn, 'padding', '0');
                                setImp(moreBtn, 'border', 'none');
                                setImp(moreBtn, 'border-radius', '8px');
                                setImp(moreBtn, 'background', 'transparent');
                                setImp(moreBtn, 'color', plusColor);
                                setImp(moreBtn, 'opacity', '0.72');
                                setImp(moreBtn, 'display', 'inline-flex');
                                setImp(moreBtn, 'align-items', 'center');
                                setImp(moreBtn, 'justify-content', 'center');
                                setImp(moreBtn, 'flex-shrink', '0');
                                setImp(moreBtn, 'cursor', 'pointer');
                                setImp(moreBtn, 'touch-action', 'manipulation');
                                positionMoreBtn(moreBtn, plusUnit);

                                var svgNS = 'http://www.w3.org/2000/svg';
                                var svg = document.createElementNS(svgNS, 'svg');
                                svg.setAttribute('viewBox', '0 0 24 24');
                                svg.setAttribute('width', '18');
                                svg.setAttribute('height', '18');
                                svg.setAttribute('fill', 'currentColor');
                                svg.setAttribute('aria-hidden', 'true');
                                var dotYs = ['5', '12', '19'];
                                for (var di = 0; di < dotYs.length; di++) {
                                    var dot = document.createElementNS(svgNS, 'circle');
                                    dot.setAttribute('cx', '12');
                                    dot.setAttribute('cy', dotYs[di]);
                                    dot.setAttribute('r', '1.7');
                                    svg.appendChild(dot);
                                }
                                moreBtn.appendChild(svg);

                                (function(targetRow, targetTitleRow, targetPlus, triggerBtn, projLabel, iconCy) {
                                    function stopParentPress(ev) {
                                        if (ev && ev.stopPropagation) ev.stopPropagation();
                                    }
                                    triggerBtn.addEventListener('pointerdown', stopParentPress, true);
                                    triggerBtn.addEventListener('mousedown', stopParentPress, true);
                                    triggerBtn.addEventListener('touchstart', stopParentPress, true);

                                    function invokeProjectMenu(ev) {
                                        if (ev) {
                                            if (ev.preventDefault) ev.preventDefault();
                                            if (ev.stopPropagation) ev.stopPropagation();
                                        }
                                        try {
                                            var trRect = triggerBtn.getBoundingClientRect();
                                            var tRowRect = targetTitleRow.getBoundingClientRect();
                                            var cx = Math.max(24, Math.min(vw - 24, Math.round(trRect.left - 10)));
                                            var cy = Math.max(40, Math.min(vh - 40, Math.round(tRowRect.top + Math.min(tRowRect.height, 44) / 2)));

                                            var textTarget = targetTitleRow;
                                            var tKids = targetTitleRow.children || [];
                                            for (var ki = 0; ki < tKids.length; ki++) {
                                                var k = tKids[ki];
                                                if (k === triggerBtn || k === targetPlus || deepContainsNode(k, triggerBtn) || deepContainsNode(k, targetPlus)) continue;
                                                if (getCleanProjectLabelText(k).length > 0) {
                                                    textTarget = k;
                                                    break;
                                                }
                                            }

                                            // Step A: Probe hover-mounted native buttons first
                                            var hoverTargets = [targetTitleRow];
                                            if (targetRow !== targetTitleRow) hoverTargets.push(targetRow);
                                            var hoverEvs = ['pointerover', 'pointerenter', 'mouseover', 'mouseenter'];
                                            for (var ht = 0; ht < hoverTargets.length; ht++) {
                                                for (var hi = 0; hi < hoverEvs.length; hi++) {
                                                    try {
                                                        hoverTargets[ht].dispatchEvent(new MouseEvent(hoverEvs[hi], {
                                                            bubbles: hoverEvs[hi] === 'mouseover' || hoverEvs[hi] === 'pointerover',
                                                            cancelable: true,
                                                            composed: true,
                                                            clientX: cx,
                                                            clientY: cy
                                                        }));
                                                    } catch (e1) {}
                                                }
                                            }

                                            setTimeout(function() {
                                                try {
                                                    var afterBtns = queryButtonsDeepForPolish(targetRow);
                                                    for (var ai = 0; ai < afterBtns.length; ai++) {
                                                        var ab = afterBtns[ai];
                                                        if (ab === targetPlus || ab === triggerBtn || ab === targetTitleRow ||
                                                            deepContainsNode(ab, targetPlus) || ab.getAttribute('data-ag-proj-more') === '1') {
                                                            continue;
                                                        }
                                                        var abr = ab.getBoundingClientRect();
                                                        if (abr.width >= 10 && abr.height >= 10 && abr.width <= 54 && abr.height <= 54 && abr.top <= iconCy + 24) {
                                                            ab.click();
                                                            return;
                                                        }
                                                    }

                                                    // Step B: Dispatch desktop right-click contextmenu event on title, titleRow, and commonRow
                                                    var cmTargets = [textTarget];
                                                    if (cmTargets.indexOf(targetTitleRow) === -1) cmTargets.push(targetTitleRow);
                                                    if (cmTargets.indexOf(targetRow) === -1) cmTargets.push(targetRow);
                                                    for (var cti = 0; cti < cmTargets.length; cti++) {
                                                        var cm = new MouseEvent('contextmenu', {
                                                            bubbles: true,
                                                            cancelable: true,
                                                            composed: true,
                                                            view: window,
                                                            button: 2,
                                                            buttons: 2,
                                                            clientX: cx,
                                                            clientY: cy
                                                        });
                                                        cmTargets[cti].dispatchEvent(cm);
                                                        if (cm.defaultPrevented) break;
                                                    }

                                                    // Step C: If web frontend mounted no menu (e.g. local workspace rows without frontend remove UI), inform user cleanly
                                                    setTimeout(function() {
                                                        if (!isAnyNativeMenuVisible()) {
                                                            showRemoteWorkspaceNoMenuDialog(projLabel);
                                                        }
                                                    }, 160);
                                                } catch (e2) {}
                                            }, 35);
                                        } catch (e0) {}
                                    }

                                    triggerBtn.addEventListener('click', invokeProjectMenu, true);
                                    triggerBtn.addEventListener('keydown', function(ev) {
                                        if (ev && (ev.key === 'Enter' || ev.key === ' ')) {
                                            invokeProjectMenu(ev);
                                        }
                                    }, true);
                                })(commonRow, titleRow, plusUnit, moreBtn, projectName, leftItem.cy);

                                plusUnit.parentNode.insertBefore(moreBtn, plusUnit);
                            }
                        } catch (e) {}
                    }

                    window.addEventListener('message', function(ev) {
                        var d = ev && ev.data;
                        if (!d || typeof d !== 'object') return;
                        if (d.__agCmd === 'requestTopBarAvatar' && isTopFrame) {
                            rebalanceTopBarAfterFeedbackHide();
                            if (ev.source) {
                                var hasHiddenFbNow = Boolean(document.querySelector('[data-ag-hide-feedback="1"]'));
                                var topAv = document.querySelector('header img, [aria-label*="Account" i], [aria-label*="Profile" i], [aria-label*="Google Account" i]');
                                if (topAv) {
                                    var tar = topAv.getBoundingClientRect();
                                    if (tar.width >= 20 && tar.right >= ((document.documentElement && document.documentElement.clientWidth) || window.innerWidth || 390) - 36) {
                                        broadcastTopBarAvatar(tar.left, hasHiddenFbNow, ev.source);
                                    }
                                }
                            }
                        } else if (d.__agCmd === 'syncTopBarAvatar' && !isTopFrame) {
                            if (d.feedbackHidden && typeof d.avatarLeft === 'number' && d.avatarLeft > 0) {
                                syncedAvatarLeft = d.avatarLeft;
                                rebalanceTopBarAfterFeedbackHide();
                            }
                        }
                    });

                    hideTopBarFeedbackButtons();
                    requestTopBarAvatarFromTop();
                    setTimeout(function() { hideTopBarFeedbackButtons(); requestTopBarAvatarFromTop(); }, 250);
                    setTimeout(function() { hideTopBarFeedbackButtons(); requestTopBarAvatarFromTop(); }, 900);
                    setTimeout(function() { hideTopBarFeedbackButtons(); requestTopBarAvatarFromTop(); }, 1800);

                    window.addEventListener('popstate', function() {
                        setTimeout(function() { hideTopBarFeedbackButtons(); requestTopBarAvatarFromTop(); }, 120);
                    });
                    window.addEventListener('hashchange', function() {
                        setTimeout(function() { hideTopBarFeedbackButtons(); requestTopBarAvatarFromTop(); }, 120);
                    });

                    window.addEventListener('click', function() {
                        setTimeout(hideTopBarFeedbackButtons, 90);
                        setTimeout(hideTopBarFeedbackButtons, 320);
                        setTimeout(hideTopBarFeedbackButtons, 750);
                    }, true);

                    if (typeof MutationObserver !== 'undefined' && document.documentElement) {
                        var fbTimer = null;
                        new MutationObserver(function() {
                            if (fbTimer !== null) return;
                            fbTimer = setTimeout(function() {
                                fbTimer = null;
                                hideTopBarFeedbackButtons();
                            }, 120);
                        }).observe(document.documentElement, {
                            childList: true,
                            subtree: true
                        });
                    }
                } catch (e) {}
            })();
        })();
    """.trimIndent()

    /**
     * All-frames document_start bootstrapper so Remote Control workspaces rendered inside
     * nested <iframe>s or remote subdomains receive the exact same Touch Comfort, Add Context
     * 3-card grid, Project Settings, and reading polish as Remote Conversations.
     */
    val DOCUMENT_START_ALL_FRAMES_SHIM_JS: String = """
        (function() {
            var h = (window.location && window.location.hostname || '').toLowerCase();
            if (h && (
                h === 'accounts.google.com' ||
                h === 'myaccount.google.com' ||
                h === 'ogs.google.com' ||
                h === 'apis.google.com' ||
                h.indexOf('recaptcha') !== -1 ||
                h.indexOf('gstatic.com') !== -1 ||
                h.indexOf('doubleclick.') !== -1 ||
                h.indexOf('youtube.com') !== -1 ||
                h.indexOf('youtu.be') !== -1
            )) {
                return;
            }
            var isTop = false;
            try { isTop = (window === window.top); } catch (e) { isTop = false; }
            if (isTop) {
                if (!h) return;
                var isTrustedTop = (
                    h === 'localhost' ||
                    h === '127.0.0.1' ||
                    h === 'antigravity.google.com' ||
                    h === 'antigravity.google' ||
                    h.slice(-19) === '.antigravity.google' ||
                    h.slice(-11) === '.google.com' ||
                    h.slice(-22) === '.googleusercontent.com' ||
                    h.slice(-5) === '.goog'
                );
                if (!isTrustedTop) return;
            }
            $EARLY_DOWNLOAD_HOOKS_JS
            function bootAgShim() {
                if (window.__agNativeBridgeInstalled) return;
                if (!window.AntigravityNative) return;
                $NOTIFICATION_AND_DOWNLOAD_SHIM_JS
            }
            if (document.readyState === 'loading') {
                document.addEventListener('DOMContentLoaded', bootAgShim, { once: true });
                setTimeout(bootAgShim, 350);
            } else {
                bootAgShim();
            }
        })();
    """.trimIndent()
}
