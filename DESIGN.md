# DESIGN.md — Even

> **Visual direction:** Calm, honest consumer money — adapted from **Wise's** clarity and high-contrast readability, paired with **Linear's** restrained dark-mode list precision, expressed natively in **Android Material 3 (Jetpack Compose)**.
>
> **Core feeling:** *"My money is handled. Zero accounting dread."*

---

## 1. Design Principles (from Product Brief + `design-taste-frontend`)

1. **Start inside the task:** Home opens straight to your Unified Net balance, Today's spend, and recent entries — no marketing hero, no clutter, no tutorial banners.
2. **One dominant number per surface:** The balance on Home, today's total on the Daily Card, the amount owed on a Group card. Secondary metadata stays quiet below it.
3. **Space over chrome:** Separate sections with whitespace and subtle tonal surfaces rather than heavy shadows, nested card borders, or decorative divider soup.
4. **Honest numbers first:** Reconcile totals cleanly, label estimated vs verified balances plainly (`Verified 2h ago` vs `Estimated — tap to check`), and use tabular figures (`tnum`) on every `₹` amount so columns align vertically.
5. **No generic AI/fintech tropes:** No neon purple/cyan gradients, no glowing charts, no crypto red/green ticker energy, no card trios filled with fake icons, no `01/02` step badges, no uppercase mono eyebrow spam.
6. **One-color, calm iconography:** Use monochrome Material Symbols Rounded (`20–24dp`) tinted by content hierarchy — color signals *meaning* (credit vs debit vs needs review), not decoration.

---

## 2. Color System (Light & Dark Material 3 Tokens)

All body copy and button label pairings meet **WCAG AA (`>= 4.5:1`)**; non-text UI accents and icons meet **`>= 3:1`**.

### Light Mode (Default Daytime)
| Role | Token | Hex | Usage |
|---|---|---|---|
| Background | `background` | `#F6F7F5` | Warm off-white canvas (softer than `#FFFFFF` glare) |
| Surface / Card | `surface` | `#FFFFFF` | Daily Card, transaction group container, bottom sheets |
| Surface Variant | `surfaceVariant` | `#EDF0EB` | Account filter chips, subtle input fills, pressed states |
| Primary Ink | `onBackground` / `onSurface` | `#122019` | Headings, balances, primary text (`> 14:1` on surface) |
| Secondary Ink | `onSurfaceVariant` | `#4E5D55` | Timestamps, merchant subtitles, hints (`>= 6.3:1` on surface) |
| Hairline Border | `outlineVariant` | `#DCE2DC` | Subtle 1dp dividers between list rows only |
| Primary Action | `primary` | `#163300` | Deep forest green (Wise-inspired anchor) for primary CTAs |
| On Primary | `onPrimary` | `#FFFFFF` | Text on primary button (`> 14:1`) |
| Brand Accent | `secondary` | `#9FE870` | Calm lime accent for **filled pill backgrounds** (pair **always** with `#163300` ink!). Do **not** use directly on `#FFFFFF` for progress bars or icons (use `primary` `#163300` or `credit` `#1E6B3A` in Light Mode so non-text contrast stays `>= 3:1`). |
| On Accent | `onSecondary` | `#163300` | Dark forest text on lime (`9.45:1`) |
| Money In (Credit) | `credit` | `#1E6B3A` | Received UPI / income text (`>= 6.2:1` on `#FFFFFF`) |
| Money Out (Debit) | `debit` | `#122019` | Neutral dark ink for normal spends (never angry red!) |
| Warning / Check | `warning` | `#8A5300` | Needs review, 80% budget alert, stale listener (`>= 5.8:1`) |
| Warning Tint | `warningContainer` | `#FFF3DC` | Subtle amber chip/banner fill |
| Destructive / Owed | `error` | `#B3261E` | Delete confirm, overdue disputed state (`>= 5.9:1`) |
| On Error | `onError` | `#FFFFFF` | Text on destructive button (`>= 5.9:1`) |
| Error Tint | `errorContainer` | `#FDECEA` | Subtle error/dispute chip fill |

