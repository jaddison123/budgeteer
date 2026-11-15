package com.jude.budgeteer.ui.settings

import android.Manifest
import android.content.Intent
import android.os.Build
import android.provider.Settings as SystemSettings
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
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
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.jude.budgeteer.BuildConfig
import com.jude.budgeteer.R
import com.jude.budgeteer.data.formatAmount
import com.jude.budgeteer.data.local.Category
import com.jude.budgeteer.data.repository.Settings
import com.jude.budgeteer.ui.currency.CurrencyField
import com.jude.budgeteer.ui.currency.RatesAttribution
import com.jude.budgeteer.ui.currency.currencyName
import com.jude.budgeteer.ui.theme.BudgeteerTheme
import com.jude.budgeteer.ui.theme.Spacing
import com.jude.budgeteer.ui.transactions.labelRes
import com.jude.budgeteer.work.hasNotificationPermission
import com.jude.budgeteer.work.notificationsAllowed

/** Settings tab: connects [SettingsViewModel] to [SettingsContent]. */
@Composable
fun SettingsScreen(viewModel: SettingsViewModel = viewModel(factory = SettingsViewModel.Factory)) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val activity = LocalActivity.current
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        // After a refusal, Android only shows its prompt again while this returns true.
        // The permission (and so this check) only exists from Android 13.
        val canAskAgain = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU || (
            activity != null &&
                ActivityCompat.shouldShowRequestPermissionRationale(activity, Manifest.permission.POST_NOTIFICATIONS)
            )
        viewModel.onPermissionResult(granted, canAskAgain)
    }
    LaunchedEffect(state.requestPermission) {
        if (!state.requestPermission) return@LaunchedEffect
        viewModel.onPermissionRequestLaunched()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            viewModel.onPermissionResult(granted = true, canAskAgain = true)
        }
    }
    // Re-checked on every resume because the user may have just come back from system settings.
    LifecycleResumeEffect(Unit) {
        viewModel.onNotificationAvailabilityChecked(notificationsAllowed(context))
        onPauseOrDispose { }
    }
    SettingsContent(
        state = state,
        actions = SettingsActions(
            onHomeCurrencySelected = viewModel::onHomeCurrencySelected,
            onHomeCurrencyConfirm = viewModel::onHomeCurrencyConfirm,
            onHomeCurrencyDismiss = viewModel::onHomeCurrencyDismiss,
            onBudgetClick = viewModel::onBudgetClick,
            onLimitClick = viewModel::onLimitClick,
            onDialogTextChange = viewModel::onDialogTextChange,
            onDialogSave = viewModel::onDialogSave,
            onDialogRemove = viewModel::onDialogRemove,
            onDialogDismiss = viewModel::onDialogDismiss,
            onMessageShown = viewModel::onMessageShown,
            onNotificationToggle = { kind, enabled ->
                viewModel.onNotificationToggle(kind, enabled, hasNotificationPermission(context))
            },
            onOpenNotificationSettings = {
                context.startActivity(
                    Intent(SystemSettings.ACTION_APP_NOTIFICATION_SETTINGS)
                        .putExtra(SystemSettings.EXTRA_APP_PACKAGE, context.packageName),
                )
            },
        ),
    )
}

/** Callbacks for [SettingsContent], grouped because the screen has several dialogs. */
data class SettingsActions(
    val onHomeCurrencySelected: (String) -> Unit,
    val onHomeCurrencyConfirm: () -> Unit,
    val onHomeCurrencyDismiss: () -> Unit,
    val onBudgetClick: () -> Unit,
    val onLimitClick: (Category) -> Unit,
    val onDialogTextChange: (String) -> Unit,
    val onDialogSave: () -> Unit,
    val onDialogRemove: () -> Unit,
    val onDialogDismiss: () -> Unit,
    val onMessageShown: () -> Unit,
    val onNotificationToggle: (NotificationKind, Boolean) -> Unit,
    val onOpenNotificationSettings: () -> Unit,
)

