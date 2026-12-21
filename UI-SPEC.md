# UI-SPEC.md — Even (GSD UI Design Contract)

**Companion to:** [`DESIGN.md`](DESIGN.md) · [`tasks/plan.md`](tasks/plan.md) · [`tasks/todo.md`](tasks/todo.md)
**Scope:** Phases 1–6 Android app (`com.even.tracker`, Jetpack Compose Material 3, `minSdk 26`, `compileSdk 37`, `targetSdk 36`).

---

## 1. Navigation Map (Flat & Thumb-Friendly)

Bottom navigation stays intentionally minimal (**3 tabs** in V1/V2; Insights/Search accessible from header & tab):
1. **Home** — Balance, today summary, quick voice/cash FAB, recent ledger feed.
2. **Groups** (Phase 4) — Active groups, external participants, simplified settle cards.
3. **Insights** (Phase 3/5) — Subscriptions, leaks, forecasts, budgets, goals, Weekly Wrapped.

Top bar right icons: **Search** (Phase 5) and **Settings** (Daily Card time, accounts, battery status, backups, PC dashboard).

---

## 2. Screen-by-Screen Contracts

### 2.1 Onboarding (3 Steps, < 30 seconds — Task 9)
- **Step 1 — Privacy Promise:** One clear headline (`Your data stays on your phone`), 3 short facts (`Reads payment notifications only`, `No bank login, no SMS`, `No ads or cloud account`), CTA: `Continue`.
- **Step 2 — Permissions & Battery:** Notification Access toggle (with live status badge), `POST_NOTIFICATIONS` prompt (API 33+), and OEM Battery Wizard shortcut (`Fix battery` — can do now or skip with reminder).
- **Step 3 — Daily Card & Balance:** Time picker defaulting to **`10:00 PM`** (`When should I check in?`), optional opening balance + cash on hand (`Skip for now` always visible). CTA: `Start using Even`.

### 2.2 Home & Ledger (Task 7)
- **Top Hero:** Unified Net balance (`displayLarge`, `tnum`), quiet status line (`Verified today` or `Estimated · Sync`), optional pill row of account chips (`All`, `Primary`, `Cash`, `Wallet`).
- **Contextual Banner (max 1 at a time):** Only shown when actionable — e.g., `Auto-capture paused → Fix battery`, or `2 entries need a quick tap → Review`. Never stacked banners!
- **Transaction List:** Grouped by day (`Today`, `Yesterday`, `19 Dec`), day subtotal right-aligned. Each row (`min 64dp`):
  - Left: simple monochrome category icon in `surfaceVariant` circle (`40dp`)
  - Center: merchant name (`titleMedium`, 1 line ellipsis) + quiet subtitle (`Food · 6:15 PM · Primary`)
  - Right: formatted amount (`₹40`, credit in `credit` green with `+`, normal debit in primary ink)
- **Row Gestures:**
  - Swipe right → quick category picker
  - Swipe left → `Delete` with immediate snackbar `Undo`
  - Tap row → lightweight Edit Sheet (`Change category`, `Switch account`, `Split`, `Not mine`, `Delete`)
- **Primary Action:** Compact bottom-right voice/cash FAB (`48–56dp`) opening quick voice/cash sheet.

### 2.3 Glance Home Screen Widget (Task 10)
- Compact `2×1` or `3×1` pill widget matching system light/dark mode.
- **1 tap on Mic** launches translucent `VoiceCaptureActivity` (`Say "chai 20"`).
- Saves straight to `Cash`, closes smoothly, and posts a 1-tap `Undo` toast/notification.
- Fallback tap on `+` opens minimal numeric keypad with 3 recent category chips (`Chai`, `Auto`, `Food`).
- Edge states: if mic permission is denied or voice parse fails → `Didn't catch that — type amount` opening the keypad immediately.

### 2.4 Daily Card Notification (Task 11)
- Fires at user's chosen time (default **`10:00 PM`**) via `AlarmManager.setWindow` / `setAndAllowWhileIdle`.
- **When all entries are high-confidence:** Title `Today: ₹340 spent`, body `Food ₹220 · Travel ₹120 · Balance ₹5,432`, actions: `All correct` · `Review`.
- **When an entry is uncertain:** Shows that entry (`₹2,000 to Ramesh`) with direct zero-app-open inline actions: `Food` · `Split` · `Ignore`.
- **When listener was silent > 24h:** Replaces summary softly with `Auto-capture paused · Tap to fix`.

### 2.5 Daily Review Sheet & Balance Verification (Task 12)
- Modal bottom sheet (`28dp` top radius) showing:
  1. **Today total** + simple category horizontal bars (no busy pie chart).
  2. **Quick fixes** (only entries with confidence `< 0.90`).
  3. **Honest Balance Check:** `Is ₹5,432 right?` → `Yes, right` (logs `USER_VERIFIED`) or `Fix balance` (opens numeric input, shows exact difference `−₹120 adjustment`, logs explicit `ADJUSTMENT`).
  4. **Tomorrow preview** (Phase 3): `Keep ~₹500 ready (Netflix ₹299 + travel)`.
