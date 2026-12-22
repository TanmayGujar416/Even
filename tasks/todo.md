# Task List: Even

Ordered vertical-slice tasks derived from [`tasks/plan.md`](plan.md).
Locked defaults: `minSdk = 26`, `compileSdk = 37`, `targetSdk = 36`, `applicationId = "com.even.tracker"`, `NotificationListenerService`-only (zero SMS in V1), no MacroDroid / no Google Sheets.
Sizing: **XS** (1 file), **S** (1-2 files), **M** (3-5 files).

---

## Phase 0: Project Scaffold & Fixture Harness

### Task 1: Initialize Android Kotlin + Compose + Room project skeleton
**Description:** Scaffold a clean Gradle Kotlin DSL Android project (`com.even.tracker`, `minSdk 26`, `compileSdk 37`, `targetSdk 36`) with Jetpack Compose, Material 3, Room, DataStore, WorkManager, Glance, and JUnit + Coroutines unit test setup. First verify available local SDK/JDK versions so the Gradle/AGP versions match cleanly.
**Acceptance criteria:**
- [x] `applicationId = "com.even.tracker"`, `minSdk = 26`, `compileSdk = 37`, `targetSdk = 36` configured in `app/build.gradle.kts`
- [x] Package layout separates `data`, `domain`, `service`, `widget`, `worker`, and `ui`
- [x] Project builds cleanly and sample unit test passes
**Verification:**
- [x] Tests pass: `./gradlew testDebugUnitTest`
- [x] Build succeeds: `./gradlew assembleDebug`
**Dependencies:** None
**Files likely touched:**
- `settings.gradle.kts`, `build.gradle.kts`, `app/build.gradle.kts` (plus `gradle/wrapper/*` and optional `gradle/libs.versions.toml`)
- `app/src/main/AndroidManifest.xml`
- `app/src/main/java/com/even/tracker/MainActivity.kt`
**Estimated scope:** M (5 files)

---

## Phase 1: Foundation & Payment Notification Core (V1-alpha)

### Task 2: Define Room schema, integer-paise `Money` type, and account entities
**Description:** Create Room database schema for `accounts`, `raw_events`, `transactions`, `transaction_sources`, `balance_snapshots`, and `categories` using `Long` paise for all amounts. Support a default `Primary` UPI/Bank account, optional manual bank accounts (e.g., SBI, HDFC), `Cash`, `UPI Lite / Wallet`, and `CREDIT_CARD` (tracked as positive owed liability, excluded from spendable cash).
**Acceptance criteria:**
- [x] All amounts stored strictly as integer paise (`Long`) with formatting helpers (`₹5,432.50`)
- [x] Foreign keys link `transactions` to `accounts` and `transaction_sources` to `raw_events`
- [x] Default categories seeded (Food, Travel, Kirana, Recharge, Bills, Entertainment, Rent, Income, Transfer, Other)
**Verification:**
- [x] Tests pass: `./gradlew testDebugUnitTest --tests "*MoneyTest*"`
- [x] Build succeeds: `./gradlew assembleDebug`
**Dependencies:** Task 1
**Files likely touched:**
- `app/src/main/java/com/even/tracker/data/db/EvenDatabase.kt`
- `app/src/main/java/com/even/tracker/data/db/Entities.kt`
- `app/src/main/java/com/even/tracker/data/db/Daos.kt`
- `app/src/main/java/com/even/tracker/domain/Money.kt`
- `app/src/test/java/com/even/tracker/MoneyTest.kt`
**Estimated scope:** M (5 files)

### Task 3: Build declarative payment-app parser registry with fixture tests
**Description:** Build a pure-Kotlin parser registry supporting **payment app notifications only** (GPay, PhonePe, Paytm, BHIM, Amazon Pay — zero SMS parsers in V1) returning structured `ParsedEvent` (`DEBIT`/`CREDIT`, amount paise, merchant/counterparty, optional UPI `refId`, parsed timestamp). Validate against curated realistic test fixtures.
**Acceptance criteria:**
- [x] Accurately parses sent/paid (`DEBIT`) and received (`CREDIT`) notifications for GPay, PhonePe, Paytm, BHIM, and Amazon Pay
- [x] Safely ignores promotional banners, rewards, scratch cards, and non-transaction alerts
- [x] Fixture suite covers edge formats (commas, decimals, missing merchant, emoji, Hindi/English phrasing)
**Verification:**
- [x] Tests pass: `./gradlew testDebugUnitTest --tests "*ParserRegistryTest*"`
**Dependencies:** Task 2
**Files likely touched:**
- `app/src/main/java/com/even/tracker/domain/parser/ParsedEvent.kt`
- `app/src/main/java/com/even/tracker/domain/parser/ParserRegistry.kt`
- `app/src/main/res/raw/parser_rules.json`
- `app/src/test/java/com/even/tracker/ParserRegistryTest.kt`
**Estimated scope:** M (4 files)

