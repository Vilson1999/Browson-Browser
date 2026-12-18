package com.example.blocker

import org.json.JSONObject

object ElementZapper {
    private const val STYLE_ELEMENT_ID = "browson-user-zapper-css"
    private const val MAX_SELECTOR_LENGTH = 240

    fun sanitizeSelector(raw: String?): String? {
        val trimmed = raw?.trim().orEmpty()
        if (trimmed.isBlank() || trimmed.length > MAX_SELECTOR_LENGTH) return null
        if (trimmed.contains("</style", ignoreCase = true) ||
            trimmed.contains('\n') ||
            trimmed.contains('\r') ||
            trimmed.contains('{') ||
            trimmed.contains('}')
        ) {
            return null
        }
        return trimmed
    }

    fun buildApplyCustomHideCssJs(selectors: List<String>): String {
        val clean = selectors.mapNotNull { sanitizeSelector(it) }.distinct()
        if (clean.isEmpty()) {
            return """
                (function() {
                    try {
                        var el = document.getElementById('$STYLE_ELEMENT_ID');
                        if (el && el.parentNode) el.parentNode.removeChild(el);
                    } catch (_) {}
                })();
            """.trimIndent()
        }
        val cssText = clean.joinToString(",\n") +
            " { display: none !important; visibility: hidden !important; pointer-events: none !important; }"
        val quotedCss = JSONObject.quote(cssText)
        return """
            (function() {
                try {
                    var css = $quotedCss;
                    var style = document.getElementById('$STYLE_ELEMENT_ID');
                    if (!style) {
                        style = document.createElement('style');
                        style.id = '$STYLE_ELEMENT_ID';
                        (document.head || document.documentElement).appendChild(style);
                    }
                    if (style.textContent !== css) {
                        style.textContent = css;
                    }
                } catch (_) {}
            })();
        """.trimIndent()
    }

