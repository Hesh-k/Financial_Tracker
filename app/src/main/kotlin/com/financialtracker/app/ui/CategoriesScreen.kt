package com.financialtracker.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.financialtracker.app.data.Category
import com.financialtracker.app.data.CategoryType

@Composable
fun CategoriesScreen(ledger: LedgerViewModel, onBack: () -> Unit, showMessage: (String) -> Unit) {
    val categories = ledger.categories.collectAsStateWithLifecycle().value ?: return
    var editing by remember { mutableStateOf<Category?>(null) }

    FormScreen("Categories", onBack) {
        CategoryType.entries.reversed().forEach { type ->
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    if (type == CategoryType.INCOME) "Credit" else "Debit",
                    style = MaterialTheme.typography.titleMedium,
                )
                Card {
                    categories.filter { it.type == type }.forEach { category ->
                        Text(
                            category.name,
                            Modifier.fillMaxWidth().clickable { editing = category }.padding(16.dp),
                        )
                    }
                    Text(
                        "Add category",
                        Modifier.fillMaxWidth().clickable { editing = Category(name = "", type = type) }.padding(16.dp),
                        color = MaterialTheme.colorScheme.primary,
                        style = MaterialTheme.typography.titleMedium,
                    )
                }
            }
        }
    }

    editing?.let { category ->
        val isNew = category.id == 0L
        var name by remember(category) { mutableStateOf(category.name) }
        AlertDialog(
            onDismissRequest = { editing = null },
            title = { Text(if (isNew) "Add category" else "Edit category") },
            text = {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Name") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                )
            },
            confirmButton = {
                TextButton(
                    enabled = name.isNotBlank(),
                    onClick = {
                        ledger.save(category.copy(name = name.trim()))
                        editing = null
                    },
                ) { Text("Save") }
            },
            dismissButton = {
                if (isNew) {
                    TextButton(onClick = { editing = null }) { Text("Cancel") }
                } else {
                    TextButton(onClick = {
                        editing = null
                        ledger.deleteCategory(category.id) { deleted ->
                            showMessage(
                                if (deleted) "Category deleted" else "This category has entries, so it can't be deleted"
                            )
                        }
                    }) { Text("Delete") }
                }
            },
        )
    }
}
