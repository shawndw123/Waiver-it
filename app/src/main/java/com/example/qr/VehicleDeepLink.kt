package com.example.qr

import android.content.Intent
import java.net.URI
import java.net.URLDecoder
import java.net.URLEncoder

/**
 * Builds and parses deep-link URIs embedded in vehicle QR codes so Android and iOS
 * default camera apps recognize them as tappable HTTPS links, automatically open
 * Waiver It directly to the scanned vehicle, and keep stored QR codes human-readable.
 */
object VehicleDeepLink {
    const val SCHEME = "waiverit"
    const val HOST = "vehicle"
    const val WEB_SCHEME = "https"
    const val WEB_HOST = "shawndw123.github.io"
    const val WEB_PATH_PREFIX = "/Waiver-it/vehicle"
    const val PARAM_CODE = "code"
    private const val MAX_CODE_LENGTH = 128

    /**
     * Converts a vehicle QR code identifier (e.g. `WIT-NR4821`) into a camera-scannable
     * HTTPS deep-link URI (`https://shawndw123.github.io/Waiver-it/vehicle/?code=WIT-NR4821`).
     */
    fun buildUri(qrCode: String): String {
        val code = extractCode(qrCode)
        if (code.isEmpty()) return ""
        val encoded = URLEncoder.encode(code, "UTF-8").replace("+", "%20")
        return "$WEB_SCHEME://$WEB_HOST$WEB_PATH_PREFIX/?$PARAM_CODE=$encoded"
    }

    /**
     * Builds the custom-scheme app URI (`waiverit://vehicle?code=...`) used for
     * Android Intent handoffs and backward compatibility.
     */
    fun buildAppUri(qrCode: String): String {
        val code = extractCode(qrCode)
        if (code.isEmpty()) return ""
        val encoded = URLEncoder.encode(code, "UTF-8").replace("+", "%20")
        return "$SCHEME://$HOST?$PARAM_CODE=$encoded"
    }

    /**
     * Safely extracts a sanitized vehicle QR code from:
     * - A Waiver It HTTPS deep-link (`https://shawndw123.github.io/Waiver-it/vehicle/?code=...`),
     * - A legacy Waiver It app URI (`waiverit://vehicle?code=...` or `waiverit://vehicle/<code...>`), or
     * - A plain QR sticker string (e.g. `WIT-NR4821`).
     *
     * Returns an empty string if the input is blank, uses a disallowed URI scheme/host,
     * or is a malformed Waiver It deep-link URI.
     */
    fun extractCode(rawText: String): String {
        val trimmed = rawText.trim()
        if (trimmed.isEmpty()) return ""

        if (isSupportedUriPrefix(trimmed)) {
            return parseDeepLinkUri(trimmed)
        }

        if (hasDisallowedScheme(trimmed)) {
            return ""
        }

        return sanitizeCode(trimmed)
    }

    /**
     * Extracts a validated vehicle QR code from an incoming Android `ACTION_VIEW` deep-link Intent.
     * Strictly allowlists only Waiver It HTTPS links and `waiverit://vehicle` URIs.
     */
    fun extractFromIntent(intent: Intent?): String? {
        if (intent?.action != Intent.ACTION_VIEW) return null
        val uriString = intent.dataString?.trim().orEmpty()
        if (uriString.isEmpty()) return null
        val code = parseDeepLinkUri(uriString)
        return code.takeIf { it.isNotEmpty() }
    }

    /**
     * Strictly parses a deep-link URI string without accepting plain unformatted text.
     */
    fun parseDeepLinkUri(uriString: String): String {
        val parsed = try {
            URI(uriString.trim())
        } catch (_: Exception) {
            return ""
        }

        if (parsed.userInfo != null) return ""

        val scheme = parsed.scheme ?: return ""
        return when {
            SCHEME.equals(scheme, ignoreCase = true) -> parseLegacyAppUri(parsed)
            WEB_SCHEME.equals(scheme, ignoreCase = true) -> parseHttpsWebUri(parsed)
            else -> ""
        }
    }

    private fun parseLegacyAppUri(parsed: URI): String {
        if (!HOST.equals(parsed.host, ignoreCase = true)) return ""
        if (parsed.port != -1) return ""

        extractQueryCode(parsed.rawQuery)?.let { return it }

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

    private fun parseHttpsWebUri(parsed: URI): String {
        if (!WEB_HOST.equals(parsed.host, ignoreCase = true)) return ""
        if (parsed.port != -1 && parsed.port != 443) return ""

        val rawPath = parsed.rawPath.orEmpty()
        val isExactVehiclePath = rawPath.equals(WEB_PATH_PREFIX, ignoreCase = true)
        val isUnderVehiclePath = rawPath.startsWith("$WEB_PATH_PREFIX/", ignoreCase = true)
        if (!isExactVehiclePath && !isUnderVehiclePath) return ""

        extractQueryCode(parsed.rawQuery)?.let { return it }

        if (isUnderVehiclePath) {
            val remainder = rawPath.substring(WEB_PATH_PREFIX.length)
                .trim('/')
                .substringBefore('/')
            if (remainder.isNotBlank() && !remainder.equals("index.html", ignoreCase = true)) {
                val decoded = safeUrlDecode(remainder)
                val sanitized = sanitizeCode(decoded)
                if (sanitized.isNotEmpty()) return sanitized
            }
        }

        return ""
    }

    private fun extractQueryCode(rawQuery: String?): String? {
        if (rawQuery.isNullOrEmpty()) return null
        val codeParam = rawQuery
            .split("&")
            .mapNotNull { pair ->
                val idx = pair.indexOf('=')
                if (idx <= 0) null
                else pair.substring(0, idx) to pair.substring(idx + 1)
            }
            .firstOrNull { (key, _) -> key.equals(PARAM_CODE, ignoreCase = true) }
            ?.second

        if (codeParam.isNullOrBlank()) return null
        val decoded = safeUrlDecode(codeParam)
        val sanitized = sanitizeCode(decoded)
        return sanitized.takeIf { it.isNotEmpty() }
    }

    private fun isSupportedUriPrefix(value: String): Boolean {
        return value.startsWith("$SCHEME://", ignoreCase = true) ||
            value.startsWith("https://", ignoreCase = true) ||
            value.startsWith("http://", ignoreCase = true)
    }

    private fun hasDisallowedScheme(value: String): Boolean {
        return value.startsWith("javascript:", ignoreCase = true) ||
            value.startsWith("data:", ignoreCase = true) ||
            value.startsWith("vbscript:", ignoreCase = true) ||
            value.startsWith("file:", ignoreCase = true) ||
            value.startsWith("intent:", ignoreCase = true)
    }

    private fun safeUrlDecode(value: String): String {
        return try {
            URLDecoder.decode(value, "UTF-8")
        } catch (_: Exception) {
            value
        }
    }

    private fun sanitizeCode(raw: String): String {
        val cleaned = raw
            .replace(Regex("[\\p{Cntrl}]"), "")
            .trim()
            .take(MAX_CODE_LENGTH)
        if (hasDisallowedScheme(cleaned)) return ""
        return cleaned
    }
}