/** Stateless Settings layout: money settings, category limits and About. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsContent(
    state: SettingsUiState,
    actions: SettingsActions,
    modifier: Modifier = Modifier,
) {
    val snackbarHostState = remember { SnackbarHostState() }
    val messageText = state.message?.let { message ->
        val main = stringResource(message.text, *message.args.toTypedArray())
        message.detail?.let { stringResource(R.string.message_with_detail, main, stringResource(it)) } ?: main
    }
    LaunchedEffect(messageText) {
        if (messageText != null) {
            snackbarHostState.showSnackbar(messageText)
            actions.onMessageShown()
        }
    }

    Scaffold(
        modifier = modifier,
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
        val currency = settings.homeCurrency
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState()),
        ) {
            SectionHeader(R.string.settings_section_money)
            Column(
                modifier = Modifier.padding(horizontal = Spacing.medium),
                verticalArrangement = Arrangement.spacedBy(Spacing.small),
            ) {
                CurrencyField(
                    selected = currency,
                    currencies = state.currencies,
                    onSelect = actions.onHomeCurrencySelected,
                    label = stringResource(R.string.field_home_currency),
                )
                val changingTo = state.changingTo
                if (changingTo != null) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(Spacing.small),
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        Text(
                            text = stringResource(R.string.home_currency_converting, changingTo),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                } else {
                    Text(
                        text = stringResource(R.string.home_currency_help),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            SettingRow(
                title = stringResource(R.string.setting_monthly_budget),
                value = settings.monthlyBudgetMinor?.let { formatAmount(it, currency) }
                    ?: stringResource(R.string.value_not_set),
                onClick = actions.onBudgetClick,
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
                    text = stringResource(R.string.limits_exceed_budget, formatAmount(state.limitsTotalMinor, currency)),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(horizontal = Spacing.medium, vertical = Spacing.small),
                )
            }
            Category.entries.forEach { category ->
                SettingRow(
                    title = stringResource(category.labelRes),
                    value = settings.categoryLimits[category]?.let { formatAmount(it, currency) }
                        ?: stringResource(R.string.value_no_limit),
                    onClick = { actions.onLimitClick(category) },
                )
            }

            HorizontalDivider(modifier = Modifier.padding(vertical = Spacing.small))
            SectionHeader(R.string.settings_section_notifications)
            SwitchRow(
                title = R.string.setting_budget_alerts,
                description = R.string.setting_budget_alerts_help,
                checked = settings.budgetAlertsEnabled,
                onCheckedChange = { actions.onNotificationToggle(NotificationKind.BUDGET_ALERTS, it) },
            )
            SwitchRow(
                title = R.string.setting_weekly_summary,
                description = R.string.setting_weekly_summary_help,
                checked = settings.weeklySummaryEnabled,
                onCheckedChange = { actions.onNotificationToggle(NotificationKind.WEEKLY_SUMMARY, it) },
            )
            NotificationWarning(state, actions.onOpenNotificationSettings)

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

    state.dialog?.let { dialog -> AmountDialog(dialog, settings = state.settings, actions = actions) }
    state.pendingHomeCurrency?.let { code ->
        AlertDialog(
            onDismissRequest = actions.onHomeCurrencyDismiss,
            title = { Text(stringResource(R.string.home_currency_confirm_title, code)) },
            text = { Text(stringResource(R.string.home_currency_confirm_message, currencyName(code))) },
            confirmButton = {
                TextButton(onClick = actions.onHomeCurrencyConfirm) { Text(stringResource(R.string.action_switch)) }
            },
            dismissButton = {
                TextButton(onClick = actions.onHomeCurrencyDismiss) { Text(stringResource(R.string.action_cancel)) }
            },
        )
    }
}

@Composable
private fun SectionHeader(@StringRes title: Int) {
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

/** A whole row that toggles, so the label is part of the touch target and read with the switch. */
@Composable
private fun SwitchRow(
    @StringRes title: Int,
    @StringRes description: Int,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    ListItem(
        headlineContent = { Text(stringResource(title)) },
        supportingContent = { Text(stringResource(description)) },
        trailingContent = { Switch(checked = checked, onCheckedChange = null) },
        modifier = Modifier.toggleable(value = checked, role = Role.Switch, onValueChange = onCheckedChange),
    )
}

/** Explains why notifications won't appear, with a way to fix it when only system settings can. */
@Composable
private fun NotificationWarning(state: SettingsUiState, onOpenSettings: () -> Unit) {
    val message = when {
        state.permissionDenial == PermissionDenial.CAN_ASK_AGAIN -> R.string.notif_permission_denied
        state.permissionDenial == PermissionDenial.BLOCKED -> R.string.notif_permission_blocked
        state.showBlockedWarning -> R.string.notif_system_blocked
        else -> return
    }
    Column(modifier = Modifier.padding(horizontal = Spacing.medium)) {
        Text(
            text = stringResource(message),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.error,
        )
        if (state.permissionDenial != PermissionDenial.CAN_ASK_AGAIN) {
            TextButton(onClick = onOpenSettings) { Text(stringResource(R.string.action_open_settings)) }
        }
    }
}

@Composable
private fun AboutLine(text: String) {
    Text(text = text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun AmountDialog(dialog: AmountDialogState, settings: Settings, actions: SettingsActions) {
    val title = when (val target = dialog.target) {
        BudgetTarget.Monthly -> stringResource(R.string.setting_monthly_budget)
        is BudgetTarget.Limit -> stringResource(R.string.limit_dialog_title, stringResource(target.category.labelRes))
    }
    AlertDialog(
        onDismissRequest = actions.onDialogDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = dialog.text,
                onValueChange = actions.onDialogTextChange,
                label = { Text(stringResource(R.string.field_amount)) },
                suffix = { Text(settings.homeCurrency) },
                isError = dialog.error != null,
                supportingText = dialog.error?.let { { Text(stringResource(it)) } },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = {
            TextButton(onClick = actions.onDialogSave) { Text(stringResource(R.string.action_save)) }
        },
        dismissButton = {
            Row {
                if (dialog.canRemove) {
                    TextButton(onClick = actions.onDialogRemove) { Text(stringResource(R.string.action_remove)) }
                }
                TextButton(onClick = actions.onDialogDismiss) { Text(stringResource(R.string.action_cancel)) }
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
                    homeCurrency = "GBP",
                    monthlyBudgetMinor = 60_000,
                    categoryLimits = mapOf(Category.GROCERIES to 20_000, Category.EATING_OUT to 5_000),
                ),
                currencies = listOf("EUR", "GBP", "USD"),
            ),
            actions = SettingsActions(
                onHomeCurrencySelected = {}, onHomeCurrencyConfirm = {}, onHomeCurrencyDismiss = {},
                onBudgetClick = {}, onLimitClick = {}, onDialogTextChange = {}, onDialogSave = {},
                onDialogRemove = {}, onDialogDismiss = {}, onMessageShown = {},
                onNotificationToggle = { _, _ -> }, onOpenNotificationSettings = {},
            ),
        )
    }
}