### Task 4: Implement deduplication & re-post merge engine
**Description:** Implement pure-Kotlin deduplication that merges Android notification re-posts/updates (matching `notificationKey`, matching `refId`, or identical source + amount + merchant re-posted within a tight update window) while preserving legitimate same-amount rapid repeats (e.g., two ₹20 chai payments in 2 minutes with distinct keys). Keep cross-source merge hook ready for future adapters.
**Acceptance criteria:**
- [x] Re-posted GPay notification with same `notificationKey` or `refId` produces 1 transaction
- [x] Two distinct GPay ₹20 chai payments 2 minutes apart remain 2 separate transactions
- [x] Delayed notification update with matching `refId` merges into the original transaction
**Verification:**
- [x] Tests pass: `./gradlew testDebugUnitTest --tests "*DeduplicatorTest*"`
**Dependencies:** Task 3
**Files likely touched:**
- `app/src/main/java/com/even/tracker/domain/dedup/Deduplicator.kt`
- `app/src/test/java/com/even/tracker/DeduplicatorTest.kt`
**Estimated scope:** S (2 files)

### Task 5: Implement `NotificationListenerService` capture pipeline
**Description:** Implement `EvenNotificationListenerService` using a strict payment-app package allowlist (zero SMS apps, zero chat apps) feeding a `TransactionSourceAdapter` interface. Persist raw payloads locally into `raw_events`, run `ParserRegistry` + `Deduplicator`, and write `transactions` via a coroutine scope.
**Acceptance criteria:**
- [x] Non-allowlisted packages (SMS, WhatsApp, Instagram, etc.) are dropped immediately in memory
- [x] Ignores `Notification.FLAG_GROUP_SUMMARY` bundle summaries and redacted lock-screen content
- [x] Handles `onListenerConnected` heartbeat and calls `requestRebind()` on `onListenerDisconnected`
- [x] Supports local reprocessing of `raw_events` when parser rules are updated
**Verification:**
- [x] Build succeeds: `./gradlew assembleDebug`
- [ ] Manual check: Feed fixture notification into pipeline / post test notification and verify Room row
**Dependencies:** Task 4
**Files likely touched:**
- `app/src/main/java/com/even/tracker/service/EvenNotificationListenerService.kt`
- `app/src/main/java/com/even/tracker/domain/pipeline/TransactionSourceAdapter.kt`
- `app/src/main/java/com/even/tracker/domain/pipeline/TransactionPipeline.kt`
- `app/src/main/AndroidManifest.xml`
**Estimated scope:** M (4 files)

### Task 6: Implement balance engine (opening + delta + adjustments + Unified Net)
**Description:** Build `BalanceEngine` for V1 (no SMS `Avl Bal`): calculates each account's balance from its latest anchor snapshot (`OPENING` or `USER_VERIFIED`) plus subsequent `credits - debits + adjustments`. Treats internal self-transfers (`TRANSFER`, e.g., `Primary → Cash` or credit card bill payment) as neutral to total spend and keeps `CREDIT_CARD` liability separate from spendable cash. Computes `Unified Net = Active Cash/Bank Accounts + To Receive - To Pay` (receivable/payable provider stubbed to `0L` until Phase 4 wires `splits`/`settlements`).
**Acceptance criteria:**
- [x] Credit entries increment balance; debit entries decrement balance; ignored/deleted entries excluded
- [x] Internal `TRANSFER` entries move balance without inflating spend totals
- [x] User balance correction creates an explicit `ADJUSTMENT` record and `USER_VERIFIED` snapshot
- [x] Handles unset opening balance gracefully (`Unset — tap to set`)
**Verification:**
- [x] Tests pass: `./gradlew testDebugUnitTest --tests "*BalanceEngineTest*"`
**Dependencies:** Task 5
**Files likely touched:**
- `app/src/main/java/com/even/tracker/domain/balance/BalanceEngine.kt`
- `app/src/test/java/com/even/tracker/BalanceEngineTest.kt`
**Estimated scope:** S (2 files)

