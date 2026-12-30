package com.financialtracker.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.text.KeyboardOptions
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.financialtracker.app.R
import com.financialtracker.app.data.AccountBalance
import com.financialtracker.app.data.AccountType
import com.financialtracker.app.data.own
import com.financialtracker.app.data.people
import kotlin.math.abs

@Composable
fun AccountsScreen(ledger: LedgerViewModel, open: (Screen) -> Unit, modifier: Modifier = Modifier) {
    val all = ledger.accounts.collectAsStateWithLifecycle().value ?: return
    val accounts = all.own()
    val people = all.people()
    Column(modifier.fillMaxSize()) {
        Column(
            modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(24.dp),
        ) {
            Column {
                Label("Total money")
                Text(rupees(accounts.sumOf { it.balanceMinor }), style = MaterialTheme.typography.displaySmall)
            }
            Card { accounts.forEach { AccountRow(it) { open(Screen.EditAccount(it.id)) } } }
            Label("Tap an account to rename it or correct its balance.")
            Section("Lent and borrowed") {
                if (people.isEmpty()) {
                    EmptyMessage("No one owes anyone", "Money you lend or borrow is not counted as spending or income.")
                }
                people.forEach { PersonRow(it) { open(Screen.EditAccount(it.id)) } }
                Text(
                    "Lend or borrow",
                    Modifier.fillMaxWidth().clickable { open(Screen.EditLoan()) }.padding(16.dp),
                    color = MaterialTheme.colorScheme.primary,
                    style = MaterialTheme.typography.titleMedium,
                )
            }
        }
        Row(Modifier.padding(16.dp, 8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            SecondaryButton("Transfer", { open(Screen.EditTransfer()) }, Modifier.weight(1f), accounts.size > 1)
            PrimaryButton("Add bank", { open(Screen.EditAccount()) }, Modifier.weight(1f))
        }
    }
}

@Composable
private fun PersonRow(person: AccountBalance, onClick: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).heightIn(min = 56.dp)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(person.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Label(owesLabel(person.balanceMinor))
        }
        if (person.balanceMinor != 0L) {
            Text(rupees(abs(person.balanceMinor)), style = MaterialTheme.typography.titleMedium)
        }
    }
}

private fun owesLabel(balanceMinor: Long) = when {
    balanceMinor > 0 -> "Owes you"
    balanceMinor < 0 -> "You owe"
    else -> "Settled"
}

/** Adds a bank, or renames an account and corrects its balance if [id] is given. */
@Composable
fun AccountScreen(
    ledger: LedgerViewModel,
    id: Long?,
    onBack: () -> Unit,
    open: (Screen) -> Unit,
    showMessage: (String) -> Unit,
) {
    val accounts = ledger.accounts.collectAsStateWithLifecycle().value ?: return
    val account = accounts.find { it.id == id }
    if (id != null && account == null) return
    val isPerson = account?.type == AccountType.PERSON

    var name by rememberSaveable { mutableStateOf(account?.name.orEmpty()) }
    val balance = rememberTextFieldState(account?.let { amountInput(it.balanceMinor) }.orEmpty())
    var saving by remember { mutableStateOf(false) }

    // The balance can change while this form is open, for example when a repayment is recorded from
    // it. Follow the change unless the user has typed, or saving would "correct" it back.
    var shownMinor by rememberSaveable { mutableStateOf(account?.balanceMinor) }
    LaunchedEffect(account?.balanceMinor) {
        val now = account?.balanceMinor
        val before = shownMinor
        if (now != null && before != null && now != before && balance.text.toString() == amountInput(before)) {
            balance.setTextAndPlaceCursorAtEnd(amountInput(now))
        }
        shownMinor = now
    }
    val balanceMinor = parseMinor(balance.text.toString())

    FormScreen(
        title = account?.name ?: "Add bank",
        onBack = onBack,
        actions = {
            if (account != null && account.type != AccountType.CASH) {
                IconButton(onClick = {
                    ledger.deleteAccount(account.id) { deleted ->
                        if (deleted) onBack()
                        showMessage(if (deleted) "${account.name} deleted" else "${account.name} is in use, so it can't be deleted")
                    }
                }) { AppIcon(R.drawable.ic_delete, "Delete") }
            }
        },
        bottom = {
            PrimaryButton(
                text = "Save",
                modifier = Modifier.fillMaxWidth(),
                enabled = !saving && name.isNotBlank() && balanceMinor != null,
                onClick = {
                    if (balanceMinor != null) {
                        saving = true
                        if (account == null) {
                            ledger.addBank(name.trim(), balanceMinor, onBack)
                        } else {
                            ledger.updateAccount(account.id, name.trim(), balanceMinor, onBack)
                        }
                    }
                },
            )
        },
    ) {
        OutlinedTextField(
            value = name,
            onValueChange = { name = it },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("Name") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
        )
        if (account != null && isPerson) {
            SecondaryButton("Record money given or received", { open(Screen.EditLoan(account.id)) }, Modifier.fillMaxWidth())
        }
        AmountField(
            state = balance,
            label = when {
                account == null -> "Balance now (use minus for a credit card you owe)"
                isPerson -> "Owes you (minus if you owe them)"
                else -> "Actual balance"
            },
            allowNegative = true,
        )
        if (account != null && balanceMinor != null && balanceMinor != account.balanceMinor) {
            val difference = balanceMinor - account.balanceMinor
            Label(
                rupees(abs(difference)) +
                    (if (difference > 0) " more" else " less") + " than the app shows. " +
                    "If the account already has entries, this is saved as a balance correction."
            )
        }
    }
}
