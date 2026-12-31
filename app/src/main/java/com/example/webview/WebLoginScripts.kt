package com.example.webview

import android.net.Uri
import org.json.JSONObject
import java.util.Locale

object WebLoginScripts {

    fun isAuthFlowUrl(url: String?): Boolean {
        val raw = url?.trim() ?: return false
        if (raw.isBlank()) return false
        val lower = raw.lowercase(Locale.US)
        if (!lower.startsWith("http://") && !lower.startsWith("https://")) return false
        val uri = runCatching { Uri.parse(raw) }.getOrNull() ?: return false
        val host = uri.host?.lowercase(Locale.US).orEmpty()
        val path = uri.encodedPath?.lowercase(Locale.US).orEmpty()

        if (host == "accounts.google.com" ||
            host == "accounts.youtube.com" ||
            host == "myaccount.google.com" ||
            host == "appleid.apple.com" ||
            host == "login.live.com" ||
            host == "login.microsoftonline.com" ||
            host.startsWith("auth.") ||
            host.startsWith("login.") ||
            host.startsWith("signin.") ||
            host.startsWith("sso.") ||
            host.startsWith("oauth.") ||
            host.contains("oauth")
        ) {
            return true
        }

        return path.contains("/login") ||
            path.contains("/signin") ||
            path.contains("/sign-in") ||
            path.contains("/auth") ||
            path.contains("/oauth") ||
            path.contains("/sso") ||
            path.contains("/saml") ||
            path.contains("/oidc") ||
            path.contains("/dialog/oauth") ||
            path.contains("/i/flow/login") ||
            path.contains("/account/")
    }