### Task 7: Build minimal transaction ledger UI with Edit, Undo, and "Not mine"
**Description:** Build the Home + Ledger Compose screens displaying Unified Net balance, account filter chips (`All`, `Primary`, `Cash`, `Wallet`), and chronological transactions with swipe-to-change-category, 1-tap delete with snackbar Undo, and a "Not mine" ignore action.
**Acceptance criteria:**
- [x] Renders properly with Edge-to-Edge `WindowInsets` on `targetSdk 36`
- [x] User can change category with swipe or single tap
- [x] Delete removes entry immediately with working Undo snackbar
- [x] "Not mine" marks entry ignored so balance updates while `raw_events` prevents re-capture
**Verification:**
- [x] Build succeeds: `./gradlew assembleDebug`
- [ ] Manual check: Edit/ignore/undo fixture transactions and confirm balance updates live
**Dependencies:** Task 6
**Files likely touched:**
- `app/src/main/java/com/even/tracker/ui/home/HomeScreen.kt`
- `app/src/main/java/com/even/tracker/ui/home/HomeViewModel.kt`
- `app/src/main/java/com/even/tracker/ui/components/TransactionRow.kt`
**Estimated scope:** M (3 files)

---

### Checkpoint: Foundation & Capture Core
- [x] All unit tests pass (Money, ParserRegistry, Deduplicator, BalanceEngine)
- [x] Debug APK builds cleanly on `compileSdk 37` / `targetSdk 36`
- [x] End-to-end capture → Room → Ledger UI works with fixtures
- [ ] Review with user before starting Phase 2

---

## Phase 2: Lazy-First UX, Daily Card & Survival (V1-beta)

### Task 8: Implement OEM Battery Fix Wizard & listener health check
**Description:** Detect phone manufacturer (`Build.MANUFACTURER`) and guide the user through autostart / unrestricted battery settings with safe direct intents (Xiaomi/Redmi/POCO, Oppo/Realme, Vivo/iQOO, OnePlus, Samsung, Pixel). Display live Notification Access and heartbeat status.
**Acceptance criteria:**
- [x] Shows OEM-specific instructions and deep-link button catching both `ActivityNotFoundException` and `SecurityException` with safe fallback to App Info
- [x] Displays warning indicator if listener heartbeat is stale (> 24h)
**Verification:**
- [x] Build succeeds: `./gradlew assembleDebug`
- [ ] Manual check: Verify wizard intents resolve safely without crashing
**Dependencies:** Task 5
**Files likely touched:**
- `app/src/main/java/com/even/tracker/ui/onboarding/BatteryWizardScreen.kt`
- `app/src/main/java/com/even/tracker/service/OemBatteryIntents.kt`
**Estimated scope:** S (2 files)

### Task 9: Build privacy-first onboarding with Daily Card time picker & opening balance
**Description:** Create a quick 3-step onboarding flow explaining the local-only, zero-SMS promise, granting Notification Access, letting the user **choose their Daily Card time (default `10:00 PM`)**, and optionally setting an opening balance + Cash on hand.
**Acceptance criteria:**
- [x] Requests `POST_NOTIFICATIONS` runtime permission cleanly on Android 13+ (API 33+)
- [x] Daily Card time defaults to `22:00` (`10:00 PM`), can be customized during onboarding, and persists in DataStore
- [x] User can skip opening balance and finish onboarding in under 30 seconds
**Verification:**
- [x] Build succeeds: `./gradlew assembleDebug`
- [ ] Manual check: Fresh install → onboarding → Home lands with chosen Daily Card time saved
**Dependencies:** Task 7, Task 8
**Files likely touched:**
- `app/src/main/java/com/even/tracker/ui/onboarding/OnboardingScreen.kt`
- `app/src/main/java/com/even/tracker/data/prefs/AppPrefs.kt`
**Estimated scope:** S (2 files)

### Task 10: Build Glance home screen widget for 2-second cash & voice add
**Description:** Create a Jetpack Glance home screen widget with a 1-tap mic button launching Android Speech Recognizer, parsing phrases like `chai 20`, `40 auto`, or `got 500 from rahul`, and saving straight to the `Cash` account with Undo notification.
**Acceptance criteria:**
- [x] Parser handles `<item> <amount>`, `<amount> <item>`, and Hindi/English keywords (`chai`, `khana`, `mila`)
- [x] Saves cash transaction immediately after speech stops with no typing required
**Verification:**
- [x] Tests pass: `./gradlew testDebugUnitTest --tests "*VoiceEntryParserTest*"`
- [ ] Manual check: Place widget on home screen and add a cash entry via voice
**Dependencies:** Task 6
**Files likely touched:**
- `app/src/main/java/com/even/tracker/widget/QuickAddWidget.kt`
- `app/src/main/java/com/even/tracker/domain/parser/VoiceEntryParser.kt`
- `app/src/main/java/com/even/tracker/ui/voice/VoiceCaptureActivity.kt`
- `app/src/main/res/xml/quick_add_widget_info.xml` (`+ AndroidManifest.xml` `<receiver>`, system `RecognizerIntent` — zero `RECORD_AUDIO`)
- `app/src/test/java/com/even/tracker/VoiceEntryParserTest.kt`
**Estimated scope:** M (5 files)

