package com.even.tracker.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.even.tracker.data.db.TransactionDirection
import com.even.tracker.data.db.TransactionStatus
import com.even.tracker.domain.Money
import com.even.tracker.ui.home.LedgerItemUi
import com.even.tracker.ui.theme.LocalEvenColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TransactionRow(
    item: LedgerItemUi,
    onTap: () -> Unit,
    onSwipeCategory: () -> Unit,
    onSwipeDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val tx = item.transaction
    val evenColors = LocalEvenColors.current
    val haptics = LocalHapticFeedback.current

    val currentOnSwipeCategory by rememberUpdatedState(onSwipeCategory)
    val currentOnSwipeDelete by rememberUpdatedState(onSwipeDelete)

    val dismissState = rememberSwipeToDismissBoxState(
        confirmValueChange = { value ->
            when (value) {
                SwipeToDismissBoxValue.StartToEnd -> {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    currentOnSwipeCategory()
                    false // Snap row cleanly back after opening category sheet
                }
                SwipeToDismissBoxValue.EndToStart -> {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    currentOnSwipeDelete()
                    false // Snap back so Undo never leaves a stuck red bar
                }
                SwipeToDismissBoxValue.Settled -> false
            }
        }
    )

    SwipeToDismissBox(
        state = dismissState,
        modifier = modifier.fillMaxWidth(),
        backgroundContent = {
            val isDelete = dismissState.dismissDirection == SwipeToDismissBoxValue.EndToStart
            val bgColor = if (isDelete) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.secondary
            val fgColor = if (isDelete) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSecondary
            val label = if (isDelete) "Delete" else "Category"
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(bgColor)
                    .padding(horizontal = 20.dp),
                contentAlignment = if (isDelete) Alignment.CenterEnd else Alignment.CenterStart,
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelLarge,
                    color = fgColor,
                )
            }
        },
        content = {
            val isIgnored = tx.status == TransactionStatus.IGNORED
            val amountColor = when {
                isIgnored -> MaterialTheme.colorScheme.onSurfaceVariant
                tx.direction == TransactionDirection.CREDIT -> evenColors.credit
                tx.direction == TransactionDirection.ADJUSTMENT && tx.amountPaise > 0L -> evenColors.credit
                else -> evenColors.debit
            }
            val amountText = when (tx.direction) {
                TransactionDirection.CREDIT -> Money(tx.amountPaise).formatInr(showPlusSign = true)
                TransactionDirection.ADJUSTMENT -> Money(tx.amountPaise).formatInr(showPlusSign = true)
                TransactionDirection.TRANSFER -> Money(tx.amountPaise).formatInr(showPlusSign = true)
                TransactionDirection.DEBIT -> Money(tx.amountPaise).formatInr()
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surface)
                    .clickable(onClick = onTap)
                    .heightIn(min = 64.dp)
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .clearAndSetSemantics {},
                    contentAlignment = Alignment.Center,
                ) {
                    val iconTint = if (item.categoryName.equals("Income", ignoreCase = true) && !isIgnored) {
                        evenColors.credit
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    }
                    Icon(
                        painter = painterResource(id = categoryIconRes(item.categoryName)),
                        contentDescription = null,
                        tint = iconTint,
                        modifier = Modifier.size(20.dp),
                    )
                }

                Spacer(modifier = Modifier.width(12.dp))

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = tx.merchantRaw,
                        style = MaterialTheme.typography.titleMedium,
                        color = if (isIgnored) {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val statusSuffix = when {
                        isIgnored -> " · Ignored"
                        tx.status == TransactionStatus.NEEDS_REVIEW -> " · Review"
                        else -> ""
                    }
                    Text(
                        text = "${item.categoryName} · ${item.timeLabel} · ${item.accountName}$statusSuffix",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (tx.status == TransactionStatus.NEEDS_REVIEW) {
                            evenColors.warning
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                Spacer(modifier = Modifier.width(12.dp))

                Text(
                    text = amountText,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontFeatureSettings = "tnum",
                        fontWeight = FontWeight.SemiBold,
                    ),
                    color = amountColor,
                )
            }
        }
    )
}
