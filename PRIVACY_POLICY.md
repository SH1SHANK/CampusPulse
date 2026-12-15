# Privacy Policy — CampusPulse

**Last Updated:** December 15, 2026

CampusPulse is committed to strict local-first privacy:

1. **Zero Telemetry or Tracking:** CampusPulse contains no analytics SDKs, advertising libraries, trackers, or remote telemetry servers.
2. **Hardware-Backed Credential Encryption:** Your NITC Roll Number and Portal Password are encrypted locally using Android Keystore (**AES-256-GCM**) and stored only in app-private Preferences DataStore.
3. **Excluded from Backups:** Encrypted preference files are explicitly excluded from Android Cloud Auto-Backup (`backup_rules.xml`) and Device-to-Device transfers (`data_extraction_rules.xml`).
4. **Scoped Network Transmission:** Credentials are transmitted exclusively over local Wi-Fi sockets (`Network.openConnection`) to pinned NITC campus captive-portal gateways (`172.20.x.x`) after verifying the portal is not a pfSense WebGUI admin page.
5. **Log Redaction:** In-memory diagnostic logs automatically redact passwords and sensitive fields.
6. **Feedback & Support:** Bug reports and feature requests are submitted voluntarily by you via GitHub Issues (`https://github.com/SH1SHANK/CampusPulse/issues`).
