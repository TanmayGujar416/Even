# Even

**Personal expense tracker & group splitter for Android — local-first, lazy-first, and zero accounting friction.**

> *"The user should never feel like they're doing accounting just to use the app."*

Even automatically tracks UPI payments from payment-app notifications, lets you log cash in 2 seconds with voice, checks your balance honestly once a day, and splits hostel/trip/roommate expenses with friends — even friends who don't have Even installed.

---

## Core Principles

- **Local-first & private:** All data stays in an on-device Room (SQLite) database. Zero accounts, zero cloud sync required, zero ads.
- **Strictly zero SMS permissions (V1):** Listens only to an explicit allowlist of payment apps (`GPay`, `PhonePe`, `Paytm`, `BHIM`, `Amazon Pay`) via `NotificationListenerService`. Zero `READ_SMS`, `SEND_SMS`, `RECEIVE_SMS`, `RECORD_AUDIO`, or `SCHEDULE_EXACT_ALARM` permissions.
- **Integer-paise math:** Every monetary amount is stored and computed as `Long` paise — never `Double` or `Float`.
- **Honest balance tracking:** Opening balance + deltas per account (`Primary`, `Cash`, `Wallet`), verified via a daily *"Is ₹X right?"* check-in rather than pretending estimates are bank-synced truth.
- **Offline-first groups:** Friends without Even (e.g. iPhone users) are first-class `EXTERNAL` participants with prefilled WhatsApp/SMS/Share-Sheet reminders, `upi://pay` deep links, and offline QR settle snapshots.

---

## Features Built (Phases 0–5)

### Phase 1 — Core Capture & Ledger
- Payment notification capture pipeline behind `TransactionSourceAdapter` (GPay, PhonePe, Paytm, BHIM, Amazon Pay)
- `Deduplicator` that merges Android notification re-posts while preserving legitimate rapid repeats (e.g. two ₹20 chai payments 2 minutes apart)
- `BalanceEngine` with anchor snapshots, `Unified Net` (`Bank + Cash + To receive - To pay`), neutral `TRANSFER`, and separate `CREDIT_CARD` handling
- Home ledger with swipe-to-categorize, swipe-to-delete with Undo, and `"Not mine"` ignore

### Phase 2 — Lazy-First UX & Daily Card
- 3-step onboarding (privacy summary, permissions, Daily Card check-in time defaulting to `10:00 PM`)
- OEM Battery Fix Wizard & listener heartbeat check
- Glance home screen widget for 2-second cash add & voice input (`"chai 20"` via system `RecognizerIntent`)
- Daily Card notification with inline actions & Doze-aware scheduling (`AlarmManager.setAndAllowWhileIdle`)
- In-app Daily Review sheet & 1-tap `Sync Balance` adjustment dialog

### Phase 3 — On-Device Smart Layer
- Auto-category defaults with word-boundary matching + Merchant Learning rule store
- Time-of-day Pattern Learning & Cash Guess prompts
- Confidence gating (`≥ 0.90` files silently; uncertain entries wait for 1-tap review)
- Subscription Finder (±15% price-change tolerance), Leak Detector (`≤ ₹100`), Tomorrow Prediction, and Balance Forecast

### Phase 4 — Offline-First Groups & Dedicated Workspaces
- Dedicated `GroupDetailScreen` workspace per group (hideable bottom bar, `BackHandler`)
- Atomic group creation (`db.withTransaction`) with live comma/newline friend chips
- Full CRUD: rename group, delete group (cascade), add/remove members (guards `SELF` and members with expenses/settlements), member UPI ID & phone editor
- Equal / exact / percentage / shares / exclude / dispute split math (`SplitCalculator`)
- Minimum-cash-flow debt simplification (`DebtSimplifier`)
- `SettleActionDialog` (`Pay via UPI` deep link + `Mark settled`) & past settlements history with Undo
- Monthly recurring group templates (`WiFi`, `Rent`, `Maid`, `Auto`) with 1-tap `Split`
- Offline QR bitmap generator (`zxing:core`) & privacy-safe JSON snapshot share (`GroupSnapshotEncoder`)
- Relay-ready ports (`GroupSyncPort`, `ExternalNotifierPort`) for optional live sync later

