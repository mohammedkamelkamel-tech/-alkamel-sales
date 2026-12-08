package ye.alkamel.cardsender.licensing

import android.content.Context
import android.os.Build
import android.provider.Settings
import ye.alkamel.cardsender.StorageConstants
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Locale

/**
 * Derives a deterministic, human-readable, copy-friendly 16-character Device ID
 * formatted as `XXXX-XXXX-XXXX-XXXX` locally without requiring network access
 * or dangerous runtime permissions.
 */
object DeviceIdProvider {

    private const val DOMAIN_PREFIX = "ALKAMEL-SALES-DEVICE-V2"
    private const val KEY_FALLBACK_SEED = "v2_fallback_device_seed"
    private const val KNOWN_BAD_ANDROID_ID = "9774D56D682E549C"
    private val HEX_16_REGEX = Regex("^[0-9A-F]{16}$")

    /**
     * Returns the formatted Device ID (`XXXX-XXXX-XXXX-XXXX`) for this device.
     * Uses Android's per-app-signing-key `Settings.Secure.ANDROID_ID` combined
     * with stable hardware descriptors so it survives app restarts, reboots, and
     * reinstalls on the same device while staying unique per device.
     */
    fun getDeviceId(context: Context): String {
        val app = context.applicationContext
        val rawAndroidId = runCatching {
            Settings.Secure.getString(app.contentResolver, Settings.Secure.ANDROID_ID)
        }.getOrNull()?.trim().orEmpty()

        val hardwareSeed = if (isUsableAndroidId(rawAndroidId)) {
            rawAndroidId.uppercase(Locale.US)
        } else {
            getOrCreateFallbackSeed(app)
        }

        val brand = Build.BRAND.orEmpty().trim().uppercase(Locale.US)
        val model = Build.MODEL.orEmpty().trim().uppercase(Locale.US)
        val manufacturer = Build.MANUFACTURER.orEmpty().trim().uppercase(Locale.US)
        return deriveFromSeed(
            hardwareSeed = hardwareSeed,
            brand = brand,
            model = model,
            manufacturer = manufacturer
        )
    }

    /**
     * Pure deterministic derivation function exposed for unit testing across
     * distinct virtual devices.
     */
    fun deriveFromSeed(
        hardwareSeed: String,
        brand: String = "",
        model: String = "",
        manufacturer: String = ""
    ): String {
        val material = "$DOMAIN_PREFIX|${hardwareSeed.trim().uppercase(Locale.US)}|$manufacturer|$brand|$model"
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(material.toByteArray(Charsets.UTF_8))
        val compactHex = digest.take(8).joinToString("") { "%02X".format(Locale.US, it) }
        return formatDeviceId(compactHex)
    }

    /**
     * Normalizes a Device ID string by removing whitespace/hyphens and uppercasing.
     * Returns null if it does not represent a valid 16-hex-character Device ID.
     */
    fun normalizeCompact(rawDeviceId: String): String? {
        val cleaned = rawDeviceId
            .trim()
            .uppercase(Locale.US)
            .replace(Regex("[\\s\\-–—_]+"), "")
        return if (HEX_16_REGEX.matches(cleaned)) cleaned else null
    }

    /**
     * Formats a 16-character hex Device ID into `XXXX-XXXX-XXXX-XXXX`.
     */
    fun formatDeviceId(rawOrCompact: String): String {
        val compact = normalizeCompact(rawOrCompact)
            ?: rawOrCompact.trim().uppercase(Locale.US)
        return if (compact.length == 16 && HEX_16_REGEX.matches(compact)) {
            compact.chunked(4).joinToString("-")
        } else {
            compact
        }
    }

    private fun isUsableAndroidId(value: String): Boolean {
        if (value.length < 4) return false
        val upper = value.uppercase(Locale.US)
        if (upper == "UNKNOWN" || upper == "NULL" || upper == KNOWN_BAD_ANDROID_ID) return false
        if (upper.all { it == '0' }) return false
        return true
    }

    private fun getOrCreateFallbackSeed(app: Context): String {
        val prefs = app.getSharedPreferences(StorageConstants.PREF_LICENSE, Context.MODE_PRIVATE)
        val existing = prefs.getString(KEY_FALLBACK_SEED, null)
        if (!existing.isNullOrBlank()) return existing
        val randomBytes = ByteArray(16)
        SecureRandom().nextBytes(randomBytes)
        val generated = "FB-" + randomBytes.joinToString("") { "%02X".format(Locale.US, it) }
        prefs.edit().putString(KEY_FALLBACK_SEED, generated).commit()
        return generated
    }
}
