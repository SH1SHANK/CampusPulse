# Changelog

All notable changes to **CampusPulse** will be documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/),
and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [1.0.0] - 2026-12-15

### Added
- **CampusPulse Rebrand & Material 3 Expressive UI:** Collapsible `LargeTopAppBar`, animated hero status card, `FilledTonalButton` actions, and `Motion.kt` spring presets (`settle`, `soft`, `pop`, `snappy`).
- **Native Splash Screen & Brand Intro:** Android 12+ `androidx.core:core-splashscreen` integration paired with a `~650ms` spring-animated Compose brand intro.
- **Animated 3-Step Onboarding:** Interactive `HorizontalPager` walkthrough guiding users through Keystore credentials, Hostel/Academic Wi-Fi discovery, and permissions.
- **Smart Multi-Endpoint Discovery (`PortalEndpointResolver`):** Automatically resolves Hostel (`172.20.28.1:8002`), Academic Campus (`172.20.24.1:8002`), Wi-Fi gateway `:8002`, and captive redirect URLs within `172.20.0.0/16`.
- **Auto-Pause Off Campus:** Automatically pauses background probes and `PeriodicConnectivityWorker` checks when disconnected or on non-campus Wi-Fi.
- **Legal, Open Source & GitHub Issues Support:** Added in-app Privacy Policy, Terms of Service, Open Source Licenses, and direct Bug Report / Feature Request links to `SH1SHANK/CampusPulse`.

### Security
- **Hardware-Backed AES-256-GCM Encryption:** Credentials stored in Android Keystore and excluded from both cloud backups and device-to-device transfers (`backup_rules.xml`, `data_extraction_rules.xml`).
- **Strict Origin Pinning & WebView Hardening:** `PortalScreen` enforces `PortalEndpointResolver.isAllowedOrigin` on navigation and credential JS injection, and `PortalHttpClient` blocks pfSense WebGUI admin pages.
- **R8 Minification & Resource Shrinking:** Enabled `isMinifyEnabled = true` and `isShrinkResources = true` for release builds.
