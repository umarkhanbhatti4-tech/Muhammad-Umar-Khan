package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.core.i18n.LocalAppStrings
import com.example.data.local.VerificationTransactionEntity
import com.example.domain.model.TransactionStatus
import com.example.domain.model.VerificationChannel
import com.example.ui.components.TransactionRowCard
import com.example.ui.state.HistoryFilter
import com.example.ui.state.VeriGlobeUiState
import java.util.Locale

@Composable
fun HistoryScreen(
    uiState: VeriGlobeUiState,
    transactions: List<VerificationTransactionEntity>,
    onFilterSelected: (HistoryFilter) -> Unit,
    onQueryChanged: (String) -> Unit,
    onTransactionClick: (VerificationTransactionEntity) -> Unit,
    onRequestClearHistory: () -> Unit,
    onDismissClearDialog: () -> Unit,
    onConfirmClearHistory: () -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current

    val filtered = remember(transactions, uiState.historyFilter, uiState.historyQuery) {
        val q = uiState.historyQuery.trim().lowercase(Locale.US)
        transactions.filter { tx ->
            val matchesFilter = when (uiState.historyFilter) {
                HistoryFilter.ALL -> true
                HistoryFilter.SMS -> tx.channel == VerificationChannel.SMS.name
                HistoryFilter.EMAIL -> tx.channel == VerificationChannel.EMAIL.name
                HistoryFilter.VERIFIED -> tx.status == TransactionStatus.VERIFIED.name
                HistoryFilter.FAILED -> tx.status != TransactionStatus.VERIFIED.name && tx.status != TransactionStatus.SENT.name
                HistoryFilter.DEMO -> tx.isDemo
            }
            val matchesQuery = q.isEmpty() ||
                tx.maskedContact.lowercase(Locale.US).contains(q) ||
                tx.transactionId.lowercase(Locale.US).contains(q) ||
                tx.providerName.lowercase(Locale.US).contains(q)
            matchesFilter && matchesQuery
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 680.dp)
                .fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = strings.historyTitle,
                        style = MaterialTheme.typography.headlineLarge,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    if (transactions.isNotEmpty()) {
                        IconButton(
                            onClick = onRequestClearHistory,
                            modifier = Modifier.testTag("clear_history_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.DeleteSweep,
                                contentDescription = strings.clearHistory,
                                tint = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            }

            item {
                OutlinedTextField(
                    value = uiState.historyQuery,
                    onValueChange = onQueryChanged,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("history_search_input"),
                    placeholder = { Text(strings.searchHistoryHint) },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp)
                )
            }

            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val chips = listOf(
                        HistoryFilter.ALL to strings.filterAll,
                        HistoryFilter.SMS to strings.filterSms,
                        HistoryFilter.EMAIL to strings.filterEmail,
                        HistoryFilter.VERIFIED to strings.filterVerified,
                        HistoryFilter.FAILED to strings.filterFailed,
                        HistoryFilter.DEMO to strings.filterDemo
                    )
                    chips.forEach { (filter, label) ->
                        FilterChip(
                            selected = uiState.historyFilter == filter,
                            onClick = { onFilterSelected(filter) },
                            label = { Text(label) },
                            modifier = Modifier.testTag("history_filter_${filter.name.lowercase(Locale.US)}")
                        )
                    }
                }
            }

            if (filtered.isEmpty()) {
                item {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        color = MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(18.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(32.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.History,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.55f),
                                modifier = Modifier.size(40.dp)
                            )
                            Text(
                                text = strings.emptyHistoryTitle,
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = strings.emptyHistoryBody,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            } else {
                items(filtered, key = { it.transactionId }) { tx ->
                    TransactionRowCard(
                        tx = tx,
                        onClick = { onTransactionClick(tx) }
                    )
                }
            }

            item { Spacer(modifier = Modifier.height(8.dp)) }
        }
    }

    if (uiState.showClearHistoryDialog) {
        AlertDialog(
            onDismissRequest = onDismissClearDialog,
            title = { Text(strings.clearHistoryConfirmTitle) },
            text = { Text(strings.clearHistoryConfirmBody) },
            confirmButton = {
                TextButton(
                    onClick = onConfirmClearHistory,
                    modifier = Modifier.testTag("confirm_clear_history_button")
                ) {
                    Text(strings.confirm, color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = onDismissClearDialog) {
                    Text(strings.cancel)
                }
            }
        )
    }
}
