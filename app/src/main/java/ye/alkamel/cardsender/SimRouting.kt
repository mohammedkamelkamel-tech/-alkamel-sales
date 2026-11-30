package ye.alkamel.cardsender

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.telephony.SmsManager
import android.telephony.SubscriptionInfo
import android.telephony.SubscriptionManager
import android.telephony.TelephonyManager
import androidx.core.content.ContextCompat

/**
 * Result of resolving an Android subscriptionId for an explicitly requested SIM slot (SIM 1 or SIM 2).
 * [isValid] is true only when [errorMessage] is null.
 */
data class SimResolutionResult(
    val sim: Int,
    val subscriptionId: Int,
    val matchedActiveSim: Boolean,
    val errorMessage: String? = null
) {
    val isValid: Boolean get() = errorMessage == null
}

/**
 * Single source of truth for SIM 1 (slot 0) and SIM 2 (slot 1) routing across all incoming
 * and outgoing SMS flows (Quick Send, Transfers, Auto Wallets, Loans, Reward Gifts, Notices).
 *
 * Guarantees:
 * - SIM 1 strictly maps to simSlotIndex == 0; SIM 2 strictly maps to simSlotIndex == 1.
 * - Never silently falls back to the opposite SIM when the system default SMS SIM differs
 *   from the explicitly requested SIM.
 * - Uses modern API 31+ SmsManager.createForSubscriptionId(subId) with pre-API 31 fallback.
 */
object SimRouting {
    const val SIM1 = 1
    const val SIM2 = 2

    private val SUBSCRIPTION_ID_EXTRAS = listOf(
        SubscriptionManager.EXTRA_SUBSCRIPTION_INDEX,
        "subscription",
        "subId",
        "sub_id",
        "android.telephony.extra.SUBSCRIPTION_ID"
    )

    private val SLOT_INDEX_EXTRAS = listOf(
        "slotIndex",
        "slot",
        "slot_id",
        "simSlot",
        "phone",
        "com.android.phone.extra.slot"
    )

    fun normalizeSim(sim: Int): Int = if (sim == SIM2) SIM2 else SIM1

    fun slotIndexForSim(sim: Int): Int = if (normalizeSim(sim) == SIM2) 1 else 0

    fun simFromSlotIndex(slot: Int): Int? = when (slot) {
        0 -> SIM1
        1 -> SIM2
        else -> null
    }

    fun hasPhoneStatePermission(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.READ_PHONE_STATE) ==
            PackageManager.PERMISSION_GRANTED

    /** Extracts a positive/valid subscriptionId from an incoming SMS_RECEIVED intent across Android & OEMs. */
    fun subscriptionIdFromIntent(intent: Intent): Int? {
        val extras = intent.extras ?: return null
        for (key in SUBSCRIPTION_ID_EXTRAS) {
            if (!extras.containsKey(key)) continue
            val value = readIntExtraCompat(extras.get(key)) ?: continue
            if (value != SubscriptionManager.INVALID_SUBSCRIPTION_ID && value >= 0) {
                return value
            }
        }
        return null
    }

    /** Resolves SIM1/SIM2 from an incoming intent using context-backed SubscriptionManager first. */
    fun simFromIntent(context: Context, intent: Intent): Int? {
        val subId = subscriptionIdFromIntent(intent)
        if (subId != null) {
            simFromSubscriptionId(context, subId)?.let { return it }
        }
        return simFromIntent(intent)
    }

