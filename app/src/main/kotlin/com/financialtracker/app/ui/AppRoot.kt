package com.financialtracker.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.runtime.toMutableStateList
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.financialtracker.app.R
import com.financialtracker.app.data.ActivityItem
import com.financialtracker.app.data.CategoryType
import java.io.Serializable
import kotlinx.coroutines.launch

/** Serializable so that the open screens survive locking and rotation. */
sealed interface Screen : Serializable {
    data object Home : Screen
    data object History : Screen
    data object Summary : Screen
    data object Accounts : Screen
    data class EditEntry(val type: CategoryType, val id: Long? = null) : Screen
    data class EditTransfer(val id: Long? = null) : Screen
    data class EditAccount(val id: Long? = null) : Screen
    data object Settings : Screen
    data class EditLoan(val person: Long? = null, val id: Long? = null) : Screen
    data object Categories : Screen
    data class EditCategory(val type: CategoryType, val id: Long? = null) : Screen
    data object Recurring : Screen
    data class EditRecurring(val id: Long? = null) : Screen
}

fun ActivityItem.editScreen(): Screen = when {
    type != null -> Screen.EditEntry(type, id)
    fromPerson || toPerson -> Screen.EditLoan(id = id)
    else -> Screen.EditTransfer(id)
}

private class Tab(val screen: Screen, val label: String, val icon: Int)

private val TABS = listOf(
    Tab(Screen.Home, "Home", R.drawable.ic_home),
    Tab(Screen.History, "History", R.drawable.ic_history),
    Tab(Screen.Summary, "Summary", R.drawable.ic_summary),
    Tab(Screen.Accounts, "Accounts", R.drawable.ic_accounts),
)

private val StackSaver = listSaver<SnapshotStateList<Screen>, Screen>(
    save = { it.toList() },
    restore = { it.toMutableStateList() },
)

@Composable
fun AppRoot() {
    val ledger: LedgerViewModel = viewModel(factory = LedgerViewModel.Factory)
    val backup: BackupViewModel = viewModel(factory = BackupViewModel.Factory)
    val backupState = backup.state.collectAsStateWithLifecycle().value

    val stack = rememberSaveable(saver = StackSaver) { mutableStateListOf(Screen.Home) }
    val saved = rememberSaveableStateHolder()
    val snackbars = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val current = stack.last()

    fun open(screen: Screen) {
        if (screen == stack.last()) return
        if (TABS.any { it.screen == screen }) {
            // Home stays underneath, so Back from another tab returns to it.
            while (stack.size > 1) saved.removeState(stack.removeAt(stack.lastIndex))
            if (screen != Screen.Home) stack.add(screen)
        } else {
            stack.add(screen)
        }
    }

    // Takes the screen it leaves, so that a late callback cannot close a different one.
    fun close(screen: Screen) {
        if (stack.size > 1 && stack.last() == screen) {
            stack.removeAt(stack.lastIndex)
            saved.removeState(screen)
        }
    }

    fun showMessage(text: String) {
        scope.launch { snackbars.showSnackbar(text) }
    }

    fun offerUndo(undo: () -> Unit) {
        scope.launch {
            // With an action the default is to stay forever, on top of the Credit and Debit buttons.
            val result = snackbars.showSnackbar("Deleted", "Undo", duration = SnackbarDuration.Short)
            if (result == SnackbarResult.ActionPerformed) undo()
        }
    }

    // This screen is rebuilt at every unlock, so due entries appear as soon as the app opens.
    LaunchedEffect(Unit) {
        ledger.addDueEntries { showMessage(if (it == 1) "Added 1 recurring entry" else "Added $it recurring entries") }
    }

    BackHandler(enabled = stack.size > 1) { close(current) }

    val isTab = TABS.any { it.screen == current }
    Scaffold(
        snackbarHost = { SnackbarHost(snackbars) },
        bottomBar = {
            if (isTab) {
                NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                    TABS.forEach { tab ->
                        NavigationBarItem(
                            selected = tab.screen == current,
                            onClick = { open(tab.screen) },
                            icon = { AppIcon(tab.icon, null) },
                            label = { Text(tab.label) },
                        )
                    }
                }
            }
        },
    ) { padding ->
        // Full-screen forms handle the system bars and keyboard themselves.
        Box(if (isTab) Modifier.padding(padding) else Modifier) {
            saved.SaveableStateProvider(current) {
                val back = { close(current) }
                when (current) {
                    Screen.Home -> HomeScreen(ledger, backupState?.lastError.takeIf { backupState?.connected == true }, ::open)
                    Screen.History -> HistoryScreen(ledger, ::open)
                    Screen.Summary -> SummaryScreen(ledger, ::open)
                    Screen.Accounts -> AccountsScreen(ledger, ::open)
                    is Screen.EditEntry -> EntryScreen(ledger, current.type, current.id, back) { undo ->
                        back()
                        offerUndo(undo)
                    }
                    is Screen.EditTransfer -> TransferScreen(ledger, current.id, back) { undo ->
                        back()
                        offerUndo(undo)
                    }
                    is Screen.EditAccount -> AccountScreen(ledger, current.id, back, ::open, ::showMessage)
                    Screen.Settings -> SettingsScreen(ledger, backup, back, ::open, ::showMessage)
                    is Screen.EditLoan -> LoanScreen(ledger, current.person, current.id, back) { undo ->
                        back()
                        offerUndo(undo)
                    }
                    Screen.Categories -> CategoriesScreen(ledger, back, ::open)
                    is Screen.EditCategory -> CategoryScreen(ledger, current.type, current.id, back, ::showMessage)
                    Screen.Recurring -> RecurringListScreen(ledger, back, ::open)
                    is Screen.EditRecurring -> RecurringScreen(ledger, current.id, back, ::showMessage)
                }
            }
        }
    }
}