    fun buildLoginCaptureJs(): String = """
        (function() {
            try {
                if (window.__browsonLoginHooked) return;
                window.__browsonLoginHooked = true;
                var STORAGE_KEY = '__browson_pending_user';
                var lastSentSig = '';
                var lastSentTime = 0;

                function isVisible(el) {
                    if (!el || el.disabled) return false;
                    var style = window.getComputedStyle(el);
                    if (!style || style.display === 'none' || style.visibility === 'hidden') return false;
                    return true;
                }

                function looksLikeUserField(el) {
                    if (!el || el.tagName !== 'INPUT') return false;
                    var t = (el.type || 'text').toLowerCase();
                    if (t === 'password' || t === 'hidden' || t === 'submit' || t === 'button' ||
                        t === 'checkbox' || t === 'radio' || t === 'search' || t === 'file') {
                        return false;
                    }
                    var hint = ((el.name || '') + ' ' + (el.id || '') + ' ' +
                        (el.autocomplete || '') + ' ' + (el.placeholder || '') + ' ' +
                        (el.getAttribute('aria-label') || '')).toLowerCase();
                    if (/search|query|captcha|otp|totp|2fa|verification|pin|search_query/.test(hint)) {
                        return false;
                    }
                    if (t === 'email') return true;
                    if (/email|user|login|account|identifier|phone|mobile|handle|username/.test(hint)) {
                        return true;
                    }
                    return (t === 'text' || t === 'tel');
                }

                function rememberUserCandidate(val) {
                    var clean = (val || '').trim();
                    if (clean.length >= 2 && clean.length <= 160) {
                        try { sessionStorage.setItem(STORAGE_KEY, clean); } catch (e) {}
                    }
                }

                function findActiveUserValue(scopeRoot) {
                    var root = scopeRoot || document;
                    var inputs = root.querySelectorAll('input');
                    for (var i = 0; i < inputs.length; i++) {
                        var el = inputs[i];
                        var v = (el.value || '').trim();
                        if (!v || !looksLikeUserField(el)) continue;
                        if (isVisible(el) || (el.autocomplete || '').toLowerCase().indexOf('user') !== -1 ||
                            (el.type || '').toLowerCase() === 'email') {
                            rememberUserCandidate(v);
                            return v;
                        }
                    }
                    if (scopeRoot && scopeRoot !== document) {
                        return findActiveUserValue(document);
                    }
                    try {
                        return (sessionStorage.getItem(STORAGE_KEY) || '').trim();
                    } catch (e) {
                        return '';
                    }
                }

                function findFilledPassword(scopeRoot) {
                    var root = scopeRoot || document;
                    var pwInputs = root.querySelectorAll('input[type="password"], input[autocomplete="current-password"], input[autocomplete="new-password"]');
                    for (var i = 0; i < pwInputs.length; i++) {
                        var val = pwInputs[i].value || '';
                        if (val.length > 0) return { el: pwInputs[i], val: val };
                    }
                    if (scopeRoot && scopeRoot !== document) {
                        return findFilledPassword(document);
                    }
                    return null;
                }

                function tryCapture(scopeRoot) {
                    if (window.__browsonLoginCaptureEnabled === false) return;
                    var pwMatch = findFilledPassword(scopeRoot);
                    if (!pwMatch) return;
                    var formRoot = pwMatch.el.form || scopeRoot || document;
                    var user = findActiveUserValue(formRoot);
                    if (!user || !pwMatch.val) return;
                    var now = Date.now();
                    var sig = location.hostname + '|' + user + '|' + pwMatch.val;
                    if (sig === lastSentSig && (now - lastSentTime) < 2500) return;
                    lastSentSig = sig;
                    lastSentTime = now;
                    if (window.BrowsonSecureBridge && typeof window.BrowsonSecureBridge.postMessage === 'function') {
                        window.BrowsonSecureBridge.postMessage(JSON.stringify({
                            type: 'login_credentials',
                            originUrl: location.href,
                            username: user,
                            password: pwMatch.val
                        }));
                    } else if (window.BrowsonLoginBridge && typeof window.BrowsonLoginBridge.onCredentialsSubmitted === 'function') {
                        window.BrowsonLoginBridge.onCredentialsSubmitted(location.href, user, pwMatch.val);
                    }
                }

                document.addEventListener('input', function(e) {
                    var t = e && e.target;
                    if (t && t.tagName === 'INPUT' && looksLikeUserField(t)) {
                        rememberUserCandidate(t.value);
                    }
                }, true);

                document.addEventListener('change', function(e) {
                    var t = e && e.target;
                    if (t && t.tagName === 'INPUT' && looksLikeUserField(t)) {
                        rememberUserCandidate(t.value);
                    }
                }, true);

                document.addEventListener('submit', function(e) {
                    var form = e && e.target;
                    findActiveUserValue(form || document);
                    tryCapture(form || document);
                }, true);

                document.addEventListener('click', function(e) {
                    var target = e && e.target;
                    if (!target || !target.closest) return;
                    var btn = target.closest('button, input[type="submit"], input[type="button"], [role="button"], a[role="button"]');
                    if (!btn) return;
                    var form = btn.form || (btn.closest ? btn.closest('form') : null) || document;
                    findActiveUserValue(form);
                    tryCapture(form);
                }, true);

                function isLoginAutofillField(el) {
                    if (!el || el.tagName !== 'INPUT' || el.disabled || el.readOnly) return false;
                    if (!isVisible(el)) return false;
                    var t = (el.type || 'text').toLowerCase();
                    var ac = (el.autocomplete || '').toLowerCase();
                    if (ac === 'new-password' || ac === 'one-time-code') return false;
                    if (t === 'password' || ac === 'current-password') return true;
                    return looksLikeUserField(el);
                }

                function isPasswordField(el) {
                    if (!el || el.tagName !== 'INPUT') return false;
                    var t = (el.type || 'text').toLowerCase();
                    var ac = (el.autocomplete || '').toLowerCase();
                    return t === 'password' || ac === 'current-password';
                }

                function notifyLoginFieldTapped(el, allowKeyboard) {
                    var isPw = isPasswordField(el);
                    if (window.BrowsonSecureBridge && typeof window.BrowsonSecureBridge.postMessage === 'function') {
                        window.BrowsonSecureBridge.postMessage(JSON.stringify({
                            type: 'login_field_tapped',
                            originUrl: location.href,
                            isPassword: isPw,
                            allowKeyboard: !!allowKeyboard
                        }));
                    } else if (window.BrowsonLoginBridge && typeof window.BrowsonLoginBridge.onLoginFieldTapped === 'function') {
                        window.BrowsonLoginBridge.onLoginFieldTapped(location.href, isPw, !!allowKeyboard);
                    }
                }

                if (typeof window.__browsonHasAutofillForSite !== 'boolean') {
                    window.__browsonHasAutofillForSite = false;
                }
                if (typeof window.__browsonAutofillBarVisible !== 'boolean') {
                    window.__browsonAutofillBarVisible = false;
                }
                if (typeof window.__browsonAutofillDismissed !== 'boolean') {
                    window.__browsonAutofillDismissed = false;
                }
                if (typeof window.__browsonAutofillShownAt !== 'number') {
                    window.__browsonAutofillShownAt = 0;
                }

                window.__browsonFocusLastLoginField = function() {
                    try {
                        var el = window.__browsonLastLoginInput;
                        if (!el || !el.isConnected || !isVisible(el)) {
                            var inputs = document.querySelectorAll('input');
                            el = null;
                            for (var i = 0; i < inputs.length; i++) {
                                if (isLoginAutofillField(inputs[i])) {
                                    el = inputs[i];
                                    break;
                                }
                            }
                        }
                        if (!el) return false;
                        el.__browsonAllowKeyboard = true;
                        window.__browsonAutofillDismissed = true;
                        window.__browsonAutofillBarVisible = false;
                        window.__browsonLastLoginInput = el;
                        try { el.focus({ preventScroll: false }); } catch (e) { el.focus(); }
                        return true;
                    } catch (e) {
                        return false;
                    }
                };

                var lastTapEl = null;
                var lastTapTime = 0;

                function handleLoginFieldInteraction(e) {
                    if (window.__browsonLoginCaptureEnabled === false) return;
                    var target = e && e.target;
                    if (!isLoginAutofillField(target)) return;
                    var now = Date.now();
                    if (window.__browsonHasAutofillForSite && !window.__browsonAutofillDismissed && !target.__browsonAllowKeyboard) {
                        var isSecondTapOnSameField =
                            e.type === 'click' &&
                            window.__browsonAutofillBarVisible &&
                            window.__browsonLastLoginInput === target &&
                            (now - window.__browsonAutofillShownAt) > 250;
                        if (isSecondTapOnSameField) {
                            target.__browsonAllowKeyboard = true;
                            window.__browsonAutofillDismissed = true;
                            window.__browsonAutofillBarVisible = false;
                            window.__browsonLastLoginInput = target;
                            try { target.focus({ preventScroll: false }); } catch (err) { target.focus(); }
                            notifyLoginFieldTapped(target, true);
                            return;
                        }
                        window.__browsonLastLoginInput = target;
                        if (e.cancelable) e.preventDefault();
                        if (e.type === 'focusin' || document.activeElement === target) {
                            try { target.blur(); } catch (err) {}
                        }
                        if (target === lastTapEl && (now - lastTapTime) < 250) {
                            return;
                        }
                        lastTapEl = target;
                        lastTapTime = now;
                        if (!window.__browsonAutofillBarVisible) {
                            window.__browsonAutofillShownAt = now;
                        }
                        notifyLoginFieldTapped(target, false);
                        return;
                    }
                    if (e.type === 'click') {
                        window.__browsonLastLoginInput = target;
                        if (target === lastTapEl && (now - lastTapTime) < 250) {
                            return;
                        }
                        lastTapEl = target;
                        lastTapTime = now;
                        notifyLoginFieldTapped(target, true);
                    }
                }

                document.addEventListener('mousedown', handleLoginFieldInteraction, true);
                document.addEventListener('focusin', handleLoginFieldInteraction, true);
                document.addEventListener('click', handleLoginFieldInteraction, true);

                document.addEventListener('keydown', function(e) {
                    if (!e || e.key !== 'Enter') return;
                    var target = e.target;
                    var form = (target && target.form) || document;
                    findActiveUserValue(form);
                    tryCapture(form);
                }, true);
            } catch (e) {}
        })();
    """.trimIndent()

