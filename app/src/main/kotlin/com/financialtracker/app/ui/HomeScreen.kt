package com.financialtracker.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.financialtracker.app.R

@Composable
fun HomeScreen(viewModel: HomeViewModel = viewModel(factory = HomeViewModel.Factory)) {
    val loaded by viewModel.totals.collectAsStateWithLifecycle()
    val totals = loaded ?: return

    Column(
        modifier = Modifier.fillMaxSize().safeDrawingPadding().padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(24.dp),
    ) {
        Column {
            Text(stringResource(R.string.balance), style = MaterialTheme.typography.labelLarge)
            Text(formatMinor(totals.balanceMinor), style = MaterialTheme.typography.displayMedium)
        }
        Row(Modifier.fillMaxWidth()) {
            Amount(stringResource(R.string.income), totals.incomeMinor, Modifier.weight(1f))
            Amount(stringResource(R.string.spent), totals.spentMinor, Modifier.weight(1f))
        }
    }
}

@Composable
private fun Amount(label: String, amountMinor: Long, modifier: Modifier = Modifier) {
    Column(modifier) {
        Text(label, style = MaterialTheme.typography.labelLarge)
        Text(formatMinor(amountMinor), style = MaterialTheme.typography.titleLarge)
    }
}
