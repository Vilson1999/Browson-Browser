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
                } catch (e) {}
            })();
        """.trimIndent()
    }
}
