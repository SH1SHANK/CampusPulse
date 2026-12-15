# CampusPulse — Smart Campus Wi-Fi & Portal Automation

A native Android application built with **Kotlin**, **Jetpack Compose**, and **Material 3 Expressive UI** for automatic captive-portal detection, smart endpoint discovery across NIT Calicut Hostel and Academic Wi-Fi networks, and hardware-encrypted credential security.

## Highlights

- **Smart Multi-Endpoint Discovery:** Automatically adapts between Hostel (`172.20.28.1:8002`), Academic Campus (`172.20.24.1:8002`), and dynamic captive-portal redirects within `172.20.0.0/16`.
- **Auto-Pause Off Campus:** Suspends background probes when disconnected or on non-campus Wi-Fi to preserve battery.
- **Hardware-Backed Keystore Security:** AES-256-GCM encryption via Android Keystore, excluded from cloud backups and device transfers (`backup_rules.xml`, `data_extraction_rules.xml`).
- **Strict Origin Pinning & Admin Guard:** Refuses off-origin redirects and pfSense WebGUI admin pages before transmitting credentials.
- **Native Material 3 Expressive UI:** Android 12+ `SplashScreen`, animated onboarding guide, physics-driven spring transitions, and real-time redacted diagnostics.

## Build & Test

```bash
./gradlew testDebugUnitTest
./gradlew assembleRelease
```

## Legal & Support

- [Privacy Policy](PRIVACY_POLICY.md)
- [Terms of Service](TERMS_OF_SERVICE.md)
- [Open Source Licenses](OPEN_SOURCE_LICENSES.md)
- [License (MIT)](LICENSE)
- **Bug Reports & Feature Requests:** [GitHub Issues](https://github.com/SH1SHANK/CampusPulse/issues)
