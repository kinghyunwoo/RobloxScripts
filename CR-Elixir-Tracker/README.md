# CR Elixir Tracker

Android Studio project and GitHub Actions APK build.

## Build in GitHub Actions
Every push affecting this folder triggers the workflow at `.github/workflows/cr-elixir-tracker.yml`.
Open the repository's Actions tab and download the `CR-Elixir-Tracker-debug-apk` artifact when the run succeeds.

## Current implementation status
- MediaProjection permission flow and foreground capture service: implemented.
- Floating overlay: implemented.
- Basic elixir regeneration and card-cost calculation class: implemented but not yet wired to recognition.
- Automatic card recognition, validated card dataset, and automatic 8-card cycle tracking: not implemented yet.

The app does not claim to detect cards yet; it shows a capture-connected status only. Do not treat its displayed state as a live opponent-elixir reading until the recognition model and match-phase handling are implemented and tested.
