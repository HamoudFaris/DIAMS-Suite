package com.dianet.networkprint.runtime

import com.dianet.core.db.CardBatchEntity

class NewCard(val username: String, val password: String, val profileOverride: String = "")

/** Stores a new batch (and all its cards, status PENDING) locally BEFORE anything is sent to the router. */
suspend fun DiaRuntime.createBatchRecord(
    kind: String, profileName: String, priceCents: Long, cards: List<NewCard>,
    prefix: String = "", posName: String? = null, sharedUsers: Int = 1, bindMac: Boolean = false,
    limitUptimeSec: Long = 0, limitBytes: Long = 0, hotspotServer: String = ""
): Long {
    val s = session.value
    val batch = CardBatchEntity(
        batchUid = repo.newBatchUid(), kind = kind, profileName = profileName, priceCents = priceCents,
        requestedCount = cards.size, prefix = prefix, posName = posName,
        customer = s?.customer ?: "admin", sharedUsers = sharedUsers, bindMac = bindMac,
        limitUptimeSec = limitUptimeSec, limitBytes = limitBytes, hotspotServer = hotspotServer,
        routerIdentity = s?.resource?.identity.orEmpty()
    )
    return repo.createBatch(batch, cards.map { Triple(it.username, it.password, it.profileOverride) })
}
