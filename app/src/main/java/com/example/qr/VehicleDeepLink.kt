package com.example.qr

import android.content.Intent
import java.net.URI
import java.net.URLDecoder
import java.net.URLEncoder

/**
 * Builds and parses deep-link URIs embedded in vehicle QR codes so Android's default
 * camera apps (Google Camera, Lens, Samsung Camera, etc.) launch Waiver It directly
 * to the scanned vehicle while keeping stored QR codes clean and human-readable.
 */
object VehicleDeepLink {
    const val SCHEME = "waiverit"
    const val HOST = "vehicle"
    const val PARAM_CODE = "code"
    private const val MAX_CODE_LENGTH = 128

    /**
     * Converts a vehicle QR code identifier (e.g. `WIT-NR4821`) into a scannable
     * deep-link URI (`waiverit://vehicle?code=WIT-NR4821`).
     */
    fun buildUri(qrCode: String): String {
        val code = extractCode(qrCode)
        if (code.isEmpty()) return ""
        val encoded = URLEncoder.encode(code, "UTF-8").replace("+", "%20")
        return "$SCHEME://$HOST?$PARAM_CODE=$encoded"
    }

    /**
     * Safely extracts a sanitized vehicle QR code from either:
     * - A Waiver It deep-link URI (`waiverit://vehicle?code=...` or `waiverit://vehicle/<code...>`), or
     * - A plain QR sticker string (e.g. `WIT-NR4821`).
     *
     * Returns an empty string if the input is blank or is a malformed `waiverit://` URI.
     */
    fun extractCode(rawText: String): String {
        val trimmed = rawText.trim()
        if (trimmed.isEmpty()) return ""

        if (trimmed.startsWith("$SCHEME://", ignoreCase = true)) {
            return parseDeepLinkUri(trimmed)
        }

        return sanitizeCode(trimmed)
    }

    /**
     * Extracts a validated vehicle QR code from an incoming Android `ACTION_VIEW` deep-link Intent.
     */
    fun extractFromIntent(intent: Intent?): String? {
        if (intent?.action != Intent.ACTION_VIEW) return null
        val uriString = intent.dataString?.trim().orEmpty()
        if (uriString.isEmpty()) return null
        val code = parseDeepLinkUri(uriString)
        return code.takeIf { it.isNotEmpty() }
    }

    private fun parseDeepLinkUri(uriString: String): String {
        val parsed = try {
            URI(uriString)
        } catch (_: Exception) {
            return ""
        }

        if (!SCHEME.equals(parsed.scheme, ignoreCase = true)) return ""
        if (!HOST.equals(parsed.host, ignoreCase = true)) return ""

        val rawQuery = parsed.rawQuery.orEmpty()
        if (rawQuery.isNotEmpty()) {
            val codeParam = rawQuery
                .split("&")
                .mapNotNull { pair ->
                    val idx = pair.indexOf('=')
                    if (idx <= 0) null
                    else pair.substring(0, idx) to pair.substring(idx + 1)
                }
                .firstOrNull { (key, _) -> key.equals(PARAM_CODE, ignoreCase = true) }
                ?.second

            if (!codeParam.isNullOrBlank()) {
                val decoded = safeUrlDecode(codeParam)
                val sanitized = sanitizeCode(decoded)
                if (sanitized.isNotEmpty()) return sanitized
            }
        }

        val pathSegment = parsed.rawPath
            .orEmpty()
            .trim('/')
            .substringBefore('/')
        if (pathSegment.isNotBlank()) {
            val decoded = safeUrlDecode(pathSegment)
            val sanitized = sanitizeCode(decoded)
            if (sanitized.isNotEmpty()) return sanitized
        }

        return ""
    }

    private fun safeUrlDecode(value: String): String {
        return try {
            URLDecoder.decode(value, "UTF-8")
        } catch (_: Exception) {
            value
        }
    }

    private fun sanitizeCode(raw: String): String {
        return raw
            .replace(Regex("[\\p{Cntrl}]"), "")
            .trim()
            .take(MAX_CODE_LENGTH)
    }
}