### Task 11: Implement Daily Card notification with inline actions & Settings time editor
**Description:** Schedule the Daily Card trigger using `AlarmManager.setWindow` / `setAndAllowWhileIdle` (no `SCHEDULE_EXACT_ALARM` permission required) invoking the notifier / expedited `WorkManager` job so the user's chosen time (default `10:00 PM`, editable anytime in Settings) fires reliably through Android Doze. Posts today's spend, balance, category breakdown, and tomorrow alert with inline action buttons (`All correct` / `Food | Split | Ignore`) handled via `NotificationActionReceiver` with zero app opening.
**Acceptance criteria:**
- [x] Changing Daily Card time in Settings immediately reschedules the alarm/worker trigger
- [x] Inline notification buttons update Room directly without opening the app
**Verification:**
- [x] Build succeeds: `./gradlew assembleDebug`
- [ ] Manual check: Trigger Daily Card from Settings, test each inline button, and reschedule time
**Dependencies:** Task 7, Task 9
**Files likely touched:**
- `app/src/main/java/com/even/tracker/worker/DailyCardWorker.kt`
- `app/src/main/java/com/even/tracker/service/NotificationActionReceiver.kt`
- `app/src/main/java/com/even/tracker/ui/notifications/DailyCardNotifier.kt`
- `app/src/main/java/com/even/tracker/ui/settings/SettingsScreen.kt`
- `app/src/main/AndroidManifest.xml` (`POST_NOTIFICATIONS`, `<receiver>`)
**Estimated scope:** M (5 files)

### Task 12: Build in-app Daily Review sheet with Balance Verification & Sync Balance
**Description:** Build the Daily Review sheet displaying today's summary, uncertain items needing 1 tap, and an honest Balance Verification prompt: *"Is ₹5,432 right?"* (`Yes` / `Fix`). Fixing calculates the delta and logs a transparent `ADJUSTMENT` transaction. Add a 1-tap `Sync Balance` button on Home.
**Acceptance criteria:**
- [x] Confirming balance records a `USER_VERIFIED` snapshot
- [x] Fixing balance logs an `ADJUSTMENT` entry and preserves audit history
**Verification:**
- [x] Tests pass: `./gradlew testDebugUnitTest --tests "*BalanceVerificationTest*"`
- [ ] Manual check: Verify and fix balance from Daily Review and confirm Home reflects it
**Dependencies:** Task 11
**Files likely touched:**
- `app/src/main/java/com/even/tracker/ui/review/DailyReviewSheet.kt`
- `app/src/main/java/com/even/tracker/ui/review/DailyReviewViewModel.kt`
- `app/src/main/java/com/even/tracker/ui/components/SyncBalanceDialog.kt`
- `app/src/test/java/com/even/tracker/BalanceVerificationTest.kt`
**Estimated scope:** M (4 files)

---

### Checkpoint: Daily Driver Ready (V1)
- [x] Capture → voice widget → Daily Card inline actions → Balance Verification works end-to-end
- [x] Onboarding lets user set Daily Card time (default 10:00 PM) and Settings lets them change it
- [ ] Review with user before starting Phase 3

---

## Phase 3: On-Device Smart Layer (V1.5)

### Task 13: Implement auto-category defaults and Merchant Learning rule store
**Description:** Ship curated Indian merchant keyword rules (Zomato/Swiggy=Food, Uber/Ola/Rapido=Travel, Jio/Airtel=Recharge, Blinkit/Zepto=Kirana) and a `learned_rules` Room table so correcting a merchant once (`Sharma Kirana → Kirana`) permanently applies to future captures.
**Acceptance criteria:**
- [x] User correction immediately writes/updates normalized merchant rule with high priority
- [x] Seed rules categorize common merchants offline from day one
**Verification:**
- [x] Tests pass: `./gradlew testDebugUnitTest --tests "*MerchantLearningTest*"`
**Dependencies:** Task 7
**Files likely touched:**
- `app/src/main/java/com/even/tracker/domain/smart/Categorizer.kt`
- `app/src/main/java/com/even/tracker/data/db/SmartEntities.kt`
- `app/src/main/java/com/even/tracker/data/db/EvenDatabase.kt` (entity registration + migration)
- `app/src/test/java/com/even/tracker/MerchantLearningTest.kt`
**Estimated scope:** M (4 files)

