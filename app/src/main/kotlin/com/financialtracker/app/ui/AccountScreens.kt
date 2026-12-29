package com.financialtracker.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.text.KeyboardOptions
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.financialtracker.app.R
import com.financialtracker.app.data.AccountType
import kotlin.math.abs

@Composable
fun AccountsScreen(ledger: LedgerViewModel, open: (Screen) -> Unit, modifier: Modifier = Modifier) {
    val accounts = ledger.accounts.collectAsStateWithLifecycle().value ?: return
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
        }
        Row(Modifier.padding(16.dp, 8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            SecondaryButton("Transfer", { open(Screen.EditTransfer()) }, Modifier.weight(1f), accounts.size > 1)
            PrimaryButton("Add bank", { open(Screen.EditAccount()) }, Modifier.weight(1f))
        }
    }
}

/** Adds a bank, or renames an account and corrects its balance if [id] is given. */
@Composable
fun AccountScreen(ledger: LedgerViewModel, id: Long?, onBack: () -> Unit, showMessage: (String) -> Unit) {
    val accounts = ledger.accounts.collectAsStateWithLifecycle().value ?: return
    val account = accounts.find { it.id == id }
    if (id != null && account == null) return

    var name by rememberSaveable { mutableStateOf(account?.name.orEmpty()) }
    val balance = rememberTextFieldState(account?.let { amountInput(it.balanceMinor) }.orEmpty())
    var saving by remember { mutableStateOf(false) }
    val balanceMinor = parseMinor(balance.text.toString())

    FormScreen(
        title = account?.name ?: "Add bank",
        onBack = onBack,
        actions = {
            if (account?.type == AccountType.BANK) {
                IconButton(onClick = {
                    ledger.deleteAccount(account.id) { deleted ->
                        if (deleted) onBack()
                        showMessage(if (deleted) "Bank deleted" else "This bank has entries, so it can't be deleted")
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
        AmountField(balance, if (account == null) "Balance now" else "Actual balance", allowNegative = true)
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
