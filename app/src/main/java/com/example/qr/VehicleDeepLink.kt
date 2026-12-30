package com.example.qr

import android.content.Intent
import java.net.URI
import java.net.URLDecoder
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.security.MessageDigest

/**
 * Builds and parses deep-link URIs embedded in vehicle QR codes and normalizes
 * pre-existing physical vehicle QR stickers (plain IDs, VINs, third-party URLs,
 * legacy Waiver It links, or oversized payloads) so every assigned vehicle works
 * with both in-app scanning and camera-ready HTTPS QR cards.
 */
object VehicleDeepLink {
    const val SCHEME = "waiverit"
    const val HOST = "vehicle"
    const val WEB_SCHEME = "https"
    const val WEB_HOST = "shawndw123.github.io"
    const val WEB_REPO_PREFIX = "/Waiver-it"
    const val WEB_PATH_PREFIX = "/Waiver-it/vehicle"
    const val PARAM_CODE = "code"
    const val MAX_CODE_LENGTH = 128
    private const val OVERSIZED_PREFIX = "EXT-"

    /**
     * Converts a vehicle QR code identifier (e.g. `WIT-NR4821` or an assigned third-party
     * sticker payload) into a camera-scannable HTTPS deep-link URI:
     * `https://shawndw123.github.io/Waiver-it/vehicle/?code=...`.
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
     * Normalizes an in-app scanned QR sticker or typed vehicle QR value into a clean,
     * Firestore-safe vehicle identifier (1..128 characters):
     * - Waiver It HTTPS deep links (`https://shawndw123.github.io/Waiver-it/vehicle/?code=...`)
     *   and legacy app URIs (`waiverit://vehicle?code=...`) are unwrapped to their inner code.
     * - Any other safe physical sticker payload (plain unit IDs, VINs, serials, or third-party
     *   `http://` / `https://` URLs) is preserved verbatim up to 128 characters, or mapped to a
     *   deterministic `EXT-<24-hex>` fingerprint when longer than 128 characters.
     * - Unsafe executable schemes (`javascript:`, `data:`, `vbscript:`, `file:`, `intent:`) and
     *   malformed Waiver It links return an empty string.
     */
    fun extractCode(rawText: String): String {
        val trimmed = rawText.trim()
        if (trimmed.isEmpty()) return ""
        if (hasDisallowedScheme(trimmed)) return ""

        if (trimmed.startsWith("$SCHEME://", ignoreCase = true)) {
            return parseDeepLinkUri(trimmed)
        }

        if (isWaiverItWebLink(trimmed)) {
            return parseDeepLinkUri(trimmed)
        }

        return normalizeStickerPayload(trimmed)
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
     * Strictly parses an incoming Waiver It deep-link URI without accepting plain text
     * or arbitrary third-party hosts.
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

    private fun isWaiverItWebLink(value: String): Boolean {
        if (!value.startsWith("https://", ignoreCase = true) &&
            !value.startsWith("http://", ignoreCase = true)
        ) {
            return false
        }
        val parsed = try {
            URI(value)
        } catch (_: Exception) {
            return false
        }
        if (!WEB_HOST.equals(parsed.host, ignoreCase = true)) return false
        val path = parsed.rawPath.orEmpty()
        return path.equals(WEB_REPO_PREFIX, ignoreCase = true) ||
            path.startsWith("$WEB_REPO_PREFIX/", ignoreCase = true)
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
            val normalized = normalizeStickerPayload(decoded)
            if (normalized.isNotEmpty()) return normalized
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
                val normalized = normalizeStickerPayload(decoded)
                if (normalized.isNotEmpty()) return normalized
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
        val normalized = normalizeStickerPayload(decoded)
        return normalized.takeIf { it.isNotEmpty() }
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

    private fun normalizeStickerPayload(raw: String): String {
        val cleaned = raw
            .replace(Regex("[\\p{Cntrl}]"), "")
            .trim()
        if (cleaned.isEmpty() || hasDisallowedScheme(cleaned)) return ""
        if (cleaned.length <= MAX_CODE_LENGTH) return cleaned
        return "$OVERSIZED_PREFIX${sha256Hex(cleaned).take(24)}"
    }

    private fun sha256Hex(value: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(value.toByteArray(StandardCharsets.UTF_8))
        val sb = StringBuilder(digest.size * 2)
        for (byte in digest) {
            sb.append(String.format("%02X", byte))
        }
        return sb.toString()
    }
}
