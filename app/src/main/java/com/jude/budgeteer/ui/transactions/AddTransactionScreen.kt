package com.jude.budgeteer.ui.transactions

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import com.jude.budgeteer.R
import com.jude.budgeteer.ui.theme.BudgeteerTheme
import com.jude.budgeteer.ui.theme.Spacing

/**
 * Form for logging a new expense.
 * Currently a shell; the form, validation and ViewModel arrive in milestone 2.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddTransactionScreen(
    onNavigateUp: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.title_add_transaction)) },
                navigationIcon = { UpButton(onClick = onNavigateUp) },
            )
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(Spacing.medium),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = stringResource(R.string.add_transaction_not_ready),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
    }
}

/** Top-bar back arrow shared by the screens pushed on top of the Transactions tab. */
@Composable
internal fun UpButton(onClick: () -> Unit) {
    IconButton(onClick = onClick) {
        Icon(
            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
            contentDescription = stringResource(R.string.action_navigate_up),
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun AddTransactionScreenPreview() {
    BudgeteerTheme { AddTransactionScreen(onNavigateUp = {}) }
}