    /** Backward-compatible overload without Context; resolves subscription slot then standard 0-based slot extras. */
    fun simFromIntent(intent: Intent): Int? {
        val subId = subscriptionIdFromIntent(intent)
        if (subId != null) {
            val slot = staticSlotIndexForSubscription(subId)
            simFromSlotIndex(slot)?.let { return it }
        }
        val extras = intent.extras ?: return null
        for (key in SLOT_INDEX_EXTRAS) {
            if (!extras.containsKey(key)) continue
            val slot = readIntExtraCompat(extras.get(key)) ?: continue
            simFromSlotIndex(slot)?.let { return it }
        }
        // Only consult OEM "sim_id" when no subscription extra was present, because some OEMs
        // store a 1-based subscription ID in sim_id.
        if (subId == null && extras.containsKey("sim_id")) {
            val legacySlot = readIntExtraCompat(extras.get("sim_id"))
            if (legacySlot != null) {
                simFromSlotIndex(legacySlot)?.let { return it }
            }
        }
        return null
    }

    /** Maps a known Android subscriptionId back to SIM1 (slot 0) or SIM2 (slot 1), or null if unknown. */
    @SuppressLint("MissingPermission")
    fun simFromSubscriptionId(context: Context, subscriptionId: Int): Int? {
        if (subscriptionId == SubscriptionManager.INVALID_SUBSCRIPTION_ID || subscriptionId < 0) return null
        if (hasPhoneStatePermission(context)) {
            val subMgr = context.getSystemService(Context.TELEPHONY_SUBSCRIPTION_SERVICE) as? SubscriptionManager
            if (subMgr != null) {
                runCatching {
                    subMgr.getActiveSubscriptionInfo(subscriptionId)?.let { info ->
                        simFromSlotIndex(info.simSlotIndex)?.let { return it }
                    }
                    subMgr.activeSubscriptionInfoList?.firstOrNull { it.subscriptionId == subscriptionId }?.let { info ->
                        simFromSlotIndex(info.simSlotIndex)?.let { return it }
                    }
                }
            }
        }
        val staticSlot = staticSlotIndexForSubscription(subscriptionId)
        return simFromSlotIndex(staticSlot)
    }

    /**
     * Resolves the exact Android subscriptionId for an explicitly chosen SIM (SIM1 -> slot 0, SIM2 -> slot 1).
     * Never silently falls back to the opposite SIM if the device's default SMS SIM is on the other slot.
     */
    @SuppressLint("MissingPermission")
    fun resolveSubscriptionForSim(context: Context, requestedSim: Int): SimResolutionResult {
        val sim = normalizeSim(requestedSim)
        val targetSlot = slotIndexForSim(sim)

        // 1) Primary: Query active subscriptions directly by simSlotIndex (requires READ_PHONE_STATE).
        val activeList = activeSubscriptionsOrNull(context)
        if (activeList != null) {
            val directMatch = findSubscriptionForSlot(context, activeList, targetSlot)
            if (directMatch != null) {
                return SimResolutionResult(
                    sim = sim,
                    subscriptionId = directMatch.subscriptionId,
                    matchedActiveSim = true
                )
            }
            if (activeList.isNotEmpty()) {
                // Real device has active SIM(s), but the requested slot has NO active SIM.
                // Never silently send from the other SIM!
                return SimResolutionResult(
                    sim = sim,
                    subscriptionId = SubscriptionManager.INVALID_SUBSCRIPTION_ID,
                    matchedActiveSim = false,
                    errorMessage = "الشريحة ${label(sim)} غير نشطة أو غير مدرجة حالياً؛ تم إيقاف الإرسال لمنع الإرسال من الشريحة الأخرى"
                )
            }
        }

        // 2) Secondary: Inspect system default SMS subscriptionId, strictly verifying its slot index.
        val defaultSubId = runCatching { SubscriptionManager.getDefaultSmsSubscriptionId() }
            .getOrDefault(SubscriptionManager.INVALID_SUBSCRIPTION_ID)
        val defaultSlot = if (defaultSubId != SubscriptionManager.INVALID_SUBSCRIPTION_ID && defaultSubId >= 0) {
            staticSlotIndexForSubscription(defaultSubId)
        } else {
            -1
        }

        if (defaultSubId != SubscriptionManager.INVALID_SUBSCRIPTION_ID && defaultSubId >= 0) {
            if (defaultSlot == targetSlot) {
                return SimResolutionResult(
                    sim = sim,
                    subscriptionId = defaultSubId,
                    matchedActiveSim = true
                )
            }
            if (defaultSlot == 0 || defaultSlot == 1) {
                // Default SMS SIM is explicitly known to be the OPPOSITE slot!
                val otherLabel = label(simFromSlotIndex(defaultSlot) ?: SIM2)
                return SimResolutionResult(
                    sim = sim,
                    subscriptionId = SubscriptionManager.INVALID_SUBSCRIPTION_ID,
                    matchedActiveSim = false,
                    errorMessage = "يلزم منح صلاحية «الهاتف» لتحديد ${label(sim)} بدقة ومنع الإرسال من الشريحة الافتراضية ($otherLabel)"
                )
            }
        }

        // 3) Dual-SIM safety guard: if READ_PHONE_STATE is missing on a multi-SIM device, refuse to guess.
        if (!hasPhoneStatePermission(context) && isMultiSimDevice(context)) {
            return SimResolutionResult(
                sim = sim,
                subscriptionId = SubscriptionManager.INVALID_SUBSCRIPTION_ID,
                matchedActiveSim = false,
                errorMessage = "يلزم منح صلاحية «الهاتف» (قراءة حالة الشرائح) لاختيار ${label(sim)} بدقة"
            )
        }

        // 4) Single-SIM / test environment fallback (no active dual-SIM conflict).
        val fallbackSubId = if (defaultSubId != SubscriptionManager.INVALID_SUBSCRIPTION_ID && defaultSubId >= 0) {
            defaultSubId
        } else {
            SubscriptionManager.INVALID_SUBSCRIPTION_ID
        }
        return SimResolutionResult(
            sim = sim,
            subscriptionId = fallbackSubId,
            matchedActiveSim = false
        )
    }

