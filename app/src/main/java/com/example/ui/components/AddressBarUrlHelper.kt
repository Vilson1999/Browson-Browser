package com.example.ui.components

import android.net.http.SslError
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import com.example.webview.SystemWebViewEngine

/**
 * Styles the URL so the registered host stands out boldly while the scheme, path,
 * query, and fragment remain subtly dimmed, keeping the exact original text string intact.
 */
fun buildHighlightedUrlAnnotatedString(
    url: String,
    hostColor: Color,
    mutedColor: Color
): AnnotatedString {
    if (url.isBlank()) return AnnotatedString("")
    val schemeSep = url.indexOf("://")
    if (schemeSep <= 0) {
        return AnnotatedString(url, SpanStyle(color = hostColor))
    }
    val scheme = url.substring(0, schemeSep).lowercase()
    if (scheme != "http" && scheme != "https") {
        return AnnotatedString(url, SpanStyle(color = hostColor))
    }
    val authorityStart = schemeSep + 3
    if (authorityStart >= url.length) {
        return AnnotatedString(url, SpanStyle(color = hostColor))
    }
    val authorityEnd = url.indexOfAny(charArrayOf('/', '?', '#'), startIndex = authorityStart)
        .let { if (it == -1) url.length else it }
    val authority = url.substring(authorityStart, authorityEnd)
    val atIdx = authority.lastIndexOf('@')
    val hostStartInAuthority = if (atIdx != -1) atIdx + 1 else 0
    val hostStart = authorityStart + hostStartInAuthority

    val hostEnd = if (hostStart < authorityEnd && url[hostStart] == '[') {
        val closeBracket = url.indexOf(']', startIndex = hostStart)
        if (closeBracket in hostStart until authorityEnd) closeBracket + 1 else authorityEnd
    } else {
        val colonIdx = url.indexOf(':', startIndex = hostStart)
        if (colonIdx in hostStart until authorityEnd) colonIdx else authorityEnd
    }

    if (hostStart >= hostEnd) {
        return AnnotatedString(url, SpanStyle(color = hostColor))
    }

    return buildAnnotatedString {
        append(url)
        addStyle(
            style = SpanStyle(color = mutedColor, fontWeight = FontWeight.Normal),
            start = 0,
            end = url.length
        )
        addStyle(
            style = SpanStyle(color = hostColor, fontWeight = FontWeight.SemiBold),
            start = hostStart,
            end = hostEnd
        )
    }
}

/**
 * Extracts a single-line navigable URL from clipboard contents when valid, or null otherwise.
 */
fun extractClipboardNavigableUrl(rawClipboard: String?): String? {
    val firstLine = rawClipboard
        ?.lineSequence()
        ?.map { it.trim() }
        ?.firstOrNull { it.isNotEmpty() }
        ?.takeIf { it.length <= 2048 }
        ?: return null
    return firstLine.takeIf { SystemWebViewEngine.isValidWebsite(it) }
}

/**
 * Maps WebView SslError primary error codes to clear human-readable diagnostics.
 */
fun describeSslError(error: SslError?): String {
    return when (error?.primaryError) {
        SslError.SSL_EXPIRED -> "SSL certificate has expired"
        SslError.SSL_IDMISMATCH -> "Certificate hostname mismatch (domain does not match certificate)"
        SslError.SSL_NOTYETVALID -> "SSL certificate is not yet valid (check device date/time)"
        SslError.SSL_UNTRUSTED -> "Certificate authority is not trusted"
        SslError.SSL_DATE_INVALID -> "SSL certificate date is invalid"
        SslError.SSL_INVALID -> "Invalid SSL/TLS certificate"
        else -> "Secure connection failed (SSL certificate error)"
    }
}
