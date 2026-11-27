package com.jude.budgeteer.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.jude.budgeteer.BuildConfig
import com.jude.budgeteer.R
import com.jude.budgeteer.data.HOME_CURRENCY
import com.jude.budgeteer.data.formatAmount
import com.jude.budgeteer.data.local.Category
import com.jude.budgeteer.data.repository.Settings
import com.jude.budgeteer.ui.currency.RatesAttribution
import com.jude.budgeteer.ui.theme.BudgeteerTheme
import com.jude.budgeteer.ui.theme.Spacing
import com.jude.budgeteer.ui.transactions.labelRes

@Composable
fun SettingsScreen(viewModel: SettingsViewModel = viewModel(factory = SettingsViewModel.Factory)) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    SettingsContent(
        state = state,
        onBudgetClick = viewModel::onBudgetClick,
        onLimitClick = viewModel::onLimitClick,
        onDialogTextChange = viewModel::onDialogTextChange,
        onDialogSave = viewModel::onDialogSave,
        onDialogRemove = viewModel::onDialogRemove,
        onDialogDismiss = viewModel::onDialogDismiss,
        onMessageShown = viewModel::onMessageShown,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsContent(
    state: SettingsUiState,
    onBudgetClick: () -> Unit,
    onLimitClick: (Category) -> Unit,
    onDialogTextChange: (String) -> Unit,
    onDialogSave: () -> Unit,
    onDialogRemove: () -> Unit,
    onDialogDismiss: () -> Unit,
    onMessageShown: () -> Unit,
) {
    val snackbarHostState = remember { SnackbarHostState() }
    val messageText = state.message?.let { stringResource(it) }
    LaunchedEffect(messageText) {
        if (messageText != null) {
            snackbarHostState.showSnackbar(messageText)
            onMessageShown()
        }
    }

    Scaffold(
        topBar = { TopAppBar(title = { Text(stringResource(R.string.title_settings)) }) },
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
        val settings = state.settings
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState()),
        ) {
            SectionHeader(R.string.settings_section_money)
            SettingRow(
                title = stringResource(R.string.setting_monthly_budget),
                value = settings.monthlyBudgetMinor?.let { formatAmount(it, HOME_CURRENCY) }
                    ?: stringResource(R.string.value_not_set),
                onClick = onBudgetClick,
            )

            HorizontalDivider(modifier = Modifier.padding(vertical = Spacing.small))
            SectionHeader(R.string.settings_section_limits)
            Text(
                text = stringResource(R.string.limits_help),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = Spacing.medium),
            )
            val budget = settings.monthlyBudgetMinor
            if (budget != null && state.limitsTotalMinor > budget) {
                Text(
                    text = stringResource(R.string.limits_exceed_budget, formatAmount(state.limitsTotalMinor, HOME_CURRENCY)),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(horizontal = Spacing.medium, vertical = Spacing.small),
                )
            }
            for (category in Category.entries) {
                SettingRow(
                    title = stringResource(category.labelRes),
                    value = settings.categoryLimits[category]?.let { formatAmount(it, HOME_CURRENCY) }
                        ?: stringResource(R.string.value_no_limit),
                    onClick = { onLimitClick(category) },
                )
            }

            HorizontalDivider(modifier = Modifier.padding(vertical = Spacing.small))
            SectionHeader(R.string.settings_section_about)
            Column(
                modifier = Modifier.padding(horizontal = Spacing.medium, vertical = Spacing.small),
                verticalArrangement = Arrangement.spacedBy(Spacing.small),
            ) {
                AboutLine(stringResource(R.string.about_version, BuildConfig.VERSION_NAME))
                RatesAttribution()
                AboutLine(stringResource(R.string.about_rates_frequency))
                AboutLine(stringResource(R.string.about_icons))
            }
        }
    }

    val dialog = state.dialog
    if (dialog != null) {
        AmountDialog(dialog, onDialogTextChange, onDialogSave, onDialogRemove, onDialogDismiss)
    }
}

@Composable
private fun SectionHeader(title: Int) {
    Text(
        text = stringResource(title),
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = Spacing.medium, end = Spacing.medium, top = Spacing.medium, bottom = Spacing.small),
    )
}

@Composable
private fun SettingRow(title: String, value: String, onClick: () -> Unit) {
    ListItem(
        headlineContent = { Text(title) },
        trailingContent = { Text(value, style = MaterialTheme.typography.bodyLarge) },
        modifier = Modifier.clickable(onClick = onClick),
    )
}

@Composable
private fun AboutLine(text: String) {
    Text(text = text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun AmountDialog(
    dialog: AmountDialogState,
    onTextChange: (String) -> Unit,
    onSave: () -> Unit,
    onRemove: () -> Unit,
    onDismiss: () -> Unit,
) {
    val title = if (dialog.category == null) {
        stringResource(R.string.setting_monthly_budget)
    } else {
        stringResource(R.string.limit_dialog_title, stringResource(dialog.category.labelRes))
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = dialog.text,
                onValueChange = onTextChange,
                label = { Text(stringResource(R.string.field_amount)) },
                suffix = { Text(HOME_CURRENCY) },
                isError = dialog.error != null,
                supportingText = dialog.error?.let { { Text(stringResource(it)) } },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = {
            TextButton(onClick = onSave) { Text(stringResource(R.string.action_save)) }
        },
        dismissButton = {
            Row {
                if (dialog.canRemove) {
                    TextButton(onClick = onRemove) { Text(stringResource(R.string.action_remove)) }
                }
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
            }
        },
    )
}

@Preview(showBackground = true)
@Composable
private fun SettingsContentPreview() {
    BudgeteerTheme {
        SettingsContent(
            state = SettingsUiState(
                isLoading = false,
                settings = Settings(
                    monthlyBudgetMinor = 60_000,
                    categoryLimits = mapOf(Category.GROCERIES to 20_000, Category.EATING_OUT to 5_000),
                ),
            ),
            onBudgetClick = {}, onLimitClick = {}, onDialogTextChange = {}, onDialogSave = {},
            onDialogRemove = {}, onDialogDismiss = {}, onMessageShown = {},
        )
    }
}
