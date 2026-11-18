# Project: Budgeteer — student budget tracker 

## What the app is
An Android app that helps students manage a monthly budget. Students log expenses,
set a monthly budget with optional per-category limits, and see where their money
is going. Expenses can be entered in any currency (trips abroad, online purchases);
live exchange rates convert them into GBP, the app's fixed home currency, in which
all totals, budgets and limits are kept. It is a coursework submission, so clarity
and correctness matter more than feature count.

## Fixed technical constraints
- Package / applicationId is already com.jude.budgeteer. Do not change it.
- Kotlin, Jetpack Compose, Material 3. Single-activity app.
- Min SDK 26, target/compile SDK 37.
- Keep the AGP, Kotlin and Compose plugin versions already in the project
  (AGP 9.5.1, Kotlin compose plugin 2.2.10). Ask me before changing any of them.
- Use the version catalog (gradle/libs.versions.toml) for every new dependency.
- Architecture: MVVM with unidirectional data flow. One ViewModel per screen,
  each exposing a single immutable `UiState` data class via `StateFlow`.
  Composables collect with `collectAsStateWithLifecycle`.
- Screen composables are split into a stateful wrapper (gets the ViewModel)
  and a stateless content composable (takes state + lambdas) so it can be previewed.
- Data layer: Repository pattern. Room (with KSP) is the single source of truth;
  the network refreshes Room, the UI reads from Room.
- Networking: Retrofit + kotlinx.serialization converter, HTTPS only.
  API: https://open.er-api.com/v6/latest/{BASE} (no key; attribution required in
  the app's About section). Each successful fetch is saved as a daily rate snapshot
  in Room, so rate history comes from our own stored data, not a second API.
- Navigation: Navigation Compose with type-safe routes (@Serializable objects/data classes).
- Dependency injection: a simple manual AppContainer in the Application class
  (no Hilt). ViewModels are created with a ViewModelProvider.Factory.
- Background work: WorkManager periodic job (daily) to refresh rates and check budgets.
- Money is NEVER a Double. Store amounts as Long minor units (pence/cents) plus an
  ISO currency code; use BigDecimal for conversion with explicit rounding.
- Each transaction stores its original amount + currency AND the converted amount in
  the home currency plus the rate used, so past totals don't change when rates move.

## Screens
Four tabs in a bottom bar (Dashboard, Transactions, Currency, Settings). Add and
Transaction detail are pushed on top of Transactions and hide the bottom bar.
1. Dashboard: this month's spending vs budget in GBP, remaining amount,
   progress bar, a simple category breakdown chart drawn with Compose Canvas, and
   categories that are over or close (80%) to their limit.
2. Transactions: LazyColumn of the month's expenses, grouped by date, filter by category,
   month switcher. Foreign-currency items show both the original amount and the GBP amount.
   Tapping an expense opens it as its own route (`TransactionDetailRoute(id)`).
3. Transaction detail / edit: view, edit, delete (with confirm dialog); returns to the
   list after delete or Up/Back. Back while editing discards the edit first.
4. Add transaction: amount, currency (defaults to GBP), category, date,
   optional note, with validation. If a foreign currency is chosen, show the live
   converted GBP amount before saving.
5. Currency: convert between GBP and another currency, current rate
   and when it was fetched, small history chart from stored snapshots, manual refresh.
6. Settings: monthly budget, category limits, budget alerts switch, About/attribution.
   The home currency is not a setting; it is the `HOME_CURRENCY` constant (GBP).

Default categories suited to students: Rent, Groceries, Eating out, Transport,
Course materials, Social, Subscriptions, Other.

## Behaviour that must be right
- State survives rotation (it lives in ViewModels / Room, not `remember`).
- Every screen has real loading, empty and error states. Network failure falls back
  to the last cached rate and clearly shows its age ("Rates from 2 days ago").
  If no rate has ever been fetched for a currency, explain that and block saving a
  foreign-currency expense rather than guessing.
- Errors are caught in the repository/ViewModel and turned into UiState fields,
  shown via Snackbar or inline message, never a crash or a silent failure.
- Landscape: every screen is single-pane and scrolls, so nothing is clipped.
- Rates: downloaded when the stored GBP rates are older than 12 hours (on opening the
  Currency screen, picking a foreign currency, or the daily job) or when the user taps
  Refresh. Outcomes are UPDATED, OFFLINE or FAILED, each with a clear message.
  API responses are validated (result, base, timestamps, rate range, numbers only)
  before anything is stored.
- Notifications via WorkManager: one budget alert when spending reaches 80% of the
  monthly budget, at most once per month (remembered as a single "last alerted month"
  preference). Category limits are dashboard warnings only. Request POST_NOTIFICATIONS
  at runtime, when the user turns alerts on, and handle refusal.

## Security baseline (needed for the security review)
- Permissions: INTERNET and POST_NOTIFICATIONS only.
- android:allowBackup="false" (or data-extraction rules excluding the database).
- Network security config disallowing cleartext traffic.
- Validate/sanitise API responses and user input; never trust either.
- R8 minification enabled for release builds.

## Code style — avoid "generated-looking" code
- Prefer the simplest thing that works. No speculative abstractions, no base classes,
  generic wrappers, use-case layers or interfaces with a single implementation
  unless there's a concrete reason. Fewer, well-named files beat many tiny ones.
- Packages by feature under com.jude.budgeteer: `ui/dashboard`, `ui/transactions`,
  `ui/currency`, `ui/settings`, `ui/theme`, `data/local`, `data/remote`,
  `data/repository`, `work`, `di`.
- Comments explain WHY and any non-obvious decision, not what the next line does.
  Keep comments short and only where something isn't obvious; no KDoc blocks. Cite any third-party snippet
  at the point of use (Harvard webpage format, as a comment).
- UI: restrained Material 3. A custom colour scheme with one accent colour, consistent
  8dp spacing, real typography hierarchy. No emoji, no gradients, no "Welcome back!"
  banners, no decorative cards-inside-cards, no placeholder lorem ipsum. Copy should
  be short, plain and specific.
- All user-facing strings in strings.xml. Content descriptions on icons.
- No dead code, no commented-out code, no TODOs left without explanation.
- Add focused unit tests for money conversion/rounding and for at least one ViewModel.

## How to work with me
- Work ONE milestone at a time, then stop. Summarise what you changed, any decisions
  or trade-offs, and anything I should test manually on the emulator.
- Do NOT run git commit or push. I review and commit each milestone myself.
  Suggest a commit message when you finish.
- Build with `gradlew.bat assembleDebug` (and `gradlew.bat test` when relevant)
  before saying a milestone is done.
- If a requirement is ambiguous, ask rather than inventing features.
- Do not write design.md, security-review.md or tool-review.md unless I ask.

## Milestones
1. Dependencies, package structure, theme, AppContainer, navigation shell with empty screens.
2. Room entities/DAOs + repository; Transactions list, Add, Detail/Edit working offline
   (home currency only at this stage).
3. Retrofit rates API, rate snapshots, foreign-currency expenses with conversion,
   Currency screen, offline fallback and error handling.
4. Dashboard with budget progress, category limits and Canvas chart; Settings (DataStore).
5. WorkManager daily sync, budget-threshold notification, runtime permission flow.
6. Landscape support, polish, empty/error states review, unit tests.
7. Security hardening (backup rules, network config, R8), final review pass.
8. Simplification (done): expense detail as a navigation route instead of a two-pane
   layout; fixed GBP home currency; weekly summary removed; single monthly budget
   alert; 12-hour rate refresh with three outcomes (database v3 drops
   rates.nextUpdateAt via AutoMigration).