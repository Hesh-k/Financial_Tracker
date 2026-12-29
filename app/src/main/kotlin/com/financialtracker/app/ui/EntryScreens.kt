package com.financialtracker.app.ui

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.financialtracker.app.R
import com.financialtracker.app.data.CategoryType
import com.financialtracker.app.data.Entry
import com.financialtracker.app.data.Transfer
import java.time.LocalDate

/** Adds a credit or debit, or edits one if [id] is given. */
@Composable
fun EntryScreen(
    ledger: LedgerViewModel,
    type: CategoryType,
    id: Long?,
    onBack: () -> Unit,
    onDeleted: (undo: () -> Unit) -> Unit,
) {
    val existing by produceState<Entry?>(null, id) { if (id != null) value = ledger.entry(id) }
    if (id != null && existing == null) return
    val entry = existing

    val accounts = ledger.accounts.collectAsStateWithLifecycle().value.orEmpty()
    val categories = ledger.categories.collectAsStateWithLifecycle().value.orEmpty().filter { it.type == type }

    val amount = rememberTextFieldState(entry?.let { amountInput(it.amountMinor) }.orEmpty())
    var accountId by rememberSaveable { mutableStateOf(entry?.accountId) }
    var categoryId by rememberSaveable { mutableStateOf(entry?.categoryId) }
    var date by rememberSaveable { mutableStateOf(entry?.date ?: LocalDate.now()) }
    var note by rememberSaveable { mutableStateOf(entry?.note.orEmpty()) }
    var saving by remember { mutableStateOf(false) }

    // Start from the account used last time, or cash.
    LaunchedEffect(accounts.isNotEmpty()) {
        if (accountId == null && accounts.isNotEmpty()) {
            accountId = ledger.lastAccountId(type) ?: accounts.first().id
        }
    }

    val amountMinor = parseMinor(amount.text.toString())?.takeIf { it > 0 }
    val account = accountId
    val category = categoryId

    FormScreen(
        title = if (type == CategoryType.INCOME) "Credit" else "Debit",
        onBack = onBack,
        actions = {
            if (entry != null) {
                IconButton(onClick = { ledger.delete(entry) { onDeleted { ledger.save(entry) } } }) {
                    AppIcon(R.drawable.ic_delete, "Delete")
                }
            }
        },
        bottom = {
            PrimaryButton(
                text = "Save",
                modifier = Modifier.fillMaxWidth(),
                enabled = !saving && amountMinor != null && account != null && category != null,
                onClick = {
                    if (amountMinor != null && account != null && category != null) {
                        saving = true
                        ledger.save(
                            Entry(
                                id = entry?.id ?: 0,
                                amountMinor = amountMinor,
                                categoryId = category,
                                accountId = account,
                                date = date,
                                note = note.trim(),
                                createdAt = entry?.createdAt ?: System.currentTimeMillis(),
                            ),
                            onDone = onBack,
                        )
                    }
                },
            )
        },
    ) {
        AmountField(amount, "Amount", focusOnOpen = entry == null)
        Choice(
            label = if (type == CategoryType.INCOME) "Into" else "From",
            options = accounts,
            selected = { it.id == accountId },
            onSelect = { accountId = it.id },
            text = { it.name },
        )
        // A balance correction keeps its built-in category.
        if (entry == null || categories.any { it.id == entry.categoryId }) {
            Choice(
                label = "Category",
                options = categories,
                selected = { it.id == categoryId },
                onSelect = { categoryId = it.id },
                text = { it.name },
            )
        } else {
            Label("Balance correction")
        }
        NoteField(note) { note = it }
        DateButton(date) { date = it }
    }
}

/** Moves money between two accounts, or edits a transfer if [id] is given. */
@Composable
fun TransferScreen(
    ledger: LedgerViewModel,
    id: Long?,
    onBack: () -> Unit,
    onDeleted: (undo: () -> Unit) -> Unit,
) {
    val existing by produceState<Transfer?>(null, id) { if (id != null) value = ledger.transfer(id) }
    if (id != null && existing == null) return
    val transfer = existing

    val accounts = ledger.accounts.collectAsStateWithLifecycle().value.orEmpty()

    val amount = rememberTextFieldState(transfer?.let { amountInput(it.amountMinor) }.orEmpty())
    var fromId by rememberSaveable { mutableStateOf(transfer?.fromAccountId) }
    var toId by rememberSaveable { mutableStateOf(transfer?.toAccountId) }
    var date by rememberSaveable { mutableStateOf(transfer?.date ?: LocalDate.now()) }
    var note by rememberSaveable { mutableStateOf(transfer?.note.orEmpty()) }
    var saving by remember { mutableStateOf(false) }

    val amountMinor = parseMinor(amount.text.toString())?.takeIf { it > 0 }
    val from = fromId
    val to = toId

    FormScreen(
        title = "Transfer",
        onBack = onBack,
        actions = {
            if (transfer != null) {
                IconButton(onClick = { ledger.delete(transfer) { onDeleted { ledger.save(transfer) } } }) {
                    AppIcon(R.drawable.ic_delete, "Delete")
                }
            }
        },
        bottom = {
            PrimaryButton(
                text = "Save",
                modifier = Modifier.fillMaxWidth(),
                enabled = !saving && amountMinor != null && from != null && to != null,
                onClick = {
                    if (amountMinor != null && from != null && to != null) {
                        saving = true
                        ledger.save(
                            Transfer(
                                id = transfer?.id ?: 0,
                                amountMinor = amountMinor,
                                fromAccountId = from,
                                toAccountId = to,
                                date = date,
                                note = note.trim(),
                                createdAt = transfer?.createdAt ?: System.currentTimeMillis(),
                            ),
                            onDone = onBack,
                        )
                    }
                },
            )
        },
    ) {
        AmountField(amount, "Amount", focusOnOpen = transfer == null)
        // Choosing the same account on both sides moves the other side out of the way.
        Choice("From", accounts, { it.id == fromId }, { if (toId == it.id) toId = fromId; fromId = it.id }, { it.name })
        Choice("To", accounts, { it.id == toId }, { if (fromId == it.id) fromId = toId; toId = it.id }, { it.name })
        NoteField(note) { note = it }
        DateButton(date) { date = it }
    }
}

@Composable
private fun NoteField(note: String, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = note,
        onValueChange = onChange,
        modifier = Modifier.fillMaxWidth(),
        label = { Text("Note (optional)") },
        singleLine = true,
    )
}
