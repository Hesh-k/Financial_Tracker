package com.financialtracker.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.financialtracker.app.R
import com.financialtracker.app.data.CategoryType
import com.financialtracker.app.data.Recurring
import com.financialtracker.app.data.movedOccurrence
import com.financialtracker.app.data.nextOccurrence
import com.financialtracker.app.data.own
import java.time.LocalDate

@Composable
fun RecurringListScreen(ledger: LedgerViewModel, onBack: () -> Unit, open: (Screen) -> Unit) {
    val items = ledger.recurring.collectAsStateWithLifecycle().value ?: return
    FormScreen(
        title = "Recurring entries",
        onBack = onBack,
        bottom = {
            PrimaryButton("Add recurring entry", { open(Screen.EditRecurring()) }, Modifier.fillMaxWidth())
        },
    ) {
        Card {
            if (items.isEmpty()) {
                EmptyMessage(
                    "Nothing recurring yet",
                    "Add your salary, rent or subscriptions once, and they are recorded every month.",
                )
            }
            items.forEach { item ->
                Row(
                    Modifier.fillMaxWidth().clickable { open(Screen.EditRecurring(item.id)) }
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f).padding(end = 16.dp)) {
                        Text(item.note.ifBlank { item.categoryName })
                        Label("Next: ${dayLabel(item.nextDate)} · ${item.accountName}")
                    }
                    SignedAmount(item.amountMinor, item.type)
                }
            }
        }
        if (items.isNotEmpty()) Label("Entries are added when you open the app on or after the day.")
    }
}

/** Adds a monthly entry, or edits one if [id] is given. Entries already added are never changed. */
@Composable
fun RecurringScreen(ledger: LedgerViewModel, id: Long?, onBack: () -> Unit, showMessage: (String) -> Unit) {
    val existing by produceState<Recurring?>(null, id) { if (id != null) value = ledger.recurring(id) }
    val allCategories = ledger.categories.collectAsStateWithLifecycle().value ?: return
    val accounts = (ledger.accounts.collectAsStateWithLifecycle().value ?: return).own()
    if (id != null && existing == null) return
    val recurring = existing

    val amount = rememberTextFieldState(recurring?.let { amountInput(it.amountMinor) }.orEmpty())
    var type by rememberSaveable {
        mutableStateOf(allCategories.find { it.id == recurring?.categoryId }?.type ?: CategoryType.EXPENSE)
    }
    var accountId by rememberSaveable { mutableStateOf(recurring?.accountId ?: accounts.first().id) }
    var categoryId by rememberSaveable { mutableStateOf(recurring?.categoryId) }
    var day by rememberSaveable { mutableStateOf(recurring?.dayOfMonth?.toString().orEmpty()) }
    var note by rememberSaveable { mutableStateOf(recurring?.note.orEmpty()) }
    var saving by remember { mutableStateOf(false) }

    val amountMinor = parseMinor(amount.text.toString())?.takeIf { it > 0 }
    val category = categoryId
    val dayOfMonth = parseDay(day)
    val today = LocalDate.now()
    val nextDate = when {
        dayOfMonth == null -> null
        recurring == null -> nextOccurrence(dayOfMonth, today)
        dayOfMonth == recurring.dayOfMonth -> recurring.nextDate
        else -> movedOccurrence(recurring.nextDate, dayOfMonth, today)
    }

    FormScreen(
        title = "Recurring entry",
        onBack = onBack,
        actions = {
            if (recurring != null) {
                IconButton(onClick = {
                    ledger.deleteRecurring(recurring.id) {
                        onBack()
                        showMessage("Stopped. Entries already added were kept")
                    }
                }) { AppIcon(R.drawable.ic_delete, "Delete") }
            }
        },
        bottom = {
            PrimaryButton(
                text = "Save",
                modifier = Modifier.fillMaxWidth(),
                enabled = !saving && amountMinor != null && category != null && nextDate != null,
                onClick = {
                    if (amountMinor != null && category != null && dayOfMonth != null && nextDate != null) {
                        saving = true
                        ledger.save(
                            Recurring(
                                id = recurring?.id ?: 0,
                                amountMinor = amountMinor,
                                categoryId = category,
                                accountId = accountId,
                                dayOfMonth = dayOfMonth,
                                note = note.trim(),
                                nextDate = nextDate,
                            ),
                            onBack,
                        )
                    }
                },
            )
        },
    ) {
        AmountField(amount, "Amount every month", focusOnOpen = recurring == null)
        Choice("Type", CategoryType.entries.reversed(), { it == type }, {
            if (it != type) categoryId = null
            type = it
        }, { it.label() })
        Choice(
            label = if (type == CategoryType.INCOME) "Into" else "From",
            options = accounts,
            selected = { it.id == accountId },
            onSelect = { accountId = it.id },
            text = { it.name },
        )
        Choice(
            label = "Category",
            options = allCategories.filter { it.type == type },
            selected = { it.id == categoryId },
            onSelect = { categoryId = it.id },
            text = { it.name },
        )
        DayField(day, { day = it }, "Day of the month", nextDate?.let { "Next: " + dayLabel(it) })
        NoteField(note) { note = it }
    }
}

/** A day from 1 to 31, or null. */
fun parseDay(text: String): Int? = text.toIntOrNull()?.takeIf { it in 1..31 }

@Composable
fun DayField(day: String, onChange: (String) -> Unit, label: String, details: String?) {
    OutlinedTextField(
        value = day,
        onValueChange = { text -> if (text.length <= 2 && text.all { it in '0'..'9' }) onChange(text) },
        modifier = Modifier.fillMaxWidth(),
        label = { Text(label) },
        supportingText = { Text(details ?: "Enter 1 to 31", style = MaterialTheme.typography.bodySmall) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
    )
}
