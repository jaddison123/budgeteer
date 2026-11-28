# Budgeteer – App Description and Design

**Developer:** Jude Addison 2612909

**App Title:** Budgeteer

## App Overview

“Budgeteer” is a budget tracker for students, the user can log transactions in a variety of currency’s, which can be converted to GBP using live exchange rates.

**Core Functions**

- Add, delete and edit transactions/expenses (Must: UI and Interactivity)
- Data kept while rotating the screen (Must: State management)
- Monthly list of expenses grouped by day, switches between months and filters by category (Should: Lists)
- Tap to view an expense/transaction (Should: Navigation)
- Live exchange rates (Should: Internet Data)
- Error messages when offline or invalid input (Should: Error Handling)
- Expenses/Exchange rates saved using Room for offline use (Could: Room)

## UI/UX Design & The View Layer
### Orientation Wireframes

| Dashboard | Transactions | Add expense |
|---|---|---|
| <img src="docs/screenshots/dashboard.png" width="220"> | <img src="docs/screenshots/transactions.png" width="220"> | <img src="docs/screenshots/add-expense.png" width="220"> |

| Expense detail | Currency | Settings |
|---|---|---|
| <img src="docs/screenshots/expense-detail.png" width="220"> | <img src="docs/screenshots/currency.png" width="220"> | <img src="docs/screenshots/settings.png" width="220"> |

| Add expense (landscape) | Dashboard (landscape) |
|---|---|
| <img src="docs/screenshots/add-expense-landscape.png" width="340"> | <img src="docs/screenshots/dashboard-landscape.png" width="340"> |




### Compose UI Structure

**The App shell `BudgeteerApp`**

- `Scaffold` which the page frame sits in
- `NavigationBar` has 4 tabs at the bottom,
- `TopAppBar` is used on each screen for titles

**Dashboard `DashboardContent`**

- `Card` contained in `BudgetHeader` which summarizes spending and budget,
- `LinearProgressIndicator` shows how much has been spent.
- `CategoryList` shows a list of category’s under

**Transactions `TransactionsContent`**

- `MonthSwitcher` which has 2 `IconButton`s to switch months.
- `TransactionList` is a `LazyColumn` that has date headers and expenses.
- `FloatingActionButton` which opens the Add screen

**Adding Expenses `AddTransactionContent` and Expense detail `TransactionDetailContent`**

- `TransactionFormFields` as a form, this uses `OutlinedTextField` for typing
- `CurrencyField` is for choosing currency,
- `CategoryField` is for choosing category,
- `ExpenseDatePicker` is for the date, and `ConversionPreview` shows the currency conversion amount
- Expense details have edit/delete buttons, `AlertDialog` confirms deletion

**Currency `CurrencyContent`**

- `SectionCard` contains `CurrencyField` and `Converter` which has `OutlinedTextField` for amount, also contains a swap button to swap direction.
- `RatePanel` shows the exchange rate and it’s its last update, with an `IconButton` in the `TopAppBar` to update the rates

**Settings `SettingsContent`**

- has `SettingRow` which opens `BudgetDialog` to set monthly budget
- `CircularProgressIndicator` is on screens that load data
- Save/Delete/Refresh errors appear in `Snackbar`, loading errors appear as a message

### State Hoisting

All 6 screen content composables (`DashboardContent`, `TransactionsContent`, `AddTransactionContent`, `TransactionDetailContent`, `CurrencyContent`, `SettingsContent`) as well as the components in them (`TransactionList`, `MonthSwitcher`, `TransactionFormFields`) are stateless, these all receive data and event lambdas as parameters. State gets hoisted to every screen’s Viewmodel, and its stateful wrapper (eg. `TransactionsScreen`) collects it

Navigation is hoisted to `BudgeteerApp`. `CurrencyField` and `CategoryField` use `rememberSaveable`, and `ExpenseDatePicker` uses `rememberDatePickerState` to keep UI state

```kotlin
@Composable
fun TransactionsScreen(
    onAddClick: () -> Unit,
    onTransactionClick: (Long) -> Unit,
    viewModel: TransactionsViewModel = viewModel(factory = TransactionsViewModel.Factory),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    TransactionsContent(
        state = state,
        onAddClick = onAddClick,
        onTransactionClick = onTransactionClick,
        onPreviousMonth = viewModel::onPreviousMonth,
        onNextMonth = viewModel::onNextMonth,
        onCategoryFilterChange = viewModel::onCategoryFilterChange,
    )
}
```

### Responsive Design

Both screen orientations have 1 layout. Screens scroll and stretch (`verticalScroll`, `LazyColumn`) to the width available to ensure no elements are cutoff in landscape. The window will resize atop of the keyboard while `CurrencyField` shows a full screen picker that keeps search results visible. There's light and dark color schemes, rounded edges and spacing that adhere to Material Design Guidelines, using Google's Material 3 Components.

## MVVM Architecture & State Management