    /**
     * Verifies and resolves the exact subscriptionId to use right before dispatching an SMS for [requestedSim].
     * If [providedSubscriptionId] is invalid or points to the WRONG slot, re-resolves from active SIMs
     * instead of sending on the wrong SIM.
     */
    fun resolveForSending(
        context: Context,
        requestedSim: Int,
        providedSubscriptionId: Int
    ): SimResolutionResult {
        val sim = normalizeSim(requestedSim)
        val targetSlot = slotIndexForSim(sim)
        val activeList = activeSubscriptionsOrNull(context)

        // When active SIM info is available, ALWAYS verify against the real active slot mapping.
        if (!activeList.isNullOrEmpty()) {
            val matchingProvided = activeList.firstOrNull {
                it.subscriptionId == providedSubscriptionId && it.simSlotIndex == targetSlot
            }
            if (matchingProvided != null) {
                return SimResolutionResult(sim, matchingProvided.subscriptionId, matchedActiveSim = true)
            }
            // Provided subId was invalid, stale, or belonged to the opposite slot -> bind to targetSlot!
            val slotMatch = findSubscriptionForSlot(context, activeList, targetSlot)
            return if (slotMatch != null) {
                SimResolutionResult(sim, slotMatch.subscriptionId, matchedActiveSim = true)
            } else {
                SimResolutionResult(
                    sim = sim,
                    subscriptionId = SubscriptionManager.INVALID_SUBSCRIPTION_ID,
                    matchedActiveSim = false,
                    errorMessage = "الشريحة ${label(sim)} غير نشطة حالياً؛ تم إيقاف الإرسال لمنع الإرسال من الشريحة الأخرى"
                )
            }
        }

        // Active SIM list unavailable (permission denied or test environment).
        if (providedSubscriptionId != SubscriptionManager.INVALID_SUBSCRIPTION_ID && providedSubscriptionId >= 0) {
            val providedSlot = staticSlotIndexForSubscription(providedSubscriptionId)
            if (providedSlot == targetSlot || providedSlot < 0) {
                return SimResolutionResult(
                    sim = sim,
                    subscriptionId = providedSubscriptionId,
                    matchedActiveSim = providedSlot == targetSlot
                )
            }
            // Provided subscriptionId is proven to belong to the opposite SIM slot!
            val otherLabel = label(simFromSlotIndex(providedSlot) ?: SIM2)
            return SimResolutionResult(
                sim = sim,
                subscriptionId = SubscriptionManager.INVALID_SUBSCRIPTION_ID,
                matchedActiveSim = false,
                errorMessage = "معرّف الإرسال لا يطابق ${label(sim)} (يطابق $otherLabel)؛ يرجى منح صلاحية «الهاتف» وإعادة المحاولة"
            )
        }

        return resolveSubscriptionForSim(context, sim)
    }