### Dark Mode (Linear-Inspired Restraint)
| Role | Token | Hex | Usage |
|---|---|---|---|
| Background | `background` | `#0F1210` | Deep neutral pine-charcoal (not harsh `#000000`) |
| Surface / Card | `surface` | `#161B18` | Elevated sheets, Daily Card, grouped rows |
| Surface Variant | `surfaceVariant` | `#202723` | Chips, pills, pressed rows |
| Primary Ink | `onBackground` / `onSurface` | `#EFF3EF` | Balances, titles (`> 15:1`) |
| Secondary Ink | `onSurfaceVariant` | `#9AA7A0` | Metadata, dates (`>= 6.8:1`) |
| Hairline Border | `outlineVariant` | `#252E29` | Quiet 1dp separation |
| Primary Action | `primary` | `#9FE870` | Lime primary CTA in dark mode |
| On Primary | `onPrimary` | `#163300` | Dark forest label on lime (`9.45:1`) |
| Brand Accent | `secondary` | `#9FE870` | Active pills & progress bar fills in dark mode (`>= 9:1` on `#161B18`) |
| On Accent | `onSecondary` | `#163300` | Dark forest text on lime (`9.45:1`) |
| Money In (Credit) | `credit` | `#7BE09B` | Credits & positive net (`>= 9:1`) |
| Money Out (Debit) | `debit` | `#EFF3EF` | Neutral light ink for normal spends |
| Warning / Check | `warning` | `#F2C166` | Needs review / 80% budget (`>= 9:1`) |
| Warning Tint | `warningContainer` | `#3A2A0A` | Subtle amber chip/banner fill in dark mode |
| Destructive | `error` | `#F29B96` | Delete confirm (`>= 7:1`) |
| On Error | `onError` | `#410E0B` | Text on destructive dark button (`>= 7:1`) |
| Error Tint | `errorContainer` | `#3B1715` | Subtle error/dispute chip fill in dark mode |

> **Rule:** Never use bright red for everyday spending (`-₹40 chai`). Debit uses calm primary ink; reserve red strictly for destructive actions or overdue/error states. Reserve **Money In** green for actual credits and net-positive indicators.

---

## 3. Typography (Android Compose / Material 3)

- **Primary Font:** `Plus Jakarta Sans` (or `Inter` fallback) — clean geometric clarity. Verify in Task 1 that the bundled font includes the `₹` (`U+20B9`) glyph with matching tabular (`tnum`) advance width to avoid fallback jumps.
- **Numbers Rule:** Apply `fontFeatureSettings = "tnum"` on every balance, transaction row, split share, and chart axis label.

| Role | Size | Weight | Line Height | Tracking | Usage |
|---|---|---|---|---|---|
| `displayLarge` | `36sp` | Bold (`700`) | `42sp` | `-0.8sp` | Hero balance on Home (`₹12,480`) |
| `headlineSmall` | `22sp` | SemiBold (`600`) | `28sp` | `-0.3sp` | Screen titles, Daily Card total |
| `titleMedium` | `16sp` | SemiBold (`600`) | `22sp` | `0sp` | Merchant names, group titles, sheet headings |
| `bodyMedium` | `14sp` | Regular (`400`) | `20sp` | `0sp` | Descriptions, notes, reminder previews |
| `labelLarge` | `14sp` | SemiBold (`600`) | `20sp` | `0sp` | Buttons, account filter chips |
| `labelMedium` | `12sp` | Medium (`500`) | `16sp` | `0.1sp` | Timestamps, status tags (`Verified`, `Estimated`) |

- Keep amounts readable without decimal noise when paise = `00` (`₹40`, `₹5,432`); show paise only when non-zero (`₹5,432.50`).

---

## 4. Layout, Spacing & Elevation

- **Base grid:** `4dp` multiples (`4, 8, 12, 16, 20, 24, 32dp`).
- **Screen horizontal padding:** `16dp` on phones (`<= 600dp`), centered max-width `640dp` on foldables/tablets, full `1200dp` max container on Phase 6 PC dashboard.
- **Corner radii:**
  - Cards & bottom sheets: `20dp` (sheets top-only `28dp`)
  - Rows inside grouped card: flat inside outer `20dp` surface, `1dp` inset hairline
  - Buttons & filter chips: full pill (`999dp`) or `14dp` for dense action strips
