package com.even.tracker.ui.group

import android.app.Application
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.even.tracker.data.db.EvenDatabase
import com.even.tracker.data.db.GroupEntity
import com.even.tracker.data.db.GroupMemberEntity
import com.even.tracker.data.db.NotifyChannel
import com.even.tracker.data.db.ParticipantType
import com.even.tracker.data.db.RecurringTemplateEntity
import com.even.tracker.data.db.SettlementEntity
import com.even.tracker.data.db.SplitEntity
import com.even.tracker.data.db.SplitMode
import com.even.tracker.data.db.SplitStatus
import com.even.tracker.domain.Money
import com.even.tracker.domain.group.DebtSimplifier
import com.even.tracker.domain.group.DispatchResult
import com.even.tracker.domain.group.GroupSnapshotEncoder
import com.even.tracker.domain.group.SimplifiedTransfer
import com.even.tracker.domain.group.SplitCalculator
import com.even.tracker.domain.group.UpiIntentBuilder
import com.even.tracker.domain.group.UpiLinkResult
import com.even.tracker.service.OfflineShareNotifier
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.UUID

data class SimplifiedTransferUi(
    val transfer: SimplifiedTransfer,
    val fromName: String,
    val toName: String,
    val toMember: GroupMemberEntity?,
    val fromMember: GroupMemberEntity?,
)

data class GroupCardUi(
    val group: GroupEntity,
    val members: List<GroupMemberEntity>,
    val selfMemberId: Long?,
    val selfNetPaise: Long,
    val transfers: List<SimplifiedTransferUi>,
    val shareText: String,
    val shareJson: String,
    val splitCount: Int,
    val recurringTemplates: List<RecurringTemplateEntity>,
)

class GroupsViewModel(application: Application) : AndroidViewModel(application) {

    private val db = EvenDatabase.getInstance(application)
    private val groupDao = db.groupDao()
    private val notifier = OfflineShareNotifier()

    private val _groups = MutableStateFlow<List<GroupCardUi>>(emptyList())
    val groups: StateFlow<List<GroupCardUi>> = _groups.asStateFlow()

    init {
        viewModelScope.launch(Dispatchers.IO) {
            groupDao.observeGroups().collect { rawGroups ->
                refreshGroups(rawGroups)
            }
        }
    }

    private suspend fun refreshGroups(rawGroups: List<GroupEntity>? = null) {
        val list = rawGroups ?: return
        val cards = list.map { group ->
            val members = groupDao.getMembers(group.id)
            val splits = groupDao.getSplits(group.id)
            val settlements = groupDao.getSettlements(group.id)
            val recurring = groupDao.getRecurringTemplates(group.id)
            val nets = SplitCalculator.computeMemberNetBalances(splits, settlements)
            val transfers = DebtSimplifier.simplify(nets)
            val memberById = members.associateBy { it.id }
            val selfMember = members.firstOrNull { it.participantType == ParticipantType.SELF }

            val snapshot = GroupSnapshotEncoder.buildSnapshot(
                group = group,
                members = members,
                simplifiedTransfers = transfers,
                nowMs = System.currentTimeMillis(),
            )

            GroupCardUi(
                group = group,
                members = members,
                selfMemberId = selfMember?.id,
                selfNetPaise = selfMember?.let { nets[it.id] ?: 0L } ?: 0L,
                transfers = transfers.map { t ->
                    SimplifiedTransferUi(
                        transfer = t,
                        fromName = memberById[t.fromMemberId]?.displayName ?: "Member",
                        toName = memberById[t.toMemberId]?.displayName ?: "Member",
                        toMember = memberById[t.toMemberId],
                        fromMember = memberById[t.fromMemberId],
                    )
                },
                shareText = GroupSnapshotEncoder.formatShareText(snapshot),
                shareJson = GroupSnapshotEncoder.encodeJson(snapshot),
                splitCount = splits.map { it.occurredAt }.distinct().size,
                recurringTemplates = recurring,
            )
        }
        _groups.value = cards
    }

    fun reload() {
        viewModelScope.launch(Dispatchers.IO) {
            val current = _groups.value.map { it.group }
            refreshGroups(current)
        }
    }

    fun createGroup(name: String, externalNamesCsv: String) {
        val cleanName = name.trim().ifEmpty { return }
        val externalNames = externalNamesCsv
            .split(",")
            .map { it.trim() }
            .filter { it.isNotEmpty() }

        viewModelScope.launch(Dispatchers.IO) {
            val token = "grp_${UUID.randomUUID().toString().take(8)}"
            val groupId = groupDao.insertGroup(
                GroupEntity(name = cleanName, groupToken = token)
            )
            groupDao.insertMember(
                GroupMemberEntity(
                    groupId = groupId,
                    displayName = "You",
                    participantType = ParticipantType.SELF,
                    notifyChannel = NotifyChannel.SHARE_SHEET,
                )
            )
            externalNames.forEach { friendName ->
                groupDao.insertMember(
                    GroupMemberEntity(
                        groupId = groupId,
                        displayName = friendName,
                        participantType = ParticipantType.EXTERNAL,
                        notifyChannel = NotifyChannel.WHATSAPP,
                        externalToken = "ext_${UUID.randomUUID().toString().take(8)}",
                    )
                )
            }
            reload()
        }
    }

