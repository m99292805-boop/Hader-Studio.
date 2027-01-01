# Hader Studio 1.0

Android historical-research and local-command assistant. No real trading or account access.

## What changed
- Native Android dashboard with Arabic and English interface, dark/light themes.
- Separate home, research, results, history and settings pages.
- Local command assistant: help, historical research, app launch, search, dial, alarm and voice recognition.
- Background execution with interruption and stale-result protection.
- Local history now saves report and chart curves.
- Historical simulation labels its daily entry restriction accurately.
- UTC dates, CSV quote escaping, cancellation checks, signal validation.
- CI runs unit tests, Android lint and debug build and uploads diagnostics.

## Commands
- Arabic: مساعدة، حلل ذهب، حلل يورو، حلل نفط، افتح الحاسبة، ابحث أندرويد، اتصل 123، منبه 7:30.
- English: help, research gold, research euro, research oil, open calculator, search Android, dial 123, alarm 7:30.

## Build
Requires JDK 17, Android SDK 34 and Gradle 8.7. The source archive has no Gradle wrapper.
Run `gradle testDebugUnitTest lintDebug assembleDebug`.
GitHub Actions uses Gradle 8.7 and uploads the debug APK if successful.

## Limits
- The assistant is rule-based, not a connected language model.
- No API key, chat backend, brokerage or live execution.
- Voice recognition uses the device service and may require network access.
- Market data is fetched from an unofficial Yahoo chart endpoint and may be unavailable.
- The last provider bar is excluded conservatively. Large-gap counts may include weekends and holidays.
- Costs are illustrative, not broker quotes. Results are not forecasts.
- The daily 3% rule restricts new entries based on realized daily equity; it is not a guaranteed maximum loss.
- Drawdown is calculated from closing equity marks, not all intrabar extremes.
- History stores report and curves, not a full raw-data snapshot or independently reproducible experiment.
- Local Kotlin regression tests were run with a lightweight compatible assertion runner; Android build, Lint, emulator and real network were not available in the editing environment.

## Version 1.1 maintenance patch
- Clearing history also clears the last persisted report and visible curves.
- Opening a history item persists the selected report.
- Last research error remains visible when revisiting the research page during the same activity lifetime.
- Android build and device testing remain required.

## Version 1.2 maintenance patch
- Track research state on the UI thread rather than relying on Future completion timing.
- Reset research state on success, failure and cancellation.
- Reject infinite chart values and recover from invalid history JSON.
- XML parsing and basic brace checks passed; these are not Android compilation or device tests.

## V4 maintenance patch
- Reset research state on success, failure and cancellation.
- Restore charts matching the selected report and skip malformed history items.
- Disable Android automatic backup.
- Android build, lint and device testing remain required.
