package com.dianet.networkprint.runtime

import com.dianet.core.db.CardPriceRow
import com.dianet.core.db.DeletedCardEntity
import com.dianet.core.db.DiaCoreContract
import com.dianet.core.db.ExpiredCardEntity
import com.dianet.core.db.Money
import com.dianet.core.mikrotik.UmProfile
import com.dianet.core.mikrotik.UmUser

class CardInfo(
    val profileName: String,
    val priceCents: Long,
    val posName: String?,
    val batchId: Long?,
    val limitBytes: Long,
    val limitUptimeSec: Long,
    val validitySec: Long
)

/** Resolves profile/price/limits of a router card using OUR records first (price at creation time), router data second. */
fun resolveInfo(u: UmUser, profiles: Map<String, UmProfile>, priceMap: Map<String, CardPriceRow>): CardInfo {
    val row = priceMap[u.username.lowercase()]
    val profileName = row?.profileName?.takeIf { it.isNotBlank() } ?: u.actualProfile
    val p = profiles[profileName] ?: profiles[u.actualProfile]
    return CardInfo(
        profileName = profileName,
        priceCents = row?.priceCents ?: Money.toCents(p?.price ?: 0.0),
        posName = row?.posName,
        batchId = row?.batchId,
        limitBytes = p?.transferLimitBytes ?: 0L,
        limitUptimeSec = p?.uptimeLimitSec ?: 0L,
        validitySec = p?.validitySec ?: 0L
    )
}

/** Why a used card is finished: validity / data / time. null = not finished (or never used / connected now). */
fun classifyExpired(u: UmUser, profiles: Map<String, UmProfile>): String? {
    if (!u.wasUsed || u.activeSessions > 0) return null
    if (u.actualProfile.isBlank()) return DiaCoreContract.EXP_VALIDITY
    val p = profiles[u.actualProfile] ?: return null
    if (p.transferLimitBytes > 0 && u.totalBytesUsed >= p.transferLimitBytes) return DiaCoreContract.EXP_DATA
    if (p.uptimeLimitSec > 0 && u.uptimeUsedSec >= p.uptimeLimitSec) return DiaCoreContract.EXP_TIME
    return null
}

fun expiredSnapshot(u: UmUser, category: String, info: CardInfo): ExpiredCardEntity = ExpiredCardEntity(
    username = u.username, password = u.password, profileName = info.profileName, priceCents = info.priceCents,
    posName = info.posName, batchId = info.batchId, category = category,
    usedBytes = u.totalBytesUsed, limitBytes = info.limitBytes,
    remainingBytes = if (info.limitBytes > 0) (info.limitBytes - u.totalBytesUsed).coerceAtLeast(0) else 0,
    uptimeUsedSec = u.uptimeUsedSec, uptimeLimitSec = info.limitUptimeSec,
    remainingUptimeSec = if (info.limitUptimeSec > 0) (info.limitUptimeSec - u.uptimeUsedSec).coerceAtLeast(0) else 0,
    validitySec = info.validitySec, firstUseAt = null
)

fun deletedSnapshot(u: UmUser, reason: String, info: CardInfo): DeletedCardEntity = DeletedCardEntity(
    username = u.username, password = u.password, profileName = info.profileName, priceCents = info.priceCents,
    posName = info.posName, batchId = info.batchId, reason = reason,
    usedBytes = u.totalBytesUsed, limitBytes = info.limitBytes,
    remainingBytes = if (info.limitBytes > 0) (info.limitBytes - u.totalBytesUsed).coerceAtLeast(0) else 0,
    uptimeUsedSec = u.uptimeUsedSec, uptimeLimitSec = info.limitUptimeSec,
    remainingUptimeSec = if (info.limitUptimeSec > 0) (info.limitUptimeSec - u.uptimeUsedSec).coerceAtLeast(0) else 0,
    validitySec = info.validitySec, firstUseAt = null, wasUsed = u.wasUsed
)
