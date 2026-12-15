# Contributing to CampusPulse

Thank you for considering contributing to **CampusPulse**!

## How to Contribute

1. **Bug Reports & Feature Requests:** Open an issue using the [Bug Report](.github/ISSUE_TEMPLATE/bug_report.yml) or [Feature Request](.github/ISSUE_TEMPLATE/feature_request.yml) template. Never paste passwords or session cookies in issues.
2. **Pull Requests:**
   - Fork `SH1SHANK/CampusPulse` and create a feature branch.
   - Keep changes focused and preserve existing security invariants (hardware Keystore encryption, strict `172.20.0.0/16` origin pinning, pfSense WebGUI admin guard).
   - Ensure `./gradlew testDebugUnitTest assembleRelease` passes before opening a PR.