    fun buildStartZapperJs(): String = """
        (function() {
            try {
                if (window.__browsonZapper && window.__browsonZapper.active) {
                    window.__browsonZapper.refreshBox();
                    return;
                }
                var OVERLAY_ID = 'browson-zapper-overlay';
                var overlay = document.getElementById(OVERLAY_ID);
                if (!overlay) {
                    overlay = document.createElement('div');
                    overlay.id = OVERLAY_ID;
                    overlay.style.cssText = 'position:fixed;pointer-events:none;z-index:2147483646;' +
                        'border:2px solid #ef4444;background:rgba(239,68,68,0.18);border-radius:4px;' +
                        'box-sizing:border-box;display:none;transition:all 80ms ease-out;';
                    (document.body || document.documentElement).appendChild(overlay);
                }

                function cssEsc(v) {
                    if (window.CSS && typeof window.CSS.escape === 'function') return window.CSS.escape(v);
                    return String(v).replace(/[^a-zA-Z0-9_-]/g, function(ch) { return '\\' + ch; });
                }

                function computeSelector(el) {
                    if (!el || el.nodeType !== 1) return '';
                    var parts = [];
                    var cur = el;
                    var depth = 0;
                    while (cur && cur.nodeType === 1 && cur !== document.body && cur !== document.documentElement && depth < 6) {
                        var tag = cur.tagName.toLowerCase();
                        if (cur.id) {
                            var idSel = '#' + cssEsc(cur.id);
                            try {
                                if (document.querySelectorAll(idSel).length === 1) {
                                    parts.unshift(idSel);
                                    break;
                                }
                            } catch (_) {}
                        }
                        var part = tag;
                        if (cur.classList && cur.classList.length > 0) {
                            var cls = [];
                            for (var i = 0; i < cur.classList.length && cls.length < 2; i++) {
                                var c = cur.classList[i];
                                if (c && c.indexOf('browson') === -1 && c.length <= 36) {
                                    cls.push('.' + cssEsc(c));
                                }
                            }
                            if (cls.length > 0) part += cls.join('');
                        }
                        var parent = cur.parentElement;
                        if (parent) {
                            var sameTagCount = 0;
                            var index = 0;
                            var siblings = parent.children;
                            for (var j = 0; j < siblings.length; j++) {
                                if (siblings[j].tagName === cur.tagName) {
                                    sameTagCount++;
                                    if (siblings[j] === cur) index = sameTagCount;
                                }
                            }
                            if (sameTagCount > 1 && index > 0) {
                                part += ':nth-of-type(' + index + ')';
                            }
                        }
                        parts.unshift(part);
                        var candidate = parts.join(' > ');
                        try {
                            if (document.querySelectorAll(candidate).length === 1) {
                                return candidate;
                            }
                        } catch (_) {}
                        cur = cur.parentElement;
                        depth++;
                    }
                    return parts.join(' > ');
                }

                function describeElement(el) {
                    if (!el) return '';
                    var label = '<' + el.tagName.toLowerCase();
                    if (el.id) label += '#' + el.id;
                    else if (el.classList && el.classList.length > 0) label += '.' + el.classList[0];
                    label += '>';
                    return label;
                }

                function selectElement(el) {
                    if (!el || el === document.body || el === document.documentElement || el.id === OVERLAY_ID) return;
                    state.target = el;
                    refreshBox();
                    var selector = computeSelector(el);
                    var label = describeElement(el);
                    var parent = el.parentElement;
                    var canExpand = !!(parent && parent !== document.body && parent !== document.documentElement);
                    if (window.BrowsonSecureBridge && typeof window.BrowsonSecureBridge.postMessage === 'function') {
                        window.BrowsonSecureBridge.postMessage(JSON.stringify({
                            type: 'zapper_selected',
                            selector: selector,
                            label: label,
                            canExpandParent: canExpand
                        }));
                    } else if (window.BrowsonZapperBridge && typeof window.BrowsonZapperBridge.onElementSelected === 'function') {
                        window.BrowsonZapperBridge.onElementSelected(selector, label, canExpand);
                    }
                }

                function refreshBox() {
                    var el = state.target;
                    if (!el || !document.contains(el)) {
                        overlay.style.display = 'none';
                        return;
                    }
                    var rect = el.getBoundingClientRect();
                    if (rect.width <= 0 || rect.height <= 0) {
                        overlay.style.display = 'none';
                        return;
                    }
                    overlay.style.display = 'block';
                    overlay.style.left = Math.max(0, rect.left) + 'px';
                    overlay.style.top = Math.max(0, rect.top) + 'px';
                    overlay.style.width = Math.max(4, rect.width) + 'px';
                    overlay.style.height = Math.max(4, rect.height) + 'px';
                }

                var startX = 0;
                var startY = 0;
                var moved = false;

                function onTouchStart(e) {
                    if (!state.active || !e.touches || e.touches.length === 0) return;
                    startX = e.touches[0].clientX;
                    startY = e.touches[0].clientY;
                    moved = false;
                }

                function onTouchMove(e) {
                    if (!state.active || !e.touches || e.touches.length === 0) return;
                    var dx = Math.abs(e.touches[0].clientX - startX);
                    var dy = Math.abs(e.touches[0].clientY - startY);
                    if (dx > 14 || dy > 14) moved = true;
                }

                function onTouchEnd(e) {
                    if (!state.active || moved) return;
                    if (!e.changedTouches || e.changedTouches.length === 0) return;
                    var t = e.changedTouches[0];
                    overlay.style.display = 'none';
                    var el = document.elementFromPoint(t.clientX, t.clientY);
                    if (el && el !== document.body && el !== document.documentElement && el.id !== OVERLAY_ID) {
                        e.preventDefault();
                        e.stopPropagation();
                        selectElement(el);
                    } else {
                        refreshBox();
                    }
                }

                function onClickCapture(e) {
                    if (!state.active) return;
                    e.preventDefault();
                    e.stopPropagation();
                    if (e.target && e.target.id !== OVERLAY_ID) {
                        selectElement(e.target);
                    }
                }

                var state = {
                    active: true,
                    target: null,
                    overlay: overlay,
                    selectElement: selectElement,
                    refreshBox: refreshBox,
                    onTouchStart: onTouchStart,
                    onTouchMove: onTouchMove,
                    onTouchEnd: onTouchEnd,
                    onClickCapture: onClickCapture
                };
                window.__browsonZapper = state;
                document.addEventListener('touchstart', onTouchStart, true);
                document.addEventListener('touchmove', onTouchMove, true);
                document.addEventListener('touchend', onTouchEnd, true);
                document.addEventListener('click', onClickCapture, true);
                window.addEventListener('scroll', refreshBox, true);
                window.addEventListener('resize', refreshBox, true);
            } catch (_) {}
        })();
    """.trimIndent()

    fun buildSelectParentZapperJs(): String = """
        (function() {
            try {
                var st = window.__browsonZapper;
                if (!st || !st.active || !st.target) return;
                var parent = st.target.parentElement;
                if (parent && parent !== document.body && parent !== document.documentElement) {
                    st.selectElement(parent);
                }
            } catch (_) {}
        })();
    """.trimIndent()

    fun buildStopZapperJs(): String = """
        (function() {
            try {
                var st = window.__browsonZapper;
                if (st) {
                    st.active = false;
                    document.removeEventListener('touchstart', st.onTouchStart, true);
                    document.removeEventListener('touchmove', st.onTouchMove, true);
                    document.removeEventListener('touchend', st.onTouchEnd, true);
                    document.removeEventListener('click', st.onClickCapture, true);
                    window.removeEventListener('scroll', st.refreshBox, true);
                    window.removeEventListener('resize', st.refreshBox, true);
                    if (st.overlay && st.overlay.parentNode) {
                        st.overlay.parentNode.removeChild(st.overlay);
                    }
                }
                var stray = document.getElementById('browson-zapper-overlay');
                if (stray && stray.parentNode) stray.parentNode.removeChild(stray);
                window.__browsonZapper = null;
            } catch (_) {}
        })();
    """.trimIndent()
}
