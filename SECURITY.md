# Security Policy

## Reporting a Vulnerability

If you discover a security vulnerability in **CampusPulse** (such as credential leakage, origin-pinning bypass, or Keystore handling issues), please report it privately via GitHub Security Advisories or contact `@SH1SHANK` before disclosing publicly.

## Security Guarantees

- Credentials are encrypted with Android hardware Keystore (**AES-256-GCM**) and excluded from cloud backups and device transfers.
- Portal submissions only occur on pinned `172.20.0.0/16` campus origins and refuse pfSense WebGUI admin pages (`usernamefld`, `passwordfld`, `__csrf_magic`).
- Diagnostic logs redact passwords and sensitive session fields.