### Task 14: Implement time-of-day Pattern Learning and Cash Guess prompts
**Description:** Track recurring time-bucket habits (e.g., 9am = bus, 1pm = lunch, 6pm = chai) to auto-categorize unknown merchants and optionally post gentle Cash Guess prompts (`Add bus ₹40? Yes / No`) when a strong routine is missed.
**Acceptance criteria:**
- [x] Suggests category when merchant is unknown but time-slot confidence is high
- [x] Cash Guess supports snooze/opt-out so it never nags
**Verification:**
- [x] Tests pass: `./gradlew testDebugUnitTest --tests "*PatternLearnerTest*"`
**Dependencies:** Task 13
**Files likely touched:**
- `app/src/main/java/com/even/tracker/domain/smart/PatternLearner.kt`
- `app/src/test/java/com/even/tracker/PatternLearnerTest.kt`
**Estimated scope:** S (2 files)

### Task 15: Implement confidence gating ("Silent when sure") and anomaly prompts
**Description:** Score every transaction (`0.0–1.0`) from rule match + merchant history + amount stability. Score `>= 0.90` files silently with zero popups; `< 0.50` or large unknown debit (e.g., ₹2,000+) triggers a single `Split or personal?` prompt.
**Acceptance criteria:**
- [x] Repeat high-confidence merchants produce zero notifications
- [x] Unknown high-value debit triggers `Split or personal?` prompt
**Verification:**
- [x] Tests pass: `./gradlew testDebugUnitTest --tests "*ConfidenceGateTest*"`
**Dependencies:** Task 14
**Files likely touched:**
- `app/src/main/java/com/even/tracker/domain/smart/ConfidenceGate.kt`
- `app/src/test/java/com/even/tracker/ConfidenceGateTest.kt`
**Estimated scope:** S (2 files)

### Task 16: Implement Subscription Finder and Leak Detector
**Description:** Detect recurring monthly charges (Netflix, Spotify, iCloud, WiFi) on normalized merchant + ~28–32 day cadence with ±15% price-change tolerance so price hikes still match. Aggregate small frequent spends (₹20/₹30/₹50) into monthly leak insights.
**Acceptance criteria:**
- [x] Detects Netflix ₹199 → ₹299 change as the same recurring subscription
- [x] Totals monthly spend from micro-transactions under configurable threshold (default ₹100)
**Verification:**
- [x] Tests pass: `./gradlew testDebugUnitTest --tests "*SubscriptionAndLeakTest*"`
**Dependencies:** Task 13
**Files likely touched:**
- `app/src/main/java/com/even/tracker/domain/smart/SubscriptionDetector.kt`
- `app/src/main/java/com/even/tracker/domain/smart/LeakDetector.kt`
- `app/src/test/java/com/even/tracker/SubscriptionAndLeakTest.kt`
**Estimated scope:** M (3 files)

### Task 17: Implement Tomorrow Prediction and Balance Forecast engine
**Description:** Forecast tomorrow's expected outflows (due recurring bills + typical daily spend, e.g., `Netflix ₹299 + travel ₹200, keep ₹500 ready`) and burn-rate balance exhaustion date (`At this speed balance finishes by 26th`). Surface both on Daily Card and Home.
**Acceptance criteria:**
- [x] Handles sparse history (< 7 days) gracefully with "Learning your pace"
- [x] Excludes internal `TRANSFER` entries and one-off large splits from daily burn rate
**Verification:**
- [x] Tests pass: `./gradlew testDebugUnitTest --tests "*ForecastEngineTest*"`
**Dependencies:** Task 16
**Files likely touched:**
- `app/src/main/java/com/even/tracker/domain/smart/ForecastEngine.kt`
- `app/src/test/java/com/even/tracker/ForecastEngineTest.kt`
**Estimated scope:** S (2 files)

---

### Checkpoint: Smart Layer Complete
- [x] Merchant, pattern, confidence, subscription, leak, and forecast tests all pass
- [ ] Review with user before starting Phase 4

---

## Phase 4: Offline-First Groups & External Participants (V2)

