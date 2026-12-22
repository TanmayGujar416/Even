# Contributing to Even

Thanks for helping improve Even!

## Core Invariants (Please Keep These Intact)

1. **Integer paise only:** Store and calculate all monetary values as `Long` paise — never `Double` or `Float`.
2. **No SMS / mic / exact-alarm permissions in V1:** Do not add `READ_SMS`, `SEND_SMS`, `RECEIVE_SMS`, `RECORD_AUDIO`, or `SCHEDULE_EXACT_ALARM` to `AndroidManifest.xml`.
3. **Explicit Room migrations:** Whenever changing a Room entity, increment `EvenDatabase` version and add a tested `Migration(old, new)` — never use destructive fallback migrations.
4. **Offline-first defaults:** Group sharing and personal analytics must work without a backend or internet connection.
5. **UI consistency:** Follow the color tokens, tabular numerals (`tnum`), `48dp` touch targets, and plain-language copy guidelines in [DESIGN.md](DESIGN.md) and [UI-SPEC.md](UI-SPEC.md).

## Workflow

1. Fork the repository and create a feature branch from `master`.
2. Keep changes focused and add unit tests for domain logic (parsers, dedup, balance math, splits, smart rules).
3. Run the build and unit tests locally before opening a PR:
   ```bash
   ./gradlew assembleDebug testDebugUnitTest --console=plain
   ```
4. Open a pull request describing *what* changed, *why*, and how you verified it (unit tests / emulator / device).
