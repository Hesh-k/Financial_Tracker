package com.financialtracker.app.ui

import androidx.annotation.DrawableRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.OutputTransformation
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.insert
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.financialtracker.app.R
import com.financialtracker.app.data.ActivityItem
import com.financialtracker.app.data.CategoryType
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

/** A full screen above the tabs: title bar, scrolling content, and an optional action in thumb reach. */
@Composable
fun FormScreen(
    title: String,
    onBack: () -> Unit,
    actions: @Composable RowScope.() -> Unit = {},
    bottom: @Composable (ColumnScope.() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(Modifier.fillMaxSize().safeDrawingPadding().imePadding()) {
        Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { AppIcon(R.drawable.ic_back, "Back") }
            Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
            actions()
        }
        Column(
            modifier = Modifier.weight(1f).verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(24.dp),
            content = content,
        )
        if (bottom != null) {
            Column(Modifier.fillMaxWidth().padding(16.dp), content = bottom)
        }
    }
}

@Composable
fun AppIcon(@DrawableRes id: Int, description: String?) = Icon(painterResource(id), description)

@Composable
fun PrimaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    Button(onClick, modifier.heightIn(min = 56.dp), enabled = enabled) { Text(text) }
}

@Composable
fun SecondaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    OutlinedButton(onClick, modifier.heightIn(min = 56.dp), enabled = enabled) { Text(text) }
}

@Composable
fun Label(text: String, modifier: Modifier = Modifier) {
    Text(
        text, modifier,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/** Commas are dropped, so a pasted "1,000" cannot be misread as "1.00". */
private fun amountFilter(allowNegative: Boolean) = InputTransformation {
    val typed = asCharSequence().toString()
    val cleaned = typed.filterNot { it == ',' || it == ' ' }
    if (!isAmountInput(cleaned, allowNegative)) {
        revertAllChanges()
    } else if (cleaned != typed) {
        replace(0, length, cleaned)
    }
}

/** Shows 1250000 as 1,250,000 while the field itself keeps only the digits. */
private val GroupThousands = OutputTransformation {
    val text = asCharSequence().toString()
    val start = if (text.startsWith('-')) 1 else 0
    val end = text.indexOf('.').let { if (it < 0) text.length else it }
    var position = end - 3
    while (position > start) {
        insert(position, ",")
        position -= 3
    }
}

@Composable
fun AmountField(
    state: TextFieldState,
    label: String,
    modifier: Modifier = Modifier,
    allowNegative: Boolean = false,
    focusOnOpen: Boolean = false,
) {
    val focus = remember { FocusRequester() }
    var focused by rememberSaveable { mutableStateOf(false) }
    if (focusOnOpen) {
        LaunchedEffect(Unit) {
            if (!focused) focus.requestFocus()
            focused = true
        }
    }
    val style = MaterialTheme.typography.displaySmall.copy(color = MaterialTheme.colorScheme.onSurface)
    Column(modifier.fillMaxWidth()) {
        Label(label)
        BasicTextField(
            state = state,
            modifier = Modifier.fillMaxWidth().focusRequester(focus).semantics { contentDescription = label },
            inputTransformation = remember(allowNegative) { amountFilter(allowNegative) },
            outputTransformation = GroupThousands,
            lineLimits = TextFieldLineLimits.SingleLine,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            textStyle = style,
            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
            decorator = { field ->
                Row {
                    Text("Rs. ", style = style, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Box {
                        if (state.text.isEmpty()) {
                            Text("0", style = style, color = MaterialTheme.colorScheme.outline)
                        }
                        field()
                    }
                }
            },
        )
    }
}

@Composable
fun <T> Choice(
    label: String,
    options: List<T>,
    selected: (T) -> Boolean,
    onSelect: (T) -> Unit,
    text: (T) -> String,
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Label(label)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            options.forEach { option ->
                FilterChip(
                    selected = selected(option),
                    onClick = { onSelect(option) },
                    label = { Text(text(option), Modifier.padding(vertical = 8.dp)) },
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DateButton(date: LocalDate, onChange: (LocalDate) -> Unit) {
    var open by rememberSaveable { mutableStateOf(false) }
    OutlinedButton(onClick = { open = true }, modifier = Modifier.heightIn(min = 48.dp)) {
        Text(dayLabel(date))
    }
    if (open) {
        // The picker works in UTC midnights, which convert to and from dates exactly.
        val picker = rememberDatePickerState(
            initialSelectedDateMillis = date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        )
        DatePickerDialog(
            onDismissRequest = { open = false },
            confirmButton = {
                TextButton(onClick = {
                    picker.selectedDateMillis?.let {
                        onChange(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate())
                    }
                    open = false
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { open = false }) { Text("Cancel") } },
        ) { DatePicker(picker) }
    }
}

@Composable
fun ActivityRow(item: ActivityItem, showDate: Boolean, onClick: () -> Unit) {
    val title = when {
        item.toPerson -> "Gave to ${item.toAccountName}"
        item.fromPerson -> "Got from ${item.accountName}"
        item.isTransfer -> "Transfer"
        else -> item.categoryName.orEmpty()
    }
    val place = when {
        item.toPerson -> item.accountName
        item.fromPerson -> item.toAccountName
        item.isTransfer -> "${item.accountName} → ${item.toAccountName}"
        else -> item.accountName
    }
    val details = listOfNotNull(
        dayLabel(item.date).takeIf { showDate },
        place,
        item.note.takeIf { it.isNotBlank() },
    ).joinToString(" · ")

    Row(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Label(details)
        }
        Spacer(Modifier.width(16.dp))
        SignedAmount(item.amountMinor, item.type)
    }
}

/** An amount with its direction. A null [type] is a transfer, which has none. */
@Composable
fun SignedAmount(amountMinor: Long, type: CategoryType?) {
    Text(
        text = when (type) {
            CategoryType.INCOME -> "+" + rupees(amountMinor)
            CategoryType.EXPENSE -> rupees(-amountMinor)
            null -> rupees(amountMinor)
        },
        style = MaterialTheme.typography.titleMedium,
        color = when (type) {
            CategoryType.INCOME -> MaterialTheme.colorScheme.primary
            CategoryType.EXPENSE -> MaterialTheme.colorScheme.onSurface
            null -> MaterialTheme.colorScheme.onSurfaceVariant
        },
    )
}

@Composable
fun NoteField(note: String, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = note,
        onValueChange = onChange,
        modifier = Modifier.fillMaxWidth(),
        label = { Text("Note (optional)") },
        singleLine = true,
    )
}

@Composable
fun Section(title: String, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        Card(content)
    }
}

@Composable
fun SettingRow(title: String, details: String? = null, enabled: Boolean = true, onClick: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxWidth().clickable(enabled = enabled, onClick = onClick).heightIn(min = 56.dp)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            title,
            color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outline,
        )
        if (details != null) Label(details)
    }
}

@Composable
fun EmptyMessage(title: String, text: String, modifier: Modifier = Modifier, action: @Composable () -> Unit = {}) {
    Column(modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant)
        action()
    }
}
