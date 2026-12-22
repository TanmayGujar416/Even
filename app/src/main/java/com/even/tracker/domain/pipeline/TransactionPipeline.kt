package com.even.tracker.domain.pipeline

import com.even.tracker.data.db.AccountDao
import com.even.tracker.data.db.AccountEntity
import com.even.tracker.data.db.AccountType
import com.even.tracker.data.db.CategoryDao
import com.even.tracker.data.db.LearnedRuleDao
import com.even.tracker.data.db.RawEventDao
import com.even.tracker.data.db.RawEventEntity
import com.even.tracker.data.db.RawEventStatus
import com.even.tracker.data.db.TransactionDao
import com.even.tracker.data.db.TransactionEntity
import com.even.tracker.data.db.TransactionSourceCrossRef
import com.even.tracker.data.db.TransactionSourceKind
import com.even.tracker.data.db.TransactionStatus
import com.even.tracker.domain.dedup.DedupDecision
import com.even.tracker.domain.dedup.Deduplicator
import com.even.tracker.domain.dedup.ExistingTransactionSnapshot
import com.even.tracker.domain.parser.ParsedEvent
import com.even.tracker.domain.parser.ParserRegistry
import com.even.tracker.domain.parser.RawNotificationInput
import com.even.tracker.domain.smart.Categorizer
import com.even.tracker.domain.smart.ConfidenceGate

/**
 * End-to-end local capture pipeline:
 * allowlist filter -> raw_events persist -> ParserRegistry -> Deduplicator -> transactions.
 */
