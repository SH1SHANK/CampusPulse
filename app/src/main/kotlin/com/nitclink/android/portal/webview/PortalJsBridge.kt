package com.nitclink.android.portal.webview

import android.webkit.JavascriptInterface

interface PortalEventListener {
    fun onFormDetected()
    fun onAlreadyAuthenticated()
    fun onCaptchaDetected()
    fun onAuthError(error: String)
    fun onSubmissionInitiated()
}

class PortalJsBridge(
    private val listener: PortalEventListener
) {
    companion object {
        const val INTERFACE_NAME = "NitcBridge"

        fun getInjectionScript(user: String, pass: String): String {
            // Escapes for safe JS string injection
            val safeUser = user.replace("\\", "\\\\").replace("\"", "\\\"")
            val safePass = pass.replace("\\", "\\\\").replace("\"", "\\\"")

            return """
            (function() {
                try {
                    // 1. Check for already authenticated session
                    var logoutEl = document.querySelector('#logout, button[name="logout"], input[value*="Logout" i], a[href*="logout" i]');
                    var bodyText = (document.body ? document.body.innerText : "").toLowerCase();
                    if (logoutEl || bodyText.indexOf("you are logged in") !== -1 || bodyText.indexOf("keep this window open") !== -1) {
                        window.NitcBridge.onAlreadyAuthenticated();
                        return;
                    }

                    // 2. Check for interactive challenges (CAPTCHA / OTP)
                    var captchaEl = document.querySelector('input[name*="captcha" i], [id*="captcha" i], input[name*="otp" i]');
                    if (captchaEl) {
                        window.NitcBridge.onCaptchaDetected();
                        return;
                    }

                    // 3. Check for previous error banner
                    var errorEl = document.querySelector('.error, #error, #error-message, .alert, #message');
                    if (errorEl && errorEl.innerText.trim().length > 3) {
                        window.NitcBridge.onAuthError(errorEl.innerText.trim());
                        return;
                    }

                    // 4. Locate credentials form
                    var userInput = document.querySelector('#auth_user, input[name="auth_user"], input[name="username"], input[placeholder*="user" i], input[autocomplete="username"]');
                    var passInput = document.querySelector('#auth_pass, input[name="auth_pass"], input[name="password"], input[placeholder*="pass" i], input[type="password"]');
                    var submitBtn = document.querySelector('#login, input[name="accept"], button[name="accept"], button[name="login"], input[name="login"], button[type="submit"], input[type="submit"], input[value*="Login" i]');

                    if (!userInput || !passInput || !submitBtn) {
                        return;
                    }

                    window.NitcBridge.onFormDetected();

                    // Fill fields and dispatch change events
                    userInput.value = "$safeUser";
                    userInput.dispatchEvent(new Event('input', { bubbles: true }));
                    userInput.dispatchEvent(new Event('change', { bubbles: true }));

                    passInput.value = "$safePass";
                    passInput.dispatchEvent(new Event('input', { bubbles: true }));
                    passInput.dispatchEvent(new Event('change', { bubbles: true }));

                    window.NitcBridge.onSubmissionInitiated();

                    setTimeout(function() {
                        if (submitBtn.form && typeof submitBtn.form.requestSubmit === 'function') {
                            submitBtn.form.requestSubmit(submitBtn);
                        } else {
                            submitBtn.click();
                        }
                    }, 200);

                } catch(e) {
                    console.error("NITC Link Bridge Error: " + e);
                }
            })();
            """.trimIndent()
        }
    }

    @JavascriptInterface
    fun onFormDetected() {
        listener.onFormDetected()
    }

    @JavascriptInterface
    fun onAlreadyAuthenticated() {
        listener.onAlreadyAuthenticated()
    }

    @JavascriptInterface
    fun onCaptchaDetected() {
        listener.onCaptchaDetected()
    }

    @JavascriptInterface
    fun onAuthError(error: String) {
        listener.onAuthError(error)
    }

    @JavascriptInterface
    fun onSubmissionInitiated() {
        listener.onSubmissionInitiated()
    }
}
