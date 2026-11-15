package com.jude.budgeteer.ui.transactions

import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.jude.budgeteer.R
import com.jude.budgeteer.data.formatAmount
import com.jude.budgeteer.data.formatRate
import com.jude.budgeteer.data.local.Category
import com.jude.budgeteer.data.local.TransactionEntity
import com.jude.budgeteer.ui.theme.BudgeteerTheme
import com.jude.budgeteer.ui.theme.Spacing
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/**
 * Expense detail: connects [TransactionDetailViewModel] to [TransactionDetailContent]. Shown
 * full screen on narrow layouts and as the right-hand pane on wide ones. The ViewModel is
 * keyed by [transactionId], so an edit in progress survives rotation in either layout.
 */
@Composable
fun TransactionDetailScreen(
    transactionId: Long,
    onNavigateUp: () -> Unit,
    modifier: Modifier = Modifier,
    showUpButton: Boolean = true,
    viewModel: TransactionDetailViewModel = viewModel(
        key = "detail-$transactionId",
        factory = TransactionDetailViewModel.factory(transactionId),
    ),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(state.deleted) {
        if (state.deleted) onNavigateUp()
    }

    TransactionDetailContent(
        state = state,
        showUpButton = showUpButton,
        modifier = modifier,
        actions = TransactionDetailActions(
            onNavigateUp = onNavigateUp,
            onEditClick = viewModel::onEditClick,
            onCancelEdit = viewModel::onCancelEdit,
            onAmountChange = viewModel::onAmountChange,
            onCurrencyChange = viewModel::onCurrencyChange,
            onCategoryChange = viewModel::onCategoryChange,
            onDateClick = viewModel::onDateClick,
            onDateSelected = viewModel::onDateSelected,
            onDatePickerDismiss = viewModel::onDatePickerDismiss,
            onNoteChange = viewModel::onNoteChange,
            onSave = viewModel::onSave,
            onDeleteClick = viewModel::onDeleteClick,
            onDeleteDismiss = viewModel::onDeleteDismiss,
            onDeleteConfirm = viewModel::onDeleteConfirm,
            onErrorShown = viewModel::onErrorShown,
        ),
    )
}

/**
 * Callbacks for [TransactionDetailContent], grouped because the screen has view, edit and
 * delete modes and listing every lambda separately made call sites hard to read.
 */
data class TransactionDetailActions(
    val onNavigateUp: () -> Unit,
    val onEditClick: () -> Unit,
    val onCancelEdit: () -> Unit,
    val onAmountChange: (String) -> Unit,
    val onCurrencyChange: (String) -> Unit,
    val onCategoryChange: (Category) -> Unit,
    val onDateClick: () -> Unit,
    val onDateSelected: (LocalDate) -> Unit,
    val onDatePickerDismiss: () -> Unit,
    val onNoteChange: (String) -> Unit,
    val onSave: () -> Unit,
    val onDeleteClick: () -> Unit,
    val onDeleteDismiss: () -> Unit,
    val onDeleteConfirm: () -> Unit,
    val onErrorShown: () -> Unit,
)