- Zero-spend edge state: `No spends today · Balance ₹X` with `Yes, right` / `Add cash`.

### 2.6 Groups & External Participants (Tasks 18–22)
- Group header shows net summary (`You get ₹800` or `You owe ₹250` or `All settled`) + `Share QR` (compact snapshot) button.
- Members clearly distinguish app users vs **External Participants** with a quiet subtitle (`Not on Even`).
- Simplified settlements card lists minimum transfers (`Rahul → You · ₹400`) with 1-tap **`Settle`** (`upi://pay` + fallback copy UPI ID) or **`Remind`** (`ExternalNotifierPort` → WhatsApp/SMS/Share Sheet **outbound share intent — zero SMS permissions**).
- Split sheet supports `Equal`, `%`, `Exact`, `Shares`, `Exclude`, and `Dispute` flag, plus choosing **`Paid by`** (including any external friend).
- Auto-split & recurring group kharcha: subtle `Split this?` prompt suggesting learned people (Task 19); recurring templates (rent/maid/WiFi/bijli) listed under the group header with next due date (Task 21).
- Edge states: empty state `No groups yet` → `Create group`; if WhatsApp isn't installed, fall back seamlessly to Android Share Sheet.

### 2.7 Insights, Photo Bill Split & PC Dashboard (Phases 3, 5, 6)
- **Subscriptions & Leaks (Task 16):** Detected recurring list (Netflix, Spotify, WiFi) with `±15%` price-change badge (e.g., `₹199 → ₹299`), plus a calm monthly micro-spend summary (`Small spends: ₹1,420 this month`).
- **Photo Bill Split (Task 23):** Full-width receipt preview top, editable parsed line items below, horizontal avatar/name chips to tap-assign each item (including external friends), live per-person totals footer including proportional GST/tip. Edge state: unreadable/blurry OCR → `Couldn't read items — add manually`; camera denied → gallery picker fallback.
- **Weekly Wrapped (Task 24):** Calm Sunday card — 4 readable slides max (week total vs last week, top category, biggest small leak, best streak). Optional toggle to hide balance before sharing.
- **Budgets & Goals (Task 25):** Simple rounded horizontal progress bars (`credit` `#1E6B3A` in Light Mode / `#9FE870` in Dark Mode; `warning` amber at 80% with `₹800 left`).
- **PC Dashboard (Task 28):** Phone shows `WiFi only · Expires when closed · PIN: 4829`; single-column responsive web view reuses `DESIGN.md` tokens for monthly trend, category breakdown, and CSV export.

### 2.8 Supporting Screens & Utility Flows
- **OEM Battery Fix Wizard (Task 8):** Detected phone brand (`Xiaomi`, `Oppo`, `Vivo`, `Samsung`, etc.), short step checklist, live Notification Access + heartbeat status badge, safe deep-link CTA (`Open battery settings`), plus `Skip for now`.
- **Settings (Task 11+):** Grouped flat sections — Daily Card time (default `10:00 PM`), Accounts (`Primary`, `Cash`, `Wallet`, `CREDIT_CARD` liability, `TRANSFER` rule info), Battery health, Backup & restore, and LAN PC dashboard toggle.
- **Talking Search (Task 26):** Mic + text bar with 3 tappable example chips (`travel this month`, `chai last week`, `Rahul owes`). Returns concise answer card + matching rows. Unparsed fallback: `Couldn't understand — try "chai last week"`.
- **Backup & Restore (Task 27):** `Export JSON`, `Export CSV`, and `Import backup` showing a plain record-count preview before confirming overwrite.

---

## 3. State Coverage (Every Primary Screen Must Handle All 4)

| State | Visual & Copy Rule |
|---|---|
| **Loading** | Quiet tonal skeleton rows (no spinning modal blockers) |
| **Empty** | Short honest line + 1 clear button (`No spends yet` → `Add cash`) |
| **Error / Degraded** | Plain cause + smallest fix (`Auto-capture paused` → `Fix battery`, `UPI app not found` → `Copy UPI ID`) |
| **Success** | Instant UI update via Room `Flow` + brief reversible feedback (`Undo` snackbar, subtle checkmark) |

---

## 4. Key Ergonomics & Anti-Accounting Rules

- **Max 1 tap daily** on the happy path (`All correct` in notification shade).
- **Zero modal nag stacks** — never show two permission dialogs or two review prompts back-to-back.
- **Reversible by default** — Delete, Ignore (`Not mine`), and Balance Fix all keep an Undo or audit trail.
- **No floating-point flicker** — integer paise formatted consistently across rows, totals, charts, and share text.