### Phase 5 — Insights & Wow Layer
- **Talking Search:** Offline natural-language query engine (e.g. `"How much on travel this month?"`, `"zomato total"`)
- **Weekly Wrapped:** This week vs last week delta and top category
- **Monthly Budgets:** Category limits with amber warning at `80%` and red alert above `100%`
- **Savings Goals:** Progress bar with quick `+ Add` contributions
- **Itemized Bill Split:** Receipt line parser with proportional tax/GST distribution using largest-remainder integer paise (available both standalone in Groups and prefilled inside any group)

### Planned (Phase 6)
- [ ] Local JSON / CSV backup & restore
- [ ] Embedded local-LAN PC dashboard (read-only desktop review over WiFi)
- [ ] Optional on-device ML Kit OCR feeding into `ReceiptBillSplitter.parseReceiptText()`
- [ ] Optional lightweight relay adapter plugging into `GroupSyncPort` for live group updates

---

## Tech Stack

| Layer | Technology |
|---|---|
| Language & UI | Kotlin `2.2.21`, Jetpack Compose, Material 3, Jetpack Glance |
| SDK Config | `minSdk = 26`, `targetSdk = 36`, `compileSdk = 37` |
| Database | Room `2.7.2` (SQLite, schema `v4` with explicit migrations `1→2→3→4`) + DataStore |
| Background | `NotificationListenerService`, `AlarmManager`, `WorkManager` |
| QR Generation | Pure-Java `com.google.zxing:core:3.5.3` (offline, zero permissions) |
| Testing | JUnit `4.13.2`, Coroutines Test `1.10.2` |

---

## Getting Started

### Prerequisites
- Android Studio (with Android SDK 37 & JDK 17+)
- Android device or emulator running Android 8.0+ (API 26+)

### Build & Run Tests

**Windows (PowerShell):**
```powershell
$env:JAVA_HOME = "C:\Program Files\Android\Android Studio\jbr"
.\gradlew.bat assembleDebug testDebugUnitTest --console=plain
```

**macOS / Linux:**
```bash
./gradlew assembleDebug testDebugUnitTest --console=plain
```

The debug APK is generated at `app/build/outputs/apk/debug/app-debug.apk`.

### Sideload Note (Android 13+)
Because Even uses `NotificationListenerService` and isn't distributed via Play Store yet:
1. If Play Protect prompts during install, tap **More details → Install anyway**.
2. To enable Notification Access on Android 13+, open **Settings → Apps → Even → ⋮ → Allow restricted settings**, then enable notification access inside Even's onboarding/settings.

---

## Permissions

| Permission | Purpose |
|---|---|
| `POST_NOTIFICATIONS` | Daily Card summary & reminder notifications |
| `RECEIVE_BOOT_COMPLETED` | Re-schedule the Daily Card alarm after device reboot |
| Notification Listener (user-granted) | Reads payment notifications from allowlisted payment apps only |

No internet, SMS, contacts, location, camera, or microphone permissions are requested in V1.

---

## Project Structure

```text
app/src/main/java/com/even/tracker/
├── data/
│   ├── db/            # Room entities, DAOs, EvenDatabase (v4 migrations)
│   └── prefs/         # DataStore preferences (onboarding, Daily Card time)
├── domain/
│   ├── balance/       # BalanceEngine (anchor snapshots, Unified Net)
│   ├── dedup/         # Deduplicator (re-post merge, repeat preservation)
│   ├── group/         # SplitCalculator, DebtSimplifier, UPI builder, sync ports
│   ├── parser/        # Payment app & voice parsers
│   ├── pipeline/      # TransactionPipeline & TransactionSourceAdapter
│   ├── smart/         # Categorizer, PatternLearner, Subscriptions, Leaks, Forecast
│   └── wow/           # WeeklyWrapped, BudgetEvaluator, TalkingSearch, ReceiptBillSplitter
├── service/           # NotificationListenerService, receivers, OEM battery intents
├── ui/                # Compose screens (Home, Groups, GroupDetail, Insights, Onboarding, Settings)
├── widget/            # Glance quick-add home screen widget
└── worker/            # DailyCardWorker & scheduler
```

Design tokens and copy guidelines live in [DESIGN.md](DESIGN.md) and [UI-SPEC.md](UI-SPEC.md). Roadmap details live in [tasks/plan.md](tasks/plan.md).

---

## Contributing

Contributions are welcome! Please read [CONTRIBUTING.md](CONTRIBUTING.md) first, especially the V1 no-SMS and integer-paise invariants.

## License

Released under the [GNU General Public License v3.0 (GPL-3.0)](LICENSE).
