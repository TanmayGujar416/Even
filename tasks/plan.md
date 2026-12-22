# Implementation Plan: Even

**Source:** User product brief & locked architectural decisions (in conversation).
**Tasks tracked in:** [`tasks/todo.md`](todo.md)

## Overview

**Even** is an Android-first, local-first, lazy-first personal expense tracker and group splitter. Core principle: *"The user should never feel like they're doing accounting just to use the app."* In V1, automatic capture uses **`NotificationListenerService` strictly for payment app notifications** (GPay, PhonePe, Paytm, BHIM, Amazon Pay) — **no `READ_SMS` and no SMS capture in V1**, no MacroDroid, and no Google Sheets. Manual cash entry takes 2 seconds via a voice-enabled home screen widget. Balances are tracked honestly via opening balance + deltas, verified daily in the Daily Review sheet (default **10:00 PM**, chosen on first launch, changeable anytime). Group splitting (Phase 4) is offline-first with first-class **external participants** (people who don't use Even) and clean ports for an optional lightweight relay backend later.

## Locked Technical Configuration

- `applicationId = "com.even.tracker"`
- `minSdk = 26` (Android 8.0)
- `compileSdk = 37`
- `targetSdk = 36`
- **Language & UI:** Kotlin + Jetpack Compose + Material 3 + Jetpack Glance (home screen widget)
- **Local DB:** Room (SQLite) + Jetpack DataStore
- **Background:** `NotificationListenerService` + `WorkManager`
- **Tests:** JUnit + Coroutines Test + fixture-driven parser tests first

## Architecture Decisions

1. **Kotlin-First, Fixtures-First (No MacroDroid / No Sheets):** We scaffold the real Android app immediately and drive parser, dedup, balance, and split correctness from curated Kotlin/JSON test fixtures before wiring live notification capture.
2. **Strictly `NotificationListenerService`-Only for V1 (No SMS):** V1 listens only to an explicit allowlist of UPI/payment apps (`GPay`, `PhonePe`, `Paytm`, `BHIM`, `Amazon Pay`). Bank SMS capture, `READ_SMS`, and SMS `Avl Bal` parsing are intentionally excluded from V1 architecture to keep privacy tight, parsing resilient, and Play Store compliance clean. A clean `TransactionSourceAdapter` interface keeps SMS or bank-email capture pluggable in a later phase without rewriting core logic.
3. **Integer Paise for All Money Math:** Every amount is stored as `Long` paise (e.g., `₹5,432.50` = `543250L`) to eliminate floating-point drift in balances, forecasts, and splits.
4. **Notification Re-Post Safe Dedup + Same-Amount Preservation:** Android payment apps frequently re-post or update the same notification. `Deduplicator` merges exact notification updates (`notificationKey` / matching `refId` / identical source+amount+merchant within tight re-post window) while keeping legitimate rapid repeats (two ₹20 chai payments 2 minutes apart with distinct keys) as separate transactions.
5. **Honest Balance Verification (No Pretending):** Since V1 does not read bank SMS `Avl Bal`, balances follow `opening + credits - debits` per account (`Primary`, optional manual bank accounts, `Cash`, `UPI Lite / Wallet`). The Daily Review asks *"Is ₹X right?"* — correcting it logs an explicit `ADJUSTMENT` transaction with a `USER_VERIFIED` snapshot.
6. **Configurable Daily Card Timing:** Defaults to `10:00 PM`; first-start onboarding prompts the user to pick their preferred time, editable anytime in Settings.
7. **Confidence-Gated Silence:** Every captured transaction gets a confidence score (`0.0–1.0`). Score `>= 0.90` files silently; `0.50–0.89` waits for 1-tap Daily Card confirm; `< 0.50` or large unknown amount prompts `Split or personal?`.
8. **Offline-First Groups with External Participants & Relay Ports:** Group members carry a `participantType` (`SELF` | `APP_USER` | `EXTERNAL`). Sharing and reminding work offline first via `GroupSyncPort` and `ExternalNotifierPort` (WhatsApp/Share-Sheet polite messages + prefilled `upi://pay` link + QR/snapshot). An optional lightweight relay backend (no-login web viewer + Web Push PWA / email / WhatsApp API) can plug into those exact ports later without changing core domain or DB models.

## Dependency Graph

```text
Phase 0: Android Project Scaffold (compileSdk 37, targetSdk 36, minSdk 26)
    │
    ▼
Phase 1: Core Capture & Ledger (V1-alpha)
    ├── Room Schema (integer paise, accounts, raw_events, transactions, balance_snapshots)
    ├── Payment App Parser Registry + Test Fixtures (GPay, PhonePe, Paytm, BHIM, Amazon Pay)
    ├── Deduplicator (re-post merge + 2× ₹20 chai preservation)
    ├── NotificationListenerService Pipeline (allowlist only, zero SMS)
    ├── Balance Engine (opening + delta + Unified Net + adjustments)
    └── Minimal Ledger UI (Swipe category, 1-tap delete/undo, "Not mine")
    ▼
Phase 2: Lazy-First UX, Daily Card & Survival (V1-beta)
    ├── OEM Battery Fix Wizard + Listener Heartbeat
    ├── Onboarding (Privacy promise + Daily Card time picker [default 10:00 PM] + Opening Balance)
    ├── Glance Home Screen Widget (2-sec cash add + voice "chai 20")
    ├── Daily Card Notification (inline actions: Food | Split | Ignore)
    └── Daily Review Sheet (Balance Verification + 1-tap Sync Balance)
    ▼
Phase 3: On-Device Smart Layer (V1.5)
    ├── Auto-Category Defaults & Merchant Learning
    ├── Time-of-Day Pattern Learning + Cash Guess
    ├── Confidence Gating + Unknown-Amount Anomaly Prompt
    └── Subscription Finder (±15% price tolerance) + Leak Detector + Forecast Engine
    ▼
Phase 4: Offline-First Groups & External Participants (V2)
    ├── Group Schema + ExternalParticipant + Split Calculators (Equal/%/Exact/Shares/Exclude/Dispute)
    ├── Auto-Split Prompt + People Learning
    ├── Debt Simplification (Min-Cash-Flow) + 1-Tap UPI Settle
    ├── Recurring Group Kharcha + Polite Reminders (ExternalNotifierPort)
    ├── Offline QR / Snapshot Share + GroupSyncPort (Relay-Ready Contract)
    └── [Optional Later] Lightweight Relay Adapter (Web Viewer + Web Push PWA)
    ▼
Phase 5: Wow Layer & Photo Bill Split (V3)
    ├── Photo Bill Split (On-Device ML Kit OCR)
    ├── Weekly Wrapped + Budgets (80% warning) + Goal Tracker
    └── Talking Search (Local NL Query Engine)
    ▼
Phase 6: PC Dashboard & Backups (V4)
    ├── Local JSON/CSV Backup & Restore
    └── Embedded Local-LAN PC Dashboard (Ktor CIO over WiFi)
```

## Task List

### Phase 0: Project Scaffold & Fixture Harness
- [x] Task 1: Initialize Android Kotlin/Compose/Room/Glance/WorkManager project (`minSdk 26`, `compileSdk 37`, `targetSdk 36`, `com.even.tracker`)

### Phase 1: Foundation & Payment Notification Core (V1-alpha)
- [x] Task 2: Define Room schema, integer-paise `Money` type, and accounts (`Primary`, `Cash`, `Wallet`, optional manual bank accounts)
- [x] Task 3: Build declarative payment-app parser registry (GPay, PhonePe, Paytm, BHIM, Amazon Pay) with JSON/Kotlin fixture tests
- [x] Task 4: Implement deduplication & re-post merge engine (merges re-posts/matching `refId`, keeps 2× ₹20 chai separate)
- [x] Task 5: Implement `NotificationListenerService` capture pipeline behind `TransactionSourceAdapter` (strict payment-app allowlist, zero SMS)
- [x] Task 6: Implement balance engine (opening balance + credits/debits + adjustments + Unified Net)
- [x] Task 7: Build minimal ledger UI with swipe category, 1-tap delete/undo, and "Not mine"

### Checkpoint: Foundation & Capture Core
- [x] Unit tests pass for parsers, dedup (incl. re-post & 2× ₹20 chai), and balance math
- [x] Debug APK builds and captures fixture/mock notifications into Room
- [ ] Review with user before starting Phase 2

### Phase 2: Lazy-First UX, Daily Card & Survival (V1-beta)
- [x] Task 8: Implement OEM Battery Fix Wizard & listener heartbeat diagnostics
- [x] Task 9: Build privacy-first onboarding with Daily Card time picker (default `10:00 PM`) & opening balance setup
- [x] Task 10: Build Glance home screen widget for 2-sec cash add and voice input (`chai 20`)
- [x] Task 11: Implement Daily Card notification with inline actions (`Food | Split | Ignore`) & Doze-aware schedule (`AlarmManager.setWindow` / `setAndAllowWhileIdle`)
- [x] Task 12: Build in-app Daily Review sheet with Balance Verification & 1-tap Sync Balance

### Checkpoint: Daily Driver Ready (V1)
- [x] Full daily loop works end-to-end (capture → voice widget → Daily Card → balance verify)
- [x] Daily Card time selectable on first launch and editable in Settings
- [ ] Review with user before starting Phase 3

### Phase 3: On-Device Smart Layer (V1.5)
- [x] Task 13: Implement auto-category defaults and Merchant Learning rule store
- [x] Task 14: Implement time-of-day Pattern Learning and Cash Guess prompts
- [x] Task 15: Implement confidence gating ("Silent when sure") and unknown-amount anomaly prompts
- [x] Task 16: Implement Subscription Finder (±15% price-change tolerance) and Leak Detector
- [x] Task 17: Implement Tomorrow Prediction and Balance Forecast engine

### Checkpoint: Smart Layer Complete
- [x] Smart learning, subscriptions, leaks, and forecast tests pass
- [ ] Review with user before starting Phase 4

### Phase 4: Offline-First Groups & External Participants (V2)
- [x] Task 18: Implement group schema with `EXTERNAL` participants and all split calculators (equal, %, exact, shares, exclude, dispute)
- [x] Task 19: Implement Auto-Split prompt and People Learning suggestions
- [x] Task 20: Implement Debt Simplification (min-cash-flow) and 1-tap UPI Settle (`upi://pay`)
- [x] Task 21: Implement Recurring Group Kharcha and External Participant Reminders (`ExternalNotifierPort`: WhatsApp / SMS / Share Sheet)
- [x] Task 22: Implement Offline Group QR / Snapshot Share and relay-ready `GroupSyncPort` contract

### Checkpoint: Group Splits Complete
- [x] Multi-person splits (with external participants), disputes, simplification, UPI deep link, and offline reminders verified
- [ ] Review with user before starting Phase 5

### Phase 5: Wow Layer & Photo Bill Split (V3)
- [x] Task 23: Implement Bill Split line-item parser & proportional tax allocator (offline; ML Kit camera OCR can plug into `parseReceiptText()` later)
- [x] Task 24: Implement Weekly Wrapped Sunday summary card
- [x] Task 25: Implement Budgets with 80% warning and Goal Tracker
- [x] Task 26: Implement Talking Search (local natural-language query parser)

### Checkpoint: Wow Layer Complete
- [x] Bill item assignment, budgets, goals, wrapped, and local search verified

### Phase 6: PC Dashboard & Backups (V4)
- [ ] Task 27: Implement local JSON & CSV backup/restore
- [ ] Task 28: Implement embedded local-LAN PC dashboard (read-only desktop review over WiFi)

### Checkpoint: Complete
- [ ] All acceptance criteria across Phases 0–6 met
- [ ] Backup/restore round-trip and PC dashboard verified

## External Participants & Notification Strategy

Because **external participants** do not have Even installed, Android cannot send them native push notifications directly. Our two-tier design keeps Phase 4 completely offline-first while leaving a clean upgrade path:

| Tier | Channel | How It Works | Cost / Backend |
|---|---|---|---|
| **Tier 1 (Phase 4 — Default, Offline-First)** | **WhatsApp / Messages / Share Sheet** via `ExternalNotifierPort` | 1 tap opens a prefilled polite message (`"Hey Rahul, ₹400 pending for Goa dinner — pay via UPI: upi://..."`) inside the user's own WhatsApp/SMS app. Zero spam, user stays in control. | Zero backend, works offline |
| **Tier 1 (Phase 4 — Read-Only View)** | **Compact QR / Snapshot Link** | Encodes only that group's balances & simplified settlements (never personal expenses) for in-person scan or sharing with iPhone friends. | Zero backend |
| **Tier 2 (Optional Later — Relay Adapter)** | **No-Login Web Link + Web Push (PWA) / Email / WhatsApp API** via `GroupSyncPort` | Opt-in lightweight relay stores an encrypted group-only snapshot; external participants open the link on iPhone/Android and can opt into Web Push reminders. | Lightweight optional relay |

## Deferred Post-V1 (Due to V1 No-SMS Lock)

The following brainstorm items are intentionally **deferred** (not dropped) so V1 remains strictly `NotificationListenerService`-only with zero SMS permissions:
1. **Auto opening balance from first bank SMS (`Avl Bal`)** — V1 uses optional manual opening balance + honest Daily Review verification.
2. **Automatic bank account last-4 detection from SMS** — V1 uses `Primary`, optional manual bank accounts, `Cash`, and `UPI Lite / Wallet`.
3. **Bank/salary income auto-add from SMS** — V1 still auto-captures UPI `CREDIT` notifications from payment apps; bank salary SMS parsing can plug into `TransactionSourceAdapter` later.

## Risks and Mitigations

| Risk | Impact | Mitigation |
|---|---|---|
| OEM background kill (Xiaomi/Oppo/Vivo/OnePlus) | High | Brand-specific Battery Fix Wizard on setup, listener heartbeat check, Daily Card alert if silent > 24h |
| Payment app notification format changes | High | Isolated `parser_rules.json`, retained `raw_events` for local reprocessing, fixture-driven unit tests |
| No bank SMS `Avl Bal` in V1 | Med | Explicit honest UX: opening balance + deltas, daily Balance Verification prompt, 1-tap Sync Balance adjustment |
| False duplicate merging (2× ₹20 chai) | High | Deduplicate only on exact `notificationKey` update, matching `refId`, or identical payload re-post; distinct rapid ₹20 events are preserved |
| Privacy hesitation for notification access | High | Strict payment-app allowlist only, zero SMS reading, local-only Room DB, clear onboarding privacy screen |
| Cannot push native alerts to non-app users | Med | Offline-first 1-tap WhatsApp/Share reminders in Phase 4; optional Web Push PWA via relay adapter later |
| `compileSdk 37` / AGP toolchain availability | Med | Check installed Android SDK & Gradle versions in Task 1 and align AGP cleanly before building |
| Daily Card drift in Android Doze mode | Med | Use `AlarmManager.setWindow` / `setAndAllowWhileIdle` (no `SCHEDULE_EXACT_ALARM` needed) triggering an expedited notifier / `WorkManager` job |
| Internal transfers / credit card double-counting | Med | Tag self-transfers (`TRANSFER`) and exclude them from spend, budgets, and burn-rate forecasts; track `CREDIT_CARD` as liability separate from spendable cash |

## Open Questions

None blocking Phase 0/1! Minor future design choice when we reach Phase 4:
- When building the optional relay adapter later, decide whether to host it on **Cloudflare Workers / Supabase / Firebase** and whether to offer Web Push PWA, email, or both for external participants.