/** Stateless detail layout: loading, not found, error, view mode or edit mode. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TransactionDetailContent(
    state: TransactionDetailUiState,
    actions: TransactionDetailActions,
    modifier: Modifier = Modifier,
    /** False in the two-pane layout, where the list is already visible beside the detail. */
    showUpButton: Boolean = true,
) {
    val isEditing = state.editForm != null
    // In edit mode, system Back cancels the edit instead of leaving the screen.
    BackHandler(enabled = isEditing, onBack = actions.onCancelEdit)

    val snackbarHostState = remember { SnackbarHostState() }
    val errorText = state.errorMessage?.let { stringResource(it) }
    LaunchedEffect(errorText) {
        if (errorText != null) {
            snackbarHostState.showSnackbar(errorText)
            actions.onErrorShown()
        }
    }

    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        stringResource(
                            if (isEditing) R.string.title_edit_transaction else R.string.title_transaction_detail,
                        ),
                    )
                },
                navigationIcon = {
                    if (isEditing) {
                        IconButton(onClick = actions.onCancelEdit) {
                            Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.action_cancel_edit))
                        }
                    } else if (showUpButton) {
                        UpButton(onClick = actions.onNavigateUp)
                    }
                },
                actions = {
                    if (!isEditing && state.transaction != null) {
                        IconButton(onClick = actions.onEditClick) {
                            Icon(Icons.Filled.Edit, contentDescription = stringResource(R.string.action_edit))
                        }
                        IconButton(onClick = actions.onDeleteClick, enabled = !state.isDeleting) {
                            Icon(Icons.Filled.Delete, contentDescription = stringResource(R.string.action_delete))
                        }
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { innerPadding ->
        val contentModifier = Modifier
            .fillMaxSize()
            .padding(innerPadding)
            .padding(Spacing.medium)
        val transaction = state.transaction
        when {
            state.isLoading -> Box(contentModifier, contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            state.loadError != null -> CenteredMessage(state.loadError, contentModifier)
            state.notFound -> CenteredMessage(R.string.transaction_not_found, contentModifier)
            transaction == null -> Unit
            state.editForm != null -> TransactionFormFields(
                form = state.editForm,
                conversion = state.conversion,
                isSaving = state.isSaving,
                onAmountChange = actions.onAmountChange,
                onCurrencyChange = actions.onCurrencyChange,
                onCategoryChange = actions.onCategoryChange,
                onDateClick = actions.onDateClick,
                onDateSelected = actions.onDateSelected,
                onDatePickerDismiss = actions.onDatePickerDismiss,
                onNoteChange = actions.onNoteChange,
                onSave = actions.onSave,
                today = state.today,
                modifier = contentModifier,
            )
            else -> TransactionDetails(transaction, contentModifier)
        }
    }

    if (state.showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = actions.onDeleteDismiss,
            title = { Text(stringResource(R.string.delete_confirm_title)) },
            text = { Text(stringResource(R.string.delete_confirm_message)) },
            confirmButton = {
                TextButton(onClick = actions.onDeleteConfirm) { Text(stringResource(R.string.action_delete)) }
            },
            dismissButton = {
                TextButton(onClick = actions.onDeleteDismiss) { Text(stringResource(R.string.action_cancel)) }
            },
        )
    }
}

@Composable
private fun TransactionDetails(transaction: TransactionEntity, modifier: Modifier = Modifier) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(Spacing.medium)) {
        Text(
            text = formatAmount(transaction.amountMinor, transaction.currencyCode),
            style = MaterialTheme.typography.headlineLarge,
        )
        if (transaction.currencyCode != transaction.homeCurrencyCode) {
            DetailRow(R.string.field_converted, convertedDescription(transaction))
        }
        DetailRow(R.string.field_category, stringResource(transaction.category.labelRes))
        DetailRow(
            R.string.field_date,
            transaction.date.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL)),
        )
        DetailRow(R.string.field_note, transaction.note ?: stringResource(R.string.note_none))
    }
}

/** "£9.45 at 1 GBP = 1.32207 USD (rates from 14 Nov 2026)", using the rate saved with the expense. */
@Composable
private fun convertedDescription(transaction: TransactionEntity): String {
    val converted = formatAmount(transaction.convertedAmountMinor, transaction.homeCurrencyCode)
    val rate = stringResource(
        R.string.rate_line,
        transaction.homeCurrencyCode,
        formatRate(transaction.rateUsed),
        transaction.currencyCode,
    )
    val ratesFrom = transaction.rateUpdatedAt ?: return stringResource(R.string.converted_at, converted, rate)
    val date = ratesFrom.atZone(ZoneId.systemDefault()).toLocalDate()
        .format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM))
    return stringResource(R.string.converted_at_dated, converted, rate, date)
}

@Composable
private fun DetailRow(@StringRes label: Int, value: String) {
    Column {
        Text(
            text = stringResource(label),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(text = value, style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
private fun CenteredMessage(@StringRes message: Int, modifier: Modifier = Modifier) {
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Text(
            text = stringResource(message),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

private val previewActions = TransactionDetailActions(
    onNavigateUp = {}, onEditClick = {}, onCancelEdit = {}, onAmountChange = {}, onCurrencyChange = {},
    onCategoryChange = {}, onDateClick = {}, onDateSelected = {}, onDatePickerDismiss = {},
    onNoteChange = {}, onSave = {}, onDeleteClick = {}, onDeleteDismiss = {},
    onDeleteConfirm = {}, onErrorShown = {},
)

@Preview(showBackground = true)
@Composable
private fun TransactionDetailContentPreview() {
    BudgeteerTheme {
        TransactionDetailContent(
            state = TransactionDetailUiState(
                today = LocalDate.of(2026, 11, 15),
                conversion = ConversionState(homeCurrency = "GBP", currencies = listOf("GBP")),
                isLoading = false,
                transaction = TransactionEntity(
                    id = 1,
                    amountMinor = 1250,
                    currencyCode = "GBP",
                    convertedAmountMinor = 1250,
                    homeCurrencyCode = "GBP",
                    rateUsed = BigDecimal.ONE,
                    category = Category.GROCERIES,
                    date = LocalDate.of(2026, 11, 9),
                    note = "Weekly shop",
                    createdAt = Instant.EPOCH,
                ),
            ),
            actions = previewActions,
        )
    }
}
