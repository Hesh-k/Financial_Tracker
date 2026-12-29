package com.financialtracker.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.financialtracker.app.R
import com.financialtracker.app.backup.BackupError
import com.financialtracker.app.data.AccountBalance
import com.financialtracker.app.data.ActivityItem
import com.financialtracker.app.data.CategoryType
import java.time.format.TextStyle
import java.util.Locale

@Composable
fun HomeScreen(
    ledger: LedgerViewModel,
    backupError: BackupError?,
    open: (Screen) -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by ledger.home.collectAsStateWithLifecycle()
    val home = state ?: return

    Column(modifier.fillMaxSize()) {
        Column(
            modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(24.dp),
        ) {
            Row(verticalAlignment = Alignment.Top) {
                Column(Modifier.weight(1f)) {
                    Label("Total money")
                    Text(rupees(home.totalMinor), style = MaterialTheme.typography.displaySmall)
                }
                IconButton(onClick = { open(Screen.Settings) }) { AppIcon(R.drawable.ic_settings, "Settings") }
            }

            if (backupError != null) BackupWarning(backupError) { open(Screen.Settings) }

            Card { home.accounts.forEach { AccountRow(it) { open(Screen.EditAccount(it.id)) } } }

            Row {
                val month = home.month.month.getDisplayName(TextStyle.FULL, Locale.ENGLISH)
                MonthTotal("In, $month", home.totals.incomeMinor, Modifier.weight(1f))
                MonthTotal("Out, $month", home.totals.spentMinor, Modifier.weight(1f))
            }

            if (home.recent.isNotEmpty()) {
                Recent(home.recent, open)
            } else if (home.accounts.size == 1 && home.totalMinor == 0L) {
                Card {
                    EmptyMessage("Start with what you have", "Enter the cash you hold now, then add your banks.") {
                        TextButton(onClick = { open(Screen.Accounts) }, contentPadding = PaddingValues(0.dp)) {
                            Text("Set up accounts")
                        }
                    }
                }
            } else {
                Card { EmptyMessage("No entries yet", "Use Credit for money in and Debit for money out.") }
            }
        }

        Row(Modifier.padding(16.dp, 8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            DirectionButton("Credit", "Money in", false, Modifier.weight(1f)) {
                open(Screen.EditEntry(CategoryType.INCOME))
            }
            DirectionButton("Debit", "Money out", true, Modifier.weight(1f)) {
                open(Screen.EditEntry(CategoryType.EXPENSE))
            }
        }
    }
}

@Composable
fun Card(content: @Composable () -> Unit) {
    Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainerLow) {
        Column(Modifier.fillMaxWidth()) { content() }
    }
}

@Composable
fun AccountRow(account: AccountBalance, onClick: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).heightIn(min = 56.dp)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(account.name, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(
            rupees(account.balanceMinor),
            style = MaterialTheme.typography.titleMedium,
            color = if (account.balanceMinor < 0) {
                MaterialTheme.colorScheme.error
            } else {
                MaterialTheme.colorScheme.onSurface
            },
        )
    }
}

@Composable
private fun MonthTotal(label: String, amountMinor: Long, modifier: Modifier) {
    Column(modifier) {
        Label(label)
        Text(rupees(amountMinor), style = MaterialTheme.typography.titleLarge)
    }
}

@Composable
private fun Recent(items: List<ActivityItem>, open: (Screen) -> Unit) {
    Card {
        Row(Modifier.padding(start = 16.dp, end = 4.dp, top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Recent", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            TextButton(onClick = { open(Screen.History) }) { Text("See all") }
        }
        items.forEachIndexed { index, item ->
            if (index > 0) HorizontalDivider(Modifier.padding(horizontal = 16.dp))
            ActivityRow(item, showDate = true) { open(item.editScreen()) }
        }
    }
}

@Composable
private fun BackupWarning(error: BackupError, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.errorContainer,
    ) {
        Text("Last backup failed. " + error.message(), Modifier.fillMaxWidth().padding(16.dp))
    }
}

@Composable
private fun DirectionButton(
    title: String,
    subtitle: String,
    filled: Boolean,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    Button(
        onClick = onClick,
        modifier = modifier.heightIn(min = 64.dp),
        shape = MaterialTheme.shapes.large,
        colors = if (filled) ButtonDefaults.buttonColors() else ButtonDefaults.filledTonalButtonColors(),
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(subtitle, style = MaterialTheme.typography.bodySmall)
        }
    }
}