    fun buildAutofillStateSyncJs(
        hasAutofill: Boolean,
        barVisible: Boolean,
        dismissed: Boolean
    ): String = """
        (function() {
            try {
                var prevVisible = !!window.__browsonAutofillBarVisible;
                window.__browsonHasAutofillForSite = $hasAutofill;
                window.__browsonAutofillBarVisible = $barVisible;
                window.__browsonAutofillDismissed = $dismissed;
                if ($barVisible && !prevVisible) {
                    window.__browsonAutofillShownAt = Date.now();
                }
                if (!$dismissed && !$barVisible) {
                    var inputs = document.querySelectorAll('input');
                    for (var i = 0; i < inputs.length; i++) {
                        inputs[i].__browsonAllowKeyboard = false;
                    }
                }
            } catch (e) {}
        })();
    """.trimIndent()

    fun buildFocusLastLoginFieldJs(): String = """
        (function() {
            try {
                if (typeof window.__browsonFocusLastLoginField === 'function') {
                    return window.__browsonFocusLastLoginField();
                }
                return false;
            } catch (e) {
                return false;
            }
        })();
    """.trimIndent()

    fun buildDetectLoginFormJs(): String = """
        (function() {
            try {
                var pw = document.querySelectorAll('input[type="password"], input[autocomplete="current-password"]').length > 0;
                var emailOrUser = false;
                var inputs = document.querySelectorAll('input');
                for (var i = 0; i < inputs.length; i++) {
                    var el = inputs[i];
                    if (el.disabled) continue;
                    var st = window.getComputedStyle(el);
                    if (st && (st.display === 'none' || st.visibility === 'hidden')) continue;
                    var t = (el.type || 'text').toLowerCase();
                    if (t === 'email') { emailOrUser = true; break; }
                    var hint = ((el.name || '') + ' ' + (el.id || '') + ' ' +
                        (el.autocomplete || '') + ' ' + (el.getAttribute('aria-label') || '') + ' ' +
                        (el.placeholder || '')).toLowerCase();
                    if ((t === 'text' || t === 'tel') &&
                        /(email|user|login|account|identifier|phone|handle|username)/.test(hint)) {
                        emailOrUser = true;
                        break;
                    }
                }
                return JSON.stringify({ hasPasswordField: pw, hasUsernameField: emailOrUser });
            } catch (e) {
                return '';
            }
        })();
    """.trimIndent()

