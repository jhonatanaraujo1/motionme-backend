package com.motionme.domain

import java.time.Instant
import java.util.UUID

enum class LedgerKind { PURCHASE, DEBIT, REFUND, ADJUSTMENT }

/** MOTION_TRANSFER = danca na foto do utilizador (cenario da foto). PERSON_SWAP = utilizador no video do trend (cenario do video). */
/** MOTION_TRANSFER_STD = "Normal" (720p, mais barato) da mesma danca na foto; MOTION_TRANSFER = "Maxima qualidade" (1080p, Pro). */
/** CHARACTER_REPLACE = como PERSON_SWAP, mas o cliente ESCOLHE qual das pessoas do video do trend passa a ser ele (V33). */
enum class JobType { MOTION_TRANSFER, MOTION_TRANSFER_SCRIPT, PERSON_SWAP, MOTION_TRANSFER_STD, CHARACTER_REPLACE }

enum class JobStatus { PENDING, PROCESSING, SUCCEEDED, FAILED }

enum class AssetKind { PHOTO, REFERENCE_VIDEO }

data class LedgerEntry(
    val id: UUID,
    val userId: UUID,
    val kind: LedgerKind,
    val amount: Long,
    val balanceAfter: Long,
    val idempotencyKey: String,
    val refType: String?,
    val refId: String?,
    val createdAt: Instant,
)

data class LedgerResult(val entry: LedgerEntry, val replayed: Boolean)
