package com.jude.budgeteer.ui.transactions

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.jude.budgeteer.R
import com.jude.budgeteer.data.local.Category
import com.jude.budgeteer.ui.theme.BudgeteerTheme
import com.jude.budgeteer.ui.theme.Spacing
import java.time.LocalDate

/** Add expense screen: connects [AddTransactionViewModel] to [AddTransactionContent]. */
@Composable
fun AddTransactionScreen(
    onNavigateUp: () -> Unit,
    viewModel: AddTransactionViewModel = viewModel(factory = AddTransactionViewModel.Factory),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(state.saved) {
        if (state.saved) onNavigateUp()
    }

    AddTransactionContent(
        state = state,
        onNavigateUp = onNavigateUp,
        onAmountChange = viewModel::onAmountChange,
        onCurrencyChange = viewModel::onCurrencyChange,
        onCategoryChange = viewModel::onCategoryChange,
        onDateClick = viewModel::onDateClick,
        onDateSelected = viewModel::onDateSelected,
        onDatePickerDismiss = viewModel::onDatePickerDismiss,
        onNoteChange = viewModel::onNoteChange,
        onSave = viewModel::onSave,
        onErrorShown = viewModel::onErrorShown,
    )
}

/** Stateless Add expense layout, previewable with any [AddTransactionUiState]. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddTransactionContent(
    state: AddTransactionUiState,
    onNavigateUp: () -> Unit,
    onAmountChange: (String) -> Unit,
    onCurrencyChange: (String) -> Unit,
    onCategoryChange: (Category) -> Unit,
    onDateClick: () -> Unit,
    onDateSelected: (LocalDate) -> Unit,
    onDatePickerDismiss: () -> Unit,
    onNoteChange: (String) -> Unit,
    onSave: () -> Unit,
    onErrorShown: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val snackbarHostState = remember { SnackbarHostState() }
    val errorText = state.errorMessage?.let { stringResource(it) }
    LaunchedEffect(errorText) {
        if (errorText != null) {
            snackbarHostState.showSnackbar(errorText)
            onErrorShown()
        }
    }

    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.title_add_transaction)) },
                navigationIcon = { UpButton(onClick = onNavigateUp) },
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { innerPadding ->
        if (state.isLoading) {
            Box(
                Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.Center,
            ) { CircularProgressIndicator() }
            return@Scaffold
        }
        TransactionFormFields(
            form = state.form,
            conversion = state.conversion,
            isSaving = state.isSaving,
            onAmountChange = onAmountChange,
            onCurrencyChange = onCurrencyChange,
            onCategoryChange = onCategoryChange,
            onDateClick = onDateClick,
            onDateSelected = onDateSelected,
            onDatePickerDismiss = onDatePickerDismiss,
            onNoteChange = onNoteChange,
            onSave = onSave,
            today = state.today,
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(Spacing.medium),
        )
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
private fun AddTransactionContentPreview() {
    val today = LocalDate.of(2026, 11, 15)
    BudgeteerTheme {
        AddTransactionContent(
            state = AddTransactionUiState(
                form = TransactionFormState(currencyCode = "GBP", date = today),
                conversion = ConversionState(homeCurrency = "GBP", currencies = listOf("GBP")),
                today = today,
                isLoading = false,
            ),
            onNavigateUp = {},
            onAmountChange = {},
            onCurrencyChange = {},
            onCategoryChange = {},
            onDateClick = {},
            onDateSelected = {},
            onDatePickerDismiss = {},
            onNoteChange = {},
            onSave = {},
            onErrorShown = {},
        )
    }
}
