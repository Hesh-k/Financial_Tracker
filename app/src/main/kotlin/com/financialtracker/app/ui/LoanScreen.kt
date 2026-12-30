package com.financialtracker.app.ui

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.financialtracker.app.R
import com.financialtracker.app.data.Transfer
import com.financialtracker.app.data.own
import com.financialtracker.app.data.people
import java.time.LocalDate

private const val NEW_PERSON = 0L

/**
 * Records money given to or received from a person, or edits it if [id] is given. Lending,
 * borrowing and paying back are all the same thing: a transfer to or from that person.
 */
@Composable
fun LoanScreen(
    ledger: LedgerViewModel,
    person: Long?,
    id: Long?,
    onBack: () -> Unit,
    onDeleted: (undo: () -> Unit) -> Unit,
) {
    val existing by produceState<Transfer?>(null, id) { if (id != null) value = ledger.transfer(id) }
    val all = ledger.accounts.collectAsStateWithLifecycle().value ?: return
    if (id != null && existing == null) return
    val transfer = existing
    val people = all.people()
    val accounts = all.own()

    val amount = rememberTextFieldState(transfer?.let { amountInput(it.amountMinor) }.orEmpty())
    var gave by rememberSaveable {
        mutableStateOf(transfer == null || people.any { it.id == transfer.toAccountId })
    }
    var personId by rememberSaveable {
        val current = transfer?.let { if (gave) it.toAccountId else it.fromAccountId }
        mutableStateOf(current ?: person ?: people.firstOrNull()?.id ?: NEW_PERSON)
    }
    var accountId by rememberSaveable {
        val current = transfer?.let { if (gave) it.fromAccountId else it.toAccountId }
        mutableStateOf(current ?: accounts.first().id)
    }
    var name by rememberSaveable { mutableStateOf("") }
    var date by rememberSaveable { mutableStateOf(transfer?.date ?: LocalDate.now()) }
    var note by rememberSaveable { mutableStateOf(transfer?.note.orEmpty()) }
    var saving by remember { mutableStateOf(false) }

    val amountMinor = parseMinor(amount.text.toString())?.takeIf { it > 0 }
    val isNew = personId == NEW_PERSON

    FormScreen(
        title = "Lent or borrowed",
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
                enabled = !saving && amountMinor != null && (!isNew || name.isNotBlank()),
                onClick = {
                    if (amountMinor != null) {
                        saving = true
                        val build = { withPerson: Long ->
                            Transfer(
                                id = transfer?.id ?: 0,
                                amountMinor = amountMinor,
                                fromAccountId = if (gave) accountId else withPerson,
                                toAccountId = if (gave) withPerson else accountId,
                                date = date,
                                note = note.trim(),
                                createdAt = transfer?.createdAt ?: System.currentTimeMillis(),
                            )
                        }
                        if (isNew) {
                            ledger.saveWithNewPerson(name.trim(), onBack, build)
                        } else {
                            ledger.save(build(personId), onBack)
                        }
                    }
                },
            )
        },
    ) {
        AmountField(amount, "Amount", focusOnOpen = transfer == null)
        Choice("What happened", listOf(true, false), { it == gave }, { gave = it }, {
            if (it) "I gave money" else "I got money"
        })
        if (people.isNotEmpty()) {
            Choice(
                label = "Person",
                options = people.map { it.id } + NEW_PERSON,
                selected = { it == personId },
                onSelect = { personId = it },
                text = { option -> people.find { it.id == option }?.name ?: "New person" },
            )
        }
        if (isNew) {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Person's name") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
            )
        }
        Choice(if (gave) "From" else "Into", accounts, { it.id == accountId }, { accountId = it.id }, { it.name })
        NoteField(note) { note = it }
        DateButton(date) { date = it }
    }
}
