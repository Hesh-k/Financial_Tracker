package com.financialtracker.app.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.financialtracker.app.data.ActivityFilter

private fun ActivityFilter.label() = when (this) {
    ActivityFilter.ALL -> "All"
    ActivityFilter.INCOME -> "Credit"
    ActivityFilter.EXPENSE -> "Debit"
    ActivityFilter.TRANSFER -> "Transfers"
}

@Composable
fun HistoryScreen(ledger: LedgerViewModel, open: (Screen) -> Unit, modifier: Modifier = Modifier) {
    val query by ledger.historyQuery.collectAsStateWithLifecycle()
    val history by ledger.history.collectAsStateWithLifecycle()

    Column(modifier.fillMaxSize()) {
        OutlinedTextField(
            value = query.text,
            onValueChange = { ledger.historyQuery.value = query.copy(text = it) },
            modifier = Modifier.fillMaxWidth().padding(16.dp, 16.dp, 16.dp, 8.dp),
            placeholder = { Text("Search notes, categories, accounts") },
            singleLine = true,
        )
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            ActivityFilter.entries.forEach { filter ->
                FilterChip(
                    selected = query.filter == filter,
                    onClick = { ledger.historyQuery.value = query.copy(filter = filter) },
                    label = { Text(filter.label(), Modifier.padding(vertical = 8.dp)) },
                )
            }
        }

        val items = history ?: return@Column
        if (items.isEmpty()) {
            if (query == HistoryQuery()) {
                EmptyMessage("No entries yet", "Add a credit or debit from Home and it will show up here.")
            } else {
                EmptyMessage("Nothing found", "Try another word or choose All.")
            }
        }
        val days = remember(items) { items.groupBy { it.date } }
        LazyColumn(Modifier.weight(1f)) {
            days.forEach { (date, dayItems) ->
                item(key = "day-$date", contentType = "day") {
                    Label(dayLabel(date), Modifier.padding(16.dp, 16.dp, 16.dp, 4.dp))
                }
                items(dayItems, key = { "${it.isTransfer}-${it.id}" }, contentType = { "row" }) {
                    ActivityRow(it, showDate = false) { open(it.editScreen()) }
                }
            }
        }
    }
}
