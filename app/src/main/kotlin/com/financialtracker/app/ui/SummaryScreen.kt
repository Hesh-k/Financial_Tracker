package com.financialtracker.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.financialtracker.app.R
import com.financialtracker.app.data.CategorySpending

@Composable
fun SummaryScreen(ledger: LedgerViewModel, open: (Screen) -> Unit, modifier: Modifier = Modifier) {
    val summary = ledger.summary.collectAsStateWithLifecycle().value ?: return
    val totals = summary.totals
    val spent = summary.spending.filter { it.spentMinor > 0 || it.previousMinor > 0 }
    val budgets = summary.spending.filter { it.budgetMinor != null }

    Column(
        modifier = modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(24.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = ledger::showOlderSummary) { AppIcon(R.drawable.ic_back, "Earlier month") }
            Text(
                periodLabel(summary.period),
                Modifier.weight(1f),
                style = MaterialTheme.typography.titleLarge,
                textAlign = TextAlign.Center,
            )
            IconButton(onClick = ledger::showNewerSummary, enabled = !summary.isCurrent) {
                AppIcon(R.drawable.ic_next, "Later month")
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            val left = totals.incomeMinor - totals.spentMinor
            Column {
                Label(if (left < 0) "Spent more than came in" else "Kept")
                Text(rupees(left), style = MaterialTheme.typography.displaySmall)
            }
            Row {
                LabelledAmount("In", totals.incomeMinor, Modifier.weight(1f))
                LabelledAmount("Out", totals.spentMinor, Modifier.weight(1f))
            }
        }

        if (budgets.isNotEmpty()) {
            Section("Budgets") {
                budgets.forEach { BudgetRow(it) }
            }
        }

        Section("Spending") {
            if (spent.isEmpty()) {
                EmptyMessage("No spending in this period", "Debits you add will be grouped by category here.")
            }
            val largest = spent.maxOfOrNull { it.spentMinor } ?: 0
            spent.forEach { SpendingRow(it, largest) }
        }

        if (budgets.isEmpty()) {
            Card {
                SettingRow("Set a budget", "Choose a monthly limit for any debit category") { open(Screen.Categories) }
            }
        }
    }
}

@Composable
private fun SpendingRow(item: CategorySpending, largestMinor: Long) {
    BarRow(
        name = item.name,
        amount = rupees(item.spentMinor),
        details = "Month before: " + rupees(item.previousMinor),
        share = if (largestMinor > 0) item.spentMinor.toFloat() / largestMinor else 0f,
        color = MaterialTheme.colorScheme.primary,
    )
}

@Composable
private fun BudgetRow(item: CategorySpending) {
    val budget = item.budgetMinor ?: return
    val left = budget - item.spentMinor
    val over = left < 0
    BarRow(
        name = item.name,
        amount = if (over) rupees(-left) + " over" else rupees(left) + " left",
        details = "${rupees(item.spentMinor)} of ${rupees(budget)}",
        share = item.spentMinor.toFloat() / budget,
        color = if (over) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
    )
}

@Composable
private fun BarRow(name: String, amount: String, details: String, share: Float, color: Color) {
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Text(name, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(amount, style = MaterialTheme.typography.titleMedium)
        }
        val shape = RoundedCornerShape(4.dp)
        Box(
            Modifier.fillMaxWidth().height(8.dp).clip(shape)
                .background(MaterialTheme.colorScheme.surfaceContainerHighest)
        ) {
            if (share > 0) {
                Box(Modifier.fillMaxWidth(share.coerceIn(0.01f, 1f)).fillMaxHeight().background(color, shape))
            }
        }
        Label(details)
    }
}