    /**
     * Returns an [SmsManager] strictly bound to [subscriptionId] using API 31+ createForSubscriptionId
     * with full pre-API 31 compatibility.
     */
    @Suppress("DEPRECATION")
    fun smsManagerForSubscription(context: Context, subscriptionId: Int): SmsManager {
        if (subscriptionId != SubscriptionManager.INVALID_SUBSCRIPTION_ID && subscriptionId >= 0) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val base = context.getSystemService(SmsManager::class.java)
                if (base != null) {
                    return base.createForSubscriptionId(subscriptionId)
                }
            }
            return SmsManager.getSmsManagerForSubscriptionId(subscriptionId)
        }
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            context.getSystemService(SmsManager::class.java) ?: SmsManager.getDefault()
        } else {
            SmsManager.getDefault()
        }
    }

    @SuppressLint("MissingPermission")
    private fun activeSubscriptionsOrNull(context: Context): List<SubscriptionInfo>? {
        if (!hasPhoneStatePermission(context)) return null
        val subMgr = context.getSystemService(Context.TELEPHONY_SUBSCRIPTION_SERVICE) as? SubscriptionManager
            ?: return null
        return runCatching { subMgr.activeSubscriptionInfoList }.getOrNull()
    }

    @SuppressLint("MissingPermission")
    private fun findSubscriptionForSlot(
        context: Context,
        activeList: List<SubscriptionInfo>,
        targetSlot: Int
    ): SubscriptionInfo? {
        val subMgr = context.getSystemService(Context.TELEPHONY_SUBSCRIPTION_SERVICE) as? SubscriptionManager
        val direct = runCatching { subMgr?.getActiveSubscriptionInfoForSimSlotIndex(targetSlot) }.getOrNull()
        if (direct != null &&
            direct.simSlotIndex == targetSlot &&
            direct.subscriptionId != SubscriptionManager.INVALID_SUBSCRIPTION_ID
        ) {
            return direct
        }
        return activeList.firstOrNull {
            it.simSlotIndex == targetSlot && it.subscriptionId != SubscriptionManager.INVALID_SUBSCRIPTION_ID
        }
    }

    @Suppress("DEPRECATION")
    private fun isMultiSimDevice(context: Context): Boolean {
        val tm = context.getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager ?: return false
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                tm.activeModemCount >= 2
            } else {
                tm.phoneCount >= 2
            }
        }.getOrDefault(false)
    }

    private fun staticSlotIndexForSubscription(subscriptionId: Int): Int {
        if (subscriptionId == SubscriptionManager.INVALID_SUBSCRIPTION_ID || subscriptionId < 0) return -1
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            runCatching { SubscriptionManager.getSlotIndex(subscriptionId) }.getOrDefault(-1)
        } else {
            -1
        }
    }

    private fun readIntExtraCompat(raw: Any?): Int? = when (raw) {
        is Int -> raw
        is Long -> raw.toInt()
        is Short -> raw.toInt()
        is String -> raw.trim().toIntOrNull()
        else -> null
    }

    fun label(sim: Int): String = if (sim == SIM2) "SIM2" else "SIM1"
}