    fun buildAutofillLoginJs(username: String, password: String): String {
        val quotedUser = JSONObject.quote(username)
        val quotedPass = JSONObject.quote(password)
        return """
            (function() {
                try {
                    var uVal = $quotedUser;
                    var pVal = $quotedPass;
                    window.__browsonAutofillBarVisible = false;
                    window.__browsonAutofillDismissed = true;
                    var valueSetter = Object.getOwnPropertyDescriptor(window.HTMLInputElement.prototype, 'value').set;
                    function setNativeValue(input, val) {
                        if (!input || !val) return;
                        try {
                            input.focus({ preventScroll: true });
                        } catch (e) {
                            input.focus();
                        }
                        if (valueSetter) {
                            valueSetter.call(input, val);
                        } else {
                            input.value = val;
                        }
                        input.dispatchEvent(new Event('input', { bubbles: true }));
                        input.dispatchEvent(new Event('change', { bubbles: true }));
                    }
                    function isVisible(el) {
                        if (!el || el.disabled) return false;
                        var s = window.getComputedStyle(el);
                        return s && s.display !== 'none' && s.visibility !== 'hidden';
                    }
                    var inputs = document.querySelectorAll('input');
                    var userEl = null;
                    var passEl = null;
                    for (var i = 0; i < inputs.length; i++) {
                        var el = inputs[i];
                        if (!isVisible(el)) continue;
                        var t = (el.type || 'text').toLowerCase();
                        if (!passEl && (t === 'password' || (el.autocomplete || '').toLowerCase() === 'current-password')) {
                            passEl = el;
                            continue;
                        }
                        if (!userEl && (t === 'email' || t === 'text' || t === 'tel')) {
                            var hint = ((el.name || '') + ' ' + (el.id || '') + ' ' +
                                (el.autocomplete || '') + ' ' + (el.placeholder || '') + ' ' +
                                (el.getAttribute('aria-label') || '')).toLowerCase();
                            if (t === 'email' || /(email|user|login|account|identifier|phone|handle|username)/.test(hint) || !passEl) {
                                userEl = el;
                            }
                        }
                    }
                    if (userEl) setNativeValue(userEl, uVal);
                    if (passEl) setNativeValue(passEl, pVal);
                    if (passEl) { try { passEl.blur(); } catch (e) {} }
                    else if (userEl) { try { userEl.blur(); } catch (e) {} }
                } catch (e) {}
            })();
        """.trimIndent()
    }
}
