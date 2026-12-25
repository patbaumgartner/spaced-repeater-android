# Changelog

All notable changes are documented here. The project follows
[Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## Unreleased

### Changed

- Java and Kotlin bytecode now targets 17 while builds continue to use JDK 27.
- CI's required `Test, lint, and package` context is now an aggregate of the
  build/unit-test and instrumented jobs; Dependabot auto-merge verifies the
  corresponding hosted protection before it is enabled.

### Fixed

- Added an explicit Room v1→v2 migration and removed destructive fallback so
  upgrades retain offline decks, scheduling state, and review history.
- Review reminders no longer require the nonexistent runtime notification
  permission on Android 8–12; API 33+ still requires `POST_NOTIFICATIONS`.
- ZIP entry limits now include directories, closing an empty-directory bypass
  of the archive entry cap.

### Audit Findings (fix/audit-findings branch)

- **MED-2**: Fixed rate() double-tap race condition by adding `inFlight` flag to
  `StudyUiState` that is set synchronously before launching the rating coroutine.
- **MED-3**: Updated `ContrastTest` to derive colors from `Color.kt` tokens instead
  of hardcoded hex strings. Added `OnAccent` token for White on Coral/BrandCyan pairings.
- **LOW-6**: Changed `AuthorNote.kt` fontWeight from `Bold` to `SemiBold` to match
  Manrope's bundled weights.
- **LOW-7**: Replaced hardcoded `Color.White` in `StudyScreen.kt` with `OnAccent` token.
- **LOW-9(a)**: Added KDoc marking `DeckEntity.cardCount` as vestigial (candidate for
  removal in a future Room migration).
- **LOW-9(b)**: Removed unused `AppPreferences` data class and public `prefs` getter
  from `AppPreferencesRepository.kt`.
- **LOW-10**: Added `sweepOrphans()` cleanup in `DeckMediaStore` called at app startup
  to remove orphaned media directories from crashes during deck deletion.
- **LOW-12**: Removed contradictory "Commit the updated PNG files" instruction from
  `docs/screenshots/README.md`.
- **LOW-13(a)**: Added UI test for ADR-0006 count-mismatch warning in `ImportScreenUiTest`.
- **LOW-13(b)**: Added typography weight and tracking assertions to `TypographyTest`.

## [0.2.0] - 2026-11-16

### Changed

- The About screen is aligned with the other apps, and the theme now follows
  the system setting

### Fixed

- Card counts are formatted consistently in the study and import screens
- The typeface licence is shown in About, and the author note is laid out on
  separate lines

## [0.1.0] - 2026-11-13

### Added

- Downloadable builds on the GitHub Releases page: every push to `main`
  publishes a signed **Snapshot** APK (prerelease), and every `vX.Y.Z` tag
  publishes a signed release with APK, AAB, and `SHA256SUMS`
  (`.github/workflows/release.yml`, ADR-0009).
- Release signing is configurable via `SR_*` environment variables or a local
  `keystore.properties`; `versionName`/`versionCode` can be set with
  `-PversionName` / `-PversionCode`.
- Deck import copies bundled `media/` images to app-private storage, and the
  study screen renders Markdown image references (`![alt](media/file.png)`) on
  the front and back of cards. Media is removed together with its deck.
- Import preview now shows the **actual** number of card files found in the
  archive; when it differs from the manifest-declared `cardCount`, an integrity
  warning is shown (ADR-0006).
- ZIP packages are hardened against zip bombs: per-entry caps plus a cumulative
  uncompressed-byte cap and a maximum-entry count (`DeckPackageReader`).

### Changed

- The dark-theme preference now applies immediately: MainActivity collects the
  preference as a reactive flow, so toggling dark mode in Settings no longer
  requires an app restart.
- Deck due badges on Home are recomputed on a refresh ticker instead of a
  captured `now`, so they stay correct while the app is open (UC-02).
- Review reminders are gated on the Settings toggle: `POST_NOTIFICATIONS` is
  only requested while reminders are enabled, and switching the toggle off
  cancels any pending reminder immediately (UC-07).

### Fixed

- Card images are only decoded from inside the app-private media directory;
  `![alt](path)` references pointing anywhere else fall back to the alt text
  (defense in depth against crafted deck packages).
- Deck import read `deck.json` and `cards/` from the same consumed stream and
  bound card states to card id `0`; packages are now read in a single pass and
  states use the generated card ids.
- Deck import now persists the deck row, all card rows and their initial NEW
  states in **one** database transaction (arc42 §8.3); a crash mid-import can
  never leave a half-imported deck behind.
- `StudyViewModel.scheduleReminder()` no longer schedules a reminder at
  `Long.MAX_VALUE` when no card is due later: per UC-07 extension 3b, no
  reminder is scheduled (and any pending one is cancelled) when there is
  nothing due.
- The review-reminder worker re-checks the reminders-enabled preference before
  posting, so an opt-out is honored even if a request was already enqueued.
- `MainActivity` no longer requests `POST_NOTIFICATIONS` when reminders are
  disabled.