- **Touch targets:** Minimum `48dp × 48dp` for every interactive button, chip, swipe reveal, and inline action.
- **Elevation:** Flat by default. Use tonal contrast (`surface` on `background`) instead of drop shadows; reserve subtle elevation only for bottom sheets, FAB/voice trigger, and snackbars.
- **Edge-to-Edge (`targetSdk 36`):** Pad top app bars with `statusBarsPadding()` and bottom sheets/bars with `navigationBarsPadding()` + `imePadding()`.

---

## 5. Voice & Microcopy Rules (`taste-copywriting`)

Write in plain, warm, ordinary English (matching Hinglish naturally only where the user expects Indian context, like `chai`, `kirana`, `bacha hai`). Every screen should be readable in **3 seconds**.

### Core Rules
- **2–4 words per button.** Name the action + object. `"Send reminder"` must open/send the reminder; `"Delete entry"` deletes.
- **Never sound like an accountant or guilt-trip the user.** Avoid *"Ledger Reconciliation Discrepancy"* → write *"₹120 difference — fix balance?"*
- **State facts, never fake urgency or unverified success.** If a balance is estimated (no recent check), label it `Estimated`. Never say *"All synced!"* if the listener is disconnected.
- **Read notifications and reminders alone.** A reminder sent to Rahul via WhatsApp must make complete sense without opening Even:
  > *"Hey Rahul, ₹400 pending for Goa dinner. You can pay via UPI: `upi://pay?...`"*
- **Smallest fix for errors.** Tell what happened and the single tap to fix it.

### Copy Matrix
| Context | Good Copy | Avoid |
|---|---|---|
| Home balance label | `Net balance` + `Estimated` or `Verified today` | `Reconciled Liquid Assets` |
| Daily Card title (10:00 PM) | `Today: ₹340 spent` | `Your Daily Financial Digest Is Ready!` |
| Daily Card body | `Food ₹220 · Travel ₹120 · Balance ₹5,432` | `Tap to review your comprehensive daily report` |
| Inline notification buttons | `Food` · `Split` · `Ignore` / `All correct` | `Categorize`, `Manage`, `Dismiss` |
| Balance Verification prompt | `Is ₹5,432 right?` → `Yes, right` / `Fix balance` | `Confirm Account Balance Accuracy` |
| Listener stopped warning | `Auto-capture paused` → `Fix battery` | `Error 403: Service Unbound` |
| Voice widget empty hint | `Say "chai 20"` | `Tap microphone to initiate voice transaction entry` |
| Undo snackbar | `Deleted chai ₹20` → `Undo` | `Transaction successfully removed from database` |
| Group external badge | `Not on Even` | `Unregistered External Entity` |
| Budget 80% warning | `Food: ₹800 left this month` | `ALERT: You have exceeded 80% threshold!` |
| Empty Home state | `No spends yet` + `Add cash` | `Your ledger is currently empty! Start tracking now!` |
| Large unknown debit | `₹2,000 to Ramesh — split or personal?` | `Unusual Transaction Detected!` |

---

## 6. Motion & Haptics

- **Purposeful, short motion:** `150–250ms` cubic-bezier (`FastOutSlowIn`) for sheet opens, category chip swaps, and balance number roll (`AnimatedContent`).
- **Swipe feedback:** Soft haptic tick (`HapticFeedbackType.TextHandleMove`) at swipe threshold for category change / delete.
- **Reduced motion:** Respect Android `ANIMATOR_DURATION_SCALE == 0` / reduced-motion preference by snapping directly to final state.
- **1-tap satisfaction:** Subtle checkmark transition when Daily Review confirms *"All correct"*.

---

## 7. Accessibility Checklist

- All text & primary buttons meet **WCAG AA `4.5:1`**; icons/accents/progress bars meet **`3:1`** (WCAG 1.4.11).
- **Color is never the sole indicator of meaning:** pair colors with `+`/`−` signs, icons, or status text (`Verified`, `Estimated`, `Disputed`).
- Works cleanly up to **1.5× system font scale** without truncating ₹ amounts (allow `displayLarge` hero balance to gracefully shrink/auto-size for 7+ digit totals like `₹12,34,567.50` at `1.5×`).
- Every icon-only button has a descriptive `contentDescription` (`"Add cash by voice"`, `"Sync balance"`).
- Swipe actions always have a non-swipe tap fallback (tap row → edit sheet) for accessibility & one-handed use.