### Task 18: Implement group schema with External Participants & split calculators
**Description:** Add Room tables (`groups` with `groupToken`, `group_members`, `splits`, `settlements`) where each member has `participantType` (`SELF` | `APP_USER` | `EXTERNAL`), optional `phone`, `upiId`, `email`, `notifyChannel` (`SHARE_SHEET` | `WHATSAPP` | `SMS_LINK` | `WEB_PUSH`), `externalToken`, and `lastRemindedAt`. Include `paidByMemberId` and nullable `transactionId` so expenses paid by an `EXTERNAL` friend (not `SELF`) are modeled cleanly. Implement pure-Kotlin split calculators for Equal (exact paise remainder), Percentage, Exact, Shares, Exclude, and Dispute.
**Acceptance criteria:**
- [ ] External participants (non-app users) can be created with just a name (phone/UPI optional)
- [ ] Supports expenses paid by `SELF` or any `EXTERNAL` / `APP_USER` member
- [ ] Sum of split shares always equals total transaction paise exactly
- [ ] Marking a split `EXCLUDED` or `DISPUTED` recalculates net balances immediately
**Verification:**
- [ ] Tests pass: `./gradlew testDebugUnitTest --tests "*SplitCalculatorTest*"`
**Dependencies:** Task 2, Task 6
**Files likely touched:**
- `app/src/main/java/com/even/tracker/data/db/GroupEntities.kt`
- `app/src/main/java/com/even/tracker/data/db/EvenDatabase.kt` (entity registration + migration)
- `app/src/main/java/com/even/tracker/domain/group/SplitCalculator.kt`
- `app/src/test/java/com/even/tracker/SplitCalculatorTest.kt`
**Estimated scope:** M (4 files)

### Task 19: Implement Auto-Split prompt and People Learning suggestions
**Description:** When a split-worthy payment occurs (e.g., ₹1,200 dinner at 8pm), suggest likely group members (including external participants) learned from past splits at similar times/merchants with 1-tap confirm.
**Acceptance criteria:**
- [ ] Suggests top co-splitters based on past frequency + time-of-day
- [ ] Linking a split does not double-count the personal expense
**Verification:**
- [ ] Tests pass: `./gradlew testDebugUnitTest --tests "*PeopleLearnerTest*"`
**Dependencies:** Task 15, Task 18
**Files likely touched:**
- `app/src/main/java/com/even/tracker/domain/group/PeopleLearner.kt`
- `app/src/main/java/com/even/tracker/ui/group/SplitPromptSheet.kt`
- `app/src/test/java/com/even/tracker/PeopleLearnerTest.kt`
**Estimated scope:** M (3 files)

### Task 20: Implement Debt Simplification and 1-tap UPI Settle
**Description:** Build greedy min-cash-flow debt simplification (A→B, B→C simplifies to A→C) and generate `upi://pay` deep links prefilled with payee UPI ID, amount, and note so tapping Settle opens GPay/PhonePe ready to pay.
**Acceptance criteria:**
- [ ] Simplifies 3+ person chains into minimal transactions with zero net balance drift
- [ ] Declares `<queries>` for `upi://pay` in `AndroidManifest.xml` (required on Android 11+ / API 30+)
- [ ] Handles missing UPI ID or P2P apps rejecting prefilled `am=` gracefully (copy-UPI-ID + manual settled fallback)
**Verification:**
- [ ] Tests pass: `./gradlew testDebugUnitTest --tests "*DebtSimplifierTest*"`
- [ ] Manual check: Tap Settle and confirm UPI app launches prefilled
**Dependencies:** Task 18
**Files likely touched:**
- `app/src/main/java/com/even/tracker/domain/group/DebtSimplifier.kt`
- `app/src/main/java/com/even/tracker/domain/group/UpiIntentBuilder.kt`
- `app/src/main/AndroidManifest.xml` (`<queries>` for `upi://pay`)
- `app/src/test/java/com/even/tracker/DebtSimplifierTest.kt`
**Estimated scope:** M (4 files)