class TransactionPipeline(
    private val rawEventDao: RawEventDao,
    private val transactionDao: TransactionDao,
    private val accountDao: AccountDao,
    private val categoryDao: CategoryDao? = null,
    private val learnedRuleDao: LearnedRuleDao? = null,
    private val parserRegistry: ParserRegistry = ParserRegistry(),
    private val deduplicator: Deduplicator = Deduplicator(),
    private val categorizer: Categorizer = Categorizer(),
    private val confidenceGate: ConfidenceGate = ConfidenceGate(),
    private val candidateLookbackMillis: Long = 24 * 60 * 60_000L,
) : TransactionSourceAdapter {

    override val adapterId: String = "payment_notifications_v1"

    override suspend fun ingest(input: RawNotificationInput): PipelineResult {
        // Drop non-allowlisted apps (SMS, chats, social) immediately in memory before any DB write.
        if (!parserRegistry.isAllowlisted(input.sourcePkg)) {
            return PipelineResult.DroppedNotAllowlisted
        }

        val rawEventId = rawEventDao.insert(
            RawEventEntity(
                sourcePkg = input.sourcePkg,
                notificationKey = input.notificationKey,
                title = input.title,
                body = input.body,
                postedAt = input.postedAt,
                status = RawEventStatus.IGNORED, // Promoted to PARSED/DUPLICATE only after rule match.
            )
        )

        val parsed = parserRegistry.parse(input)
            ?: return PipelineResult.IgnoredUnparsed(rawEventId)

        return persistParsedEvent(rawEventId, parsed)
    }

    /**
     * Re-runs the parser on previously stored [RawEventStatus.IGNORED] or [RawEventStatus.FAILED]
     * raw events after rule updates — strictly local.
     */
    suspend fun reprocessUnparsed(): Int {
        val candidates = rawEventDao.getByStatus(RawEventStatus.IGNORED) +
            rawEventDao.getByStatus(RawEventStatus.FAILED)
        var recovered = 0
        for (raw in candidates) {
            val parsed = parserRegistry.parse(
                RawNotificationInput(
                    sourcePkg = raw.sourcePkg,
                    notificationKey = raw.notificationKey,
                    title = raw.title,
                    body = raw.body,
                    postedAt = raw.postedAt,
                )
            ) ?: continue
            val result = persistParsedEvent(raw.id, parsed)
            if (result is PipelineResult.Created) {
                recovered++
            }
        }
        return recovered
    }

    private suspend fun persistParsedEvent(rawEventId: Long, parsed: ParsedEvent): PipelineResult {
        // Check exact refId match across all history first (handles delayed updates).
        val refCandidate = parsed.refId
            ?.let { transactionDao.findByRefId(it) }
            ?.let { listOf(it.toSnapshot(sourcePkg = null, notificationKey = null)) }
            ?: emptyList()

        val recent = transactionDao.getSourceSummariesBetween(
            fromMillis = parsed.occurredAt - candidateLookbackMillis,
            toMillis = parsed.occurredAt + candidateLookbackMillis,
        ).map { row ->
            ExistingTransactionSnapshot(
                transactionId = row.transactionId,
                sourcePkg = row.sourcePkg,
                notificationKey = row.notificationKey,
                direction = row.direction,
                amountPaise = row.amountPaise,
                merchantNorm = row.merchantNorm,
                refId = row.refId,
                occurredAt = row.occurredAt,
            )
        }

        // Keep exact refId match ahead of recent source rows.
        val allCandidates = refCandidate + recent

        return when (val decision = deduplicator.decide(parsed, allCandidates)) {
            is DedupDecision.MergeInto -> {
                rawEventDao.updateStatus(rawEventId, RawEventStatus.DUPLICATE)
                transactionDao.linkSource(
                    TransactionSourceCrossRef(
                        transactionId = decision.targetTransactionId,
                        rawEventId = rawEventId,
                    )
                )
                PipelineResult.Merged(decision.targetTransactionId, rawEventId)
            }
            DedupDecision.InsertNew -> {
                val accountId = resolveDefaultAccountId()
                val categories = categoryDao?.getAll().orEmpty()
                val learnedRules = learnedRuleDao?.getAll().orEmpty()
                val suggestion = categorizer.suggest(
                    merchantNorm = parsed.merchantNorm,
                    direction = parsed.direction,
                    learnedRules = learnedRules,
                    categoryIdByName = categories.associate { it.name to it.id },
                    categoryNameById = categories.associate { it.id to it.name },
                )
                val gateDecision = confidenceGate.evaluate(
                    direction = parsed.direction,
                    amountPaise = parsed.amountPaise,
                    merchantRaw = parsed.merchantRaw,
                    suggestion = suggestion,
                )
                val txId = transactionDao.insert(
                    TransactionEntity(
                        accountId = accountId,
                        categoryId = suggestion.categoryId,
                        direction = parsed.direction,
                        amountPaise = parsed.amountPaise,
                        merchantRaw = parsed.merchantRaw,
                        merchantNorm = parsed.merchantNorm,
                        refId = parsed.refId,
                        occurredAt = parsed.occurredAt,
                        confidence = gateDecision.confidence,
                        sourceKind = TransactionSourceKind.AUTO,
                        status = gateDecision.status,
                    )
                )
                rawEventDao.updateStatus(rawEventId, RawEventStatus.PARSED)
                transactionDao.linkSource(
                    TransactionSourceCrossRef(
                        transactionId = txId,
                        rawEventId = rawEventId,
                    )
                )
                PipelineResult.Created(txId, rawEventId)
            }
        }
    }

    private suspend fun resolveDefaultAccountId(): Long {
        accountDao.getDefault()?.let { return it.id }
        accountDao.getFirstByType(AccountType.BANK)?.let { return it.id }
        return accountDao.insert(
            AccountEntity(
                name = "Primary",
                type = AccountType.BANK,
                isDefault = true,
            )
        )
    }

    private fun TransactionEntity.toSnapshot(
        sourcePkg: String?,
        notificationKey: String?,
    ): ExistingTransactionSnapshot = ExistingTransactionSnapshot(
        transactionId = id,
        sourcePkg = sourcePkg,
        notificationKey = notificationKey,
        direction = direction,
        amountPaise = amountPaise,
        merchantNorm = merchantNorm,
        refId = refId,
        occurredAt = occurredAt,
    )

    companion object {
        /** Baseline confidence until Phase 3 adds MerchantLearning & PatternLearner. */
        private const val INITIAL_AUTO_CONFIDENCE = 0.6f
    }
}
