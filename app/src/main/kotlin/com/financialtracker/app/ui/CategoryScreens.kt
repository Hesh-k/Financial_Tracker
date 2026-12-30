package com.financialtracker.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.financialtracker.app.R
import com.financialtracker.app.data.Category
import com.financialtracker.app.data.CategoryType

fun CategoryType.label() = if (this == CategoryType.INCOME) "Credit" else "Debit"

@Composable
fun CategoriesScreen(ledger: LedgerViewModel, onBack: () -> Unit, open: (Screen) -> Unit) {
    val categories = ledger.categories.collectAsStateWithLifecycle().value ?: return
    FormScreen("Categories and budgets", onBack) {
        CategoryType.entries.reversed().forEach { type ->
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(type.label(), style = MaterialTheme.typography.titleMedium)
                Card {
                    categories.filter { it.type == type }.forEach { category ->
                        Column(
                            Modifier.fillMaxWidth().clickable { open(Screen.EditCategory(type, category.id)) }
                                .padding(horizontal = 16.dp, vertical = 12.dp)
                        ) {
                            Text(category.name)
                            category.budgetMinor?.let { Label("Budget ${rupees(it)} a month") }
                        }
                    }
                    Text(
                        "Add category",
                        Modifier.fillMaxWidth().clickable { open(Screen.EditCategory(type)) }.padding(16.dp),
                        color = MaterialTheme.colorScheme.primary,
                        style = MaterialTheme.typography.titleMedium,
                    )
                }
            }
        }
    }
}

@Composable
fun CategoryScreen(
    ledger: LedgerViewModel,
    type: CategoryType,
    id: Long?,
    onBack: () -> Unit,
    showMessage: (String) -> Unit,
) {
    val categories = ledger.categories.collectAsStateWithLifecycle().value ?: return
    val category = categories.find { it.id == id }
    if (id != null && category == null) return

    var name by rememberSaveable { mutableStateOf(category?.name.orEmpty()) }
    val budget = rememberTextFieldState(category?.budgetMinor?.let(::amountInput).orEmpty())
    var saving by remember { mutableStateOf(false) }
    val budgetMinor = parseMinor(budget.text.toString())

    FormScreen(
        title = category?.name ?: "Add ${type.label().lowercase()} category",
        onBack = onBack,
        actions = {
            if (category != null) {
                IconButton(onClick = {
                    ledger.deleteCategory(category.id) { deleted ->
                        if (deleted) onBack()
                        showMessage(if (deleted) "Category deleted" else "This category is in use, so it can't be deleted")
                    }
                }) { AppIcon(R.drawable.ic_delete, "Delete") }
            }
        },
        bottom = {
            PrimaryButton(
                text = "Save",
                modifier = Modifier.fillMaxWidth(),
                enabled = !saving && name.isNotBlank() && (budget.text.isEmpty() || budgetMinor != null),
                onClick = {
                    saving = true
                    val changed = (category ?: Category(name = "", type = type))
                        .copy(name = name.trim(), budgetMinor = budgetMinor?.takeIf { it > 0 })
                    ledger.save(changed, onBack)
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
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
        )
        if (type == CategoryType.EXPENSE) {
            AmountField(budget, "Monthly budget (optional)")
        }
    }
}