### The ViewModel

Budgeteer contains 6 ViewModels:

- `DashboardViewModel`, `TransactionsViewModel`, `AddTransactionViewModel`, `TransactionDetailViewModel`, `CurrencyViewModel` and `SettingsViewModel`.

Each of these has 1 UI state class (e.g. `TransactionsUiState` which hold `month`, `categoryFilter`, `isLoading`, `days`, and `errorMessage`) in a private `MutableStateFlow` and exposes it as a read only `StateFlow` called `uiState`. Viewmodels can survive changes in its configuration so the state is kept, `TransactionDetailViewModel` will read the expense ID from `SavedStateHandle`

### Unidirectional Data Flow

While the users creates a foreign currency expense, choosing the currency calls `onCurrencyChange()` in `AddTransactionViewModel`, which loads the stored exchange rate.

`ConversionPreview` shows the amount of GBP, clicking “Save” will call `onSave()` which validates amount/rate/category/date. If it’s valid `TransactionRepository.add()` will convert the amount using `BigDecimal` and inserts into room. `saved` will return the user to the list.

The room’s `Flow` updates `TransactionsViewModel` which shows the new transaction. Any failure’s shown in `Snackbar` using `errorMessage`

**Map of data flow**

```
View                         ViewModel                     Data
CurrencyField / Save  ──▶  AddTransactionViewModel  ──▶  TransactionRepository ──▶ Room
   (event up)              validate(), convert              add() → insert
                                                                           │
TransactionList  ◀──  TransactionsViewModel.uiState  ◀────── Flow ─────────┘
   (state down)
```

### The Model (Data Layer)

Data splits into:

- `data/remote` Which holds the `ExchangeRateApi`
- `data/repository` Which holds the repositories
- `data/local` which holds room entities and DAOs

Money stores as whole pence `Long`, and rates as `BigDecimal`

`AppContainer` makes the API, Database and repositories, while Viewmodels receive from factories.

`TransactionRepository` can store expenses in room, whereas `SettingsRepository` stores the budget in DataStore, `RateRepository` downloads and validates exchange rates and saves them to the Room, which the UI reads from which lets the saved rates work offline

### Schemas

Room stores 2 entities, every expense keeps its original amount, the GBP amount and the exchange rate used, so past totals don't change, rates are stored per currency per day. The app only receives JSON `GET /v6/latest/GBP` while `validate()` looks at each response before it saves

```kotlin
@Entity(tableName = "transactions", indices = [Index("date")])
data class TransactionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val amountMinor: Long,
    val currencyCode: String,
    val convertedAmountMinor: Long,
    val homeCurrencyCode: String,
    val rateUsed: BigDecimal, // 1 home = rateUsed foreign, 1 for GBP expenses
    val rateUpdatedAt: Instant? = null,
    val category: Category,
    val date: LocalDate,
    val note: String?,
    val createdAt: Instant,
)

@Entity(tableName = "rates", primaryKeys = ["baseCode", "currencyCode", "date"])
data class RateEntity(
    val baseCode: String,
    val currencyCode: String,
    val date: LocalDate,
    val rate: BigDecimal, // 1 baseCode = rate currencyCode
    val providerUpdatedAt: Instant,
    val fetchedAt: Instant,
)
```

```json
{
  "result": "success",
  "base_code": "GBP",
  "time_last_update_unix": 1764201600,
  "time_next_update_unix": 1764288000,
  "rates": { "EUR": 1.17, "USD": 1.27 }
}
```

## Navigation & Resilience

The `NavHost` in `BudgeteerApp` contains 4 tab destinations:

- `DashboardRoute`
- `TransactionsRoute`, `AddTransactionRoute` and `TransactionDetailRoute` opens from transactions
- `CurrencyRoute`
- `SettingsRoute`

```
NavHost (BudgeteerApp)
├── DashboardRoute ──(Set budget)──▶ SettingsRoute
├── TransactionsRoute
│   ├──(+)──────────▶ AddTransactionRoute
│   └──(tap expense)▶ TransactionDetailRoute(id)
├── CurrencyRoute
└── SettingsRoute
```

The Routes are `@Serializable` objects, `TransactionDetailRoute(val id: Long)` is a data class while `TransactionDetailViewModel` reads the ID using `savedStateHandle.toRoute()` and loads the expense from Room

Network problems are caught in `RateRepository` and return as `FAILED` or `OFFLINE`. Errors from database return `Result.failure`, These are turned into UI state by ViewModels, which is shown in the `Snackbar` or screen, and the last saved rate if offline

| Offline | Validation errors | Empty month | Delete confirmation |
|---|---|---|---|
| <img src="docs/screenshots/currency-offline.png" width="170"> | <img src="docs/screenshots/form-errors.png" width="170"> | <img src="docs/screenshots/empty-month.png" width="170"> | <img src="docs/screenshots/delete-confirm.png" width="170"> |