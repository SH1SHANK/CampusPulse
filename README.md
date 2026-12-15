<div align="center">

<img src="docs/banner.svg" alt="CampusPulse Banner" width="100%" />

<br /><br />

[![Release](https://img.shields.io/github/v/release/SH1SHANK/CampusPulse?style=for-the-badge&color=2563EB)](https://github.com/SH1SHANK/CampusPulse/releases)
[![License: MIT](https://img.shields.io/badge/License-MIT-10B981?style=for-the-badge)](LICENSE)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.3-7F52FF?style=for-the-badge&logo=kotlin&logoColor=white)](https://kotlinlang.org/)
[![Jetpack Compose](https://img.shields.io/badge/Jetpack%20Compose-Material%203%20Expressive-4285F4?style=for-the-badge&logo=jetpackcompose&logoColor=white)](https://developer.android.com/compose)
[![Min SDK](https://img.shields.io/badge/Android-8.0%2B%20(API%2026)-3DDC84?style=for-the-badge&logo=android&logoColor=white)](https://developer.android.com/)

**Zero-tap captive portal detection, multi-endpoint campus discovery, and hardware-encrypted auto-login for NIT Calicut Hostel & Academic Wi-Fi networks.**

[Download Latest APK](https://github.com/SH1SHANK/CampusPulse/releases/latest) • [Report a Bug](https://github.com/SH1SHANK/CampusPulse/issues/new?template=bug_report.yml) • [Request Feature](https://github.com/SH1SHANK/CampusPulse/issues/new?template=feature_request.yml)

</div>

---

## Features

- **Smart Multi-Endpoint Discovery (`PortalEndpointResolver`):** Automatically adapts between Hostel (`172.20.28.1:8002`), Academic Campus (`172.20.24.1:8002`), Wi-Fi gateway `:8002`, and dynamic `captive.apple.com` redirect URLs inside `172.20.0.0/16`.
- **Auto-Pause Off Campus:** Suspends background probes and periodic workers when disconnected or on non-campus Wi-Fi (`NO_WIFI` / `NON_TARGET_WIFI`) to preserve battery.
- **Hardware-Backed Keystore Security:** Encrypts Roll Number and Password with **AES-256-GCM** via Android Keystore (`KeystoreManager` + `SecureCredentialStore`), excluded from cloud backups and device transfers.
- **Strict Origin Pinning & Admin Guard:** Rejects off-origin redirects and pfSense WebGUI admin pages (`usernamefld`, `passwordfld`, `__csrf_magic`) before credentials are ever sent.
- **Account Lockout & Budget Protection:** Stops automated retries on credential rejection (until credentials change or manual override) and caps hourly login (`10/hr`) and wedged-disconnect (`3/hr`) budgets.
- **Material 3 Expressive UI & Motion:** Android 12+ `SplashScreen`, animated 3-step onboarding guide, physics-driven spring transitions (`NitcMotion`), and a real-time redacted diagnostics viewer.

---

## How It Works

```mermaid
flowchart LR
    WiFi["Wi-Fi Connected (ConnectivityManager)"] --> Filter{"Campus SSID or 172.20.0.0/16?"}
    Filter -- No --> Pause["Auto-Pause (Off-Campus Idle)"]
    Filter -- Yes --> Probe["Probe captive.apple.com (Wi-Fi Bound)"]
    Probe -- 200 Success --> Online["ONLINE (No Action)"]
    Probe -- Redirect / Captive --> Resolve["PortalEndpointResolver (Hostel / Academic / Redirect)"]
    Resolve --> Policy["LoginController.decide() (Lockout + Budgets)"]
    Policy -- Attempt Login --> Submit["PortalHttpClient (Origin-Pinned POST)"]
    Submit --> Verify["Verify Internet (Apple + Google 204)"]
```

1. **Observe (`NetworkMonitor`):** Listens to Wi-Fi `NetworkCapabilities` & `LinkProperties`, debounces noise, and skips redundant probes when Android already reports `NET_CAPABILITY_VALIDATED`.
2. **Decide (`LoginController`):** Pure deterministic policy engine checks campus match, rejection lockout hash, hourly budgets, and auto-login settings.
3. **Execute (`LoginCoordinator`):** Binds HTTP sockets directly to the Wi-Fi `Network` handle (preventing cellular leaks), handles wedged sessions (`logout_id`), submits credentials only to verified pfSense forms, and confirms internet access.

---

## Codebase & Folder Architecture

```text
.
├── .github/ISSUE_TEMPLATE/          # Bug report & feature request templates
├── app/src/main/
│   ├── AndroidManifest.xml          # Permissions, BootReceiver, ForegroundService, CAPTIVE_PORTAL
│   ├── res/
│   │   ├── values/                  # App name (CampusPulse), SplashScreen theme
│   │   └── xml/                     # network_security_config, backup_rules, data_extraction_rules
│   └── kotlin/com/nitclink/android/
│       ├── MainActivity.kt          # Edge-to-edge host + Android 12+ installSplashScreen()
│       ├── Navigation.kt            # Spatial AnimatedContent transitions + onboarding gate
│       ├── data/
│       │   ├── model/               # AppSettings, NetworkState (18 states), DiagnosticLog
│       │   ├── preferences/         # SettingsDataStore, DiagnosticLogRepository (150-entry redacted buffer)
│       │   ├── repository/          # NitcLinkRepository
│       │   └── security/            # KeystoreManager (AES-256-GCM), SecureCredentialStore
│       ├── network/
│       │   ├── classifier/          # Deterministic NetworkClassifier
│       │   ├── monitor/             # NetworkMonitor, WifiInfoProvider (172.20.0.0/16)
│       │   └── probe/               # NetworkProbe (captive.apple.com & generate_204)
│       ├── portal/
│       │   ├── client/              # PortalEndpointResolver, PortalHttpClient
│       │   ├── controller/          # LoginController (pure policy + lockout + budgets)
│       │   ├── coordinator/         # LoginCoordinator (single-flight pipeline)
│       │   └── webview/             # PortalJsBridge
│       ├── receiver/                # BootReceiver
│       ├── service/                 # NetworkMonitoringService, NotificationHelper
│       ├── ui/
│       │   ├── diagnostics/         # DiagnosticsScreen (animateItem filtering + redacted logs)
│       │   ├── home/                # HomeScreen (Material 3 Expressive hero + spring buttons)
│       │   ├── onboarding/          # OnboardingScreen (animated 3-step setup guide)
│       │   ├── portal/              # PortalScreen (origin-pinned WK/WebView fallback)
│       │   ├── settings/            # SettingsScreen (Keystore, SSIDs, Discovery, Legal & Support)
│       │   ├── splash/              # SplashIntro (spring-physics brand intro)
│       │   └── theme/               # Color, Type, AppIcons, NitcMotion springs
│       └── worker/                  # PeriodicConnectivityWorker (off-campus aware)
├── CHANGELOG.md
├── CONTRIBUTING.md
├── LICENSE
├── OPEN_SOURCE_LICENSES.md
├── PRIVACY_POLICY.md
├── SECURITY.md
└── TERMS_OF_SERVICE.md
```

---

## Building & Testing

### Prerequisites
- Android Studio / JDK 21
- Android SDK Platform 36 (`minSdk 26`, `targetSdk 35`)

### Commands
```bash
# Run unit tests
./gradlew testDebugUnitTest

# Build R8-minified Release APK
./gradlew assembleRelease

# Build Play-ready Android App Bundle (AAB)
./gradlew bundleRelease
```

---

## Documentation & Legal

- [Changelog](CHANGELOG.md)
- [Privacy Policy](PRIVACY_POLICY.md)
- [Terms of Service](TERMS_OF_SERVICE.md)
- [Security Policy](SECURITY.md)
- [Open Source Licenses](OPEN_SOURCE_LICENSES.md)
- [Contributing Guide](CONTRIBUTING.md)
- [Code of Conduct](CODE_OF_CONDUCT.md)
- [MIT License](LICENSE)