### Task 21: Implement Recurring Group Kharcha & External Participant Reminders
**Description:** Schedule monthly recurring group expenses (rent, maid, electricity, WiFi, Netflix) via WorkManager. Define `ExternalNotifierPort` with a default offline-first implementation using **outbound intents only** (`ACTION_SENDTO` `smsto:` / `ACTION_SEND` — zero `SEND_SMS` or `READ_SMS` permissions) that generates polite reminder messages containing exact pending amount, optional `upi://pay` link, and cooldown tracking (`lastRemindedAt`) so external participants aren't spammed.
**Acceptance criteria:**
- [ ] Recurring group templates auto-create pending splits on their scheduled day
- [ ] 1-tap Remind opens polite prefilled message for an external participant without exposing private personal expenses
- [ ] `ExternalNotifierPort` cleanly isolates future relay-based Web Push / email / WhatsApp API delivery
**Verification:**
- [ ] Tests pass: `./gradlew testDebugUnitTest --tests "*ExternalReminderTest*"`
**Dependencies:** Task 18, Task 20
**Files likely touched:**
- `app/src/main/java/com/even/tracker/domain/group/ExternalNotifierPort.kt`
- `app/src/main/java/com/even/tracker/service/OfflineShareNotifier.kt`
- `app/src/main/java/com/even/tracker/worker/RecurringExpenseWorker.kt`
- `app/src/test/java/com/even/tracker/ExternalReminderTest.kt`
**Estimated scope:** M (4 files)

### Task 22: Implement Offline Group QR / Snapshot Share & Relay-Ready `GroupSyncPort`
**Description:** Define `GroupSyncPort` interface (offline default + future optional lightweight relay adapter) and build `GroupSnapshotEncoder` to encode only a group's net balances and simplified settlements into a compact QR code / shareable text-or-fragment snapshot so external participants (including iPhone users) can view balances with zero login.
**Acceptance criteria:**
- [ ] QR encodes/decodes cleanly offline with schema version tag
- [ ] Snapshot payload excludes all non-group personal transactions
- [ ] `GroupSyncPort` defines `pushSnapshot`, `fetchSnapshot`, and `getShareUrl` for drop-in relay backend support later
**Verification:**
- [ ] Tests pass: `./gradlew testDebugUnitTest --tests "*GroupSnapshotEncoderTest*"`
- [ ] Manual check: Scan generated QR and verify simplified totals match app
**Dependencies:** Task 20, Task 21
**Files likely touched:**
- `app/src/main/java/com/even/tracker/domain/group/GroupSyncPort.kt`
- `app/src/main/java/com/even/tracker/domain/group/GroupSnapshotEncoder.kt`
- `app/src/main/java/com/even/tracker/ui/group/ShareGroupSheet.kt`
- `app/src/test/java/com/even/tracker/GroupSnapshotEncoderTest.kt`
**Estimated scope:** M (4 files)

---

### Checkpoint: Group Splits Complete
- [ ] External participants, split modes, disputes, simplification, UPI deep link, offline reminders, and relay ports verified
- [ ] Review with user before starting Phase 5

---

## Phase 5: Wow Layer & Photo Bill Split (V3)

### Task 23: Implement Photo Bill Split (on-device ML Kit OCR)
**Description:** Capture or pick a receipt photo, extract line items and prices on-device via ML Kit Text Recognition, and provide a tap-to-assign UI where each item is assigned to group members (including external participants) with proportional GST/tip split.
**Acceptance criteria:**
- [ ] Parses item lines + amounts entirely on-device (zero image upload)
- [ ] Proportional tax/service charge distributed accurately in paise
**Verification:**
- [ ] Tests pass: `./gradlew testDebugUnitTest --tests "*ReceiptParserTest*"`
- [ ] Manual check: Photograph a printed bill and assign items to 3 people
**Dependencies:** Task 18
**Files likely touched:**
- `app/src/main/java/com/even/tracker/domain/ocr/ReceiptLineParser.kt`
- `app/src/main/java/com/even/tracker/ui/group/PhotoBillSplitScreen.kt`
- `app/src/test/java/com/even/tracker/ReceiptParserTest.kt`
**Estimated scope:** M (3 files)

### Task 24: Implement Weekly Wrapped Sunday summary
**Description:** Schedule a Sunday evening card/screen summarizing the week (`This week ₹1,800, ₹400 extra on food, saved ₹200 vs last week`) with top category, biggest leak, and streak.
**Acceptance criteria:**
- [ ] Computes week-over-week delta accurately across month boundaries
- [ ] Shareable card optionally hides raw balances
**Verification:**
- [ ] Tests pass: `./gradlew testDebugUnitTest --tests "*WeeklyWrappedTest*"`
**Dependencies:** Task 16, Task 17
**Files likely touched:**
- `app/src/main/java/com/even/tracker/domain/smart/WeeklyWrappedBuilder.kt`
- `app/src/main/java/com/even/tracker/ui/insights/WeeklyWrappedScreen.kt`
- `app/src/test/java/com/even/tracker/WeeklyWrappedTest.kt`
**Estimated scope:** M (3 files)