    fun addEqualExpense(
        groupId: Long,
        label: String,
        amountText: String,
        paidByMemberId: Long,
    ) {
        val money = Money.parseOrNull(amountText) ?: return
        if (!money.isPositive) return
        val cleanLabel = label.trim().ifEmpty { "Group spend" }

        viewModelScope.launch(Dispatchers.IO) {
            val members = groupDao.getMembers(groupId)
            if (members.isEmpty()) return@launch
            val shares = SplitCalculator.splitEqual(money.paise, members.map { it.id })
            val now = System.currentTimeMillis()
            val entities = shares.map { (memberId, sharePaise) ->
                SplitEntity(
                    transactionId = null,
                    paidByMemberId = paidByMemberId,
                    groupId = groupId,
                    memberId = memberId,
                    mode = SplitMode.EQUAL,
                    sharePaise = sharePaise,
                    status = SplitStatus.OWED,
                    label = cleanLabel,
                    occurredAt = now,
                )
            }
            groupDao.insertSplits(entities)
            reload()
        }
    }

    fun markSettled(groupId: Long, transfer: SimplifiedTransfer) {
        viewModelScope.launch(Dispatchers.IO) {
            groupDao.insertSettlement(
                SettlementEntity(
                    groupId = groupId,
                    fromMemberId = transfer.fromMemberId,
                    toMemberId = transfer.toMemberId,
                    amountPaise = transfer.amountPaise,
                )
            )
            reload()
        }
    }

    fun updateMemberContact(member: GroupMemberEntity, upiId: String?, phone: String?) {
        val cleanUpi = upiId?.trim()?.ifEmpty { null }
        val cleanPhone = phone?.trim()?.ifEmpty { null }
        viewModelScope.launch(Dispatchers.IO) {
            groupDao.updateMember(member.copy(upiId = cleanUpi, phone = cleanPhone))
            reload()
        }
    }

    fun addRecurringTemplate(groupId: Long, name: String, amountText: String, dayOfMonth: Int) {
        val cleanName = name.trim().ifEmpty { return }
        val money = Money.parseOrNull(amountText) ?: return
        if (!money.isPositive) return
        val clampedDay = dayOfMonth.coerceIn(1, 28)
        viewModelScope.launch(Dispatchers.IO) {
            groupDao.insertRecurringTemplate(
                RecurringTemplateEntity(
                    groupId = groupId,
                    name = cleanName,
                    amountPaise = money.paise,
                    dayOfMonth = clampedDay,
                )
            )
            reload()
        }
    }

    fun deleteRecurringTemplate(templateId: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            groupDao.deleteRecurringTemplate(templateId)
            reload()
        }
    }

    fun postRecurringNow(groupId: Long, template: RecurringTemplateEntity, paidByMemberId: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            val members = groupDao.getMembers(groupId)
            if (members.isEmpty()) return@launch
            val shares = SplitCalculator.splitEqual(template.amountPaise, members.map { it.id })
            val now = System.currentTimeMillis()
            val entities = shares.map { (memberId, sharePaise) ->
                SplitEntity(
                    transactionId = null,
                    paidByMemberId = paidByMemberId,
                    groupId = groupId,
                    memberId = memberId,
                    mode = SplitMode.EQUAL,
                    sharePaise = sharePaise,
                    status = SplitStatus.OWED,
                    label = template.name,
                    occurredAt = now,
                )
            }
            groupDao.insertSplits(entities)
            reload()
        }
    }

    fun launchReminder(context: Context, groupName: String, item: SimplifiedTransferUi) {
        val debtor = item.fromMember ?: return
        viewModelScope.launch(Dispatchers.IO) {
            val upiUri = (UpiIntentBuilder.buildPayUri(
                payeeUpiId = item.toMember?.upiId,
                payeeName = item.toName,
                amountPaise = item.transfer.amountPaise,
                note = groupName,
            ) as? UpiLinkResult.Ready)?.uriString

            val payload = notifier.buildReminder(
                participant = debtor,
                amountPaise = item.transfer.amountPaise,
                groupName = groupName,
                upiPayUri = upiUri,
            )
            val result = notifier.dispatch(payload, debtor.lastRemindedAt, System.currentTimeMillis())
            if (result is DispatchResult.ReadyForUserSend) {
                groupDao.updateMember(debtor.copy(lastRemindedAt = System.currentTimeMillis()))
                context.startActivity(notifier.createLaunchIntent(context, result.payload))
            } else {
                // Still allow user manual share if they tap again intentionally
                context.startActivity(notifier.createLaunchIntent(context, payload))
            }
        }
    }

    fun shareGroupSummary(context: Context, shareText: String) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, shareText)
        }
        context.startActivity(Intent.createChooser(intent, "Share group summary").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        })
    }

    fun launchUpiOrFallback(context: Context, groupName: String, item: SimplifiedTransferUi): Boolean {
        val result = UpiIntentBuilder.buildPayUri(
            payeeUpiId = item.toMember?.upiId,
            payeeName = item.toName,
            amountPaise = item.transfer.amountPaise,
            note = groupName,
        )
        return if (result is UpiLinkResult.Ready) {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(result.uriString)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (intent.resolveActivity(context.packageManager) != null) {
                context.startActivity(intent)
                true
            } else {
                false
            }
        } else {
            false
        }
    }
}