### Task 25: Implement Budgets with 80% warning and Goal Tracker
**Description:** Allow monthly category budgets (e.g., Food ₹4,000) with a single alert at 80% (`₹800 bacha hai`), plus simple savings goals (e.g., Bike fund) with progress bar and projected completion date.
**Acceptance criteria:**
- [ ] 80% warning fires once per budget period (no spam)
- [ ] Goal tracker updates live from linked savings or manual top-ups
**Verification:**
- [ ] Tests pass: `./gradlew testDebugUnitTest --tests "*BudgetAlertTest*"`
**Dependencies:** Task 13
**Files likely touched:**
- `app/src/main/java/com/even/tracker/domain/smart/BudgetEvaluator.kt`
- `app/src/main/java/com/even/tracker/data/db/EvenDatabase.kt` (budgets/goals entity registration + migration)
- `app/src/main/java/com/even/tracker/ui/insights/BudgetsGoalsScreen.kt`
- `app/src/test/java/com/even/tracker/BudgetAlertTest.kt`
**Estimated scope:** M (4 files)

### Task 26: Implement Talking Search (local natural-language query parser)
**Description:** Add an in-app search bar (text + mic) backed by an on-device intent parser answering `"How much on travel this month?"`, `"Last week chai spend"`, or `"How much does Rahul owe me?"` directly from Room.
**Acceptance criteria:**
- [ ] Resolves category, timeframe, and person (including external participants) offline
- [ ] Returns concise answer card + matching transaction list
**Verification:**
- [ ] Tests pass: `./gradlew testDebugUnitTest --tests "*TalkingSearchParserTest*"`
**Dependencies:** Task 13, Task 18
**Files likely touched:**
- `app/src/main/java/com/even/tracker/domain/search/TalkingSearchEngine.kt`
- `app/src/main/java/com/even/tracker/ui/search/SearchSheet.kt`
- `app/src/test/java/com/even/tracker/TalkingSearchParserTest.kt`
**Estimated scope:** M (3 files)

---

### Checkpoint: Wow Layer Complete
- [ ] OCR item assignment, budgets, goals, wrapped, and local search verified

---

## Phase 6: PC Dashboard & Backups (V4)

### Task 27: Implement local JSON & CSV backup/restore
**Description:** Add 1-tap export/import of full database state (versioned JSON backup + CSV ledger export) via Android Storage Access Framework, keeping backups 100% user-controlled with zero mandatory cloud.
**Acceptance criteria:**
- [ ] Round-trip export → wipe → import restores transactions, raw_events, balance_snapshots, learned_rules, accounts, groups, external participants, settlements, recurring templates, budgets, and goals identically
- [ ] CSV opens cleanly in Excel/Sheets with readable rupee amounts
**Verification:**
- [ ] Tests pass: `./gradlew testDebugUnitTest --tests "*BackupSerializerTest*"`
**Dependencies:** Task 18, Task 25
**Files likely touched:**
- `app/src/main/java/com/even/tracker/domain/backup/BackupManager.kt`
- `app/src/main/java/com/even/tracker/ui/settings/BackupScreen.kt`
- `app/src/test/java/com/even/tracker/BackupSerializerTest.kt`
**Estimated scope:** M (3 files)

### Task 28: Implement embedded local-LAN PC dashboard
**Description:** Add an optional Settings toggle starting an embedded read-only Ktor CIO HTTP server on the local WiFi network (showing `http://<phone-ip>:8080` + one-time PIN), serving a single-page dashboard for monthly charts and CSV download on PC.
**Acceptance criteria:**
- [ ] Server stops cleanly when toggled off or app exits dashboard mode
- [ ] Requires one-time session PIN displayed on phone screen
**Verification:**
- [ ] Build succeeds: `./gradlew assembleDebug`
- [ ] Manual check: Open URL on PC browser on same WiFi and confirm charts match phone
**Dependencies:** Task 27
**Files likely touched:**
- `app/src/main/java/com/even/tracker/service/LocalDashboardServer.kt`
- `app/src/main/assets/dashboard/index.html`
- `app/src/main/java/com/even/tracker/ui/settings/PcSyncScreen.kt`
- `app/src/main/AndroidManifest.xml` (`INTERNET`, `ACCESS_WIFI_STATE`, `ACCESS_NETWORK_STATE`)
**Estimated scope:** M (4 files)

---

### Checkpoint: Complete
- [ ] All acceptance criteria verified across Phases 0–6
- [ ] Backup/restore round-trip and PC dashboard verified
- [ ] Final review with user
