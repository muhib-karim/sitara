# Release Signing, Attestations & Distribution

This document summarizes what is active today in Sitara's GitHub Actions release pipeline (`.github/workflows/release.yml`) and which optional third-party certificates can be added for zero-warning OS store trust.

## Active Today (Verified in CI & Releases)

| Platform / Control | Status | Verification |
| --- | --- | --- |
| **Android APK (`.apk`)** | **Signed** (APK Signature Scheme v2/v3 via repo secrets `SIGNING_KEYSTORE_B64`, `SIGNING_KEY_ALIAS`, `SIGNING_KEY_PASSWORD`, `SIGNING_STORE_PASSWORD`) & **F-Droid reproducible** (`dependenciesInfo.includeInApk = false`, no `0x504b4453` block) | `python3 tools/field_test.py apk-audit sitara-v8.1.0.apk --require-signed` |
| **SLSA Build Provenance** | **Active** — keyless Sigstore attestations via `actions/attest-build-provenance@v2` for Android, iOS, Desktop, and SDK archives | `gh attestation verify <file> --repo muhib-karim/sitara` |
| **SHA-256 Checksums** | **Active** — `SHA256SUMS`, `SHA256SUMS.ios`, `SHA256SUMS.desktop-{linux,macos,windows}` | `sha256sum -c SHA256SUMS*` |
| **macOS Bundled `ffmpeg`** | **Ad-hoc signed** (`codesign --force --sign -`) static arm64 Mach-O with zero non-system dylibs (verified via `otool -L`) | `otool -L` / `codesign --verify` |

## Opt-In Paid Certificates (Auto-Activated When Secrets Are Added)

Because Apple Developer ID and Windows Authenticode certificates require paid organization/individual identities, CI gracefully falls back to ad-hoc/unsigned Desktop & iOS bundles when these secrets are absent.

### macOS Developer ID Signing & Notarization
Add these repository secrets under **Settings -> Secrets and variables -> Actions**:
- `APPLE_CERTIFICATE_P12_B64`: Base64-encoded Developer ID Application `.p12`.
- `APPLE_CERTIFICATE_PASSWORD`: Password protecting the `.p12`.
- `APPLE_SIGNING_IDENTITY`: Full certificate CN (e.g., `Developer ID Application: Your Name (TEAMID)`).
- `APPLE_ID`: Apple ID email for `notarytool`.
- `APPLE_TEAM_ID`: 10-character Apple Developer Team ID.
- `APPLE_APP_PASSWORD`: App-specific password generated at `account.apple.com`.

### Windows Authenticode Signing
Add these repository secrets:
- `WINDOWS_CERT_P12_B64`: Base64-encoded EV/OV code-signing `.pfx`/`.p12`.
- `WINDOWS_CERT_PASSWORD`: Password protecting the certificate.

### iOS Provisioning
Unsigned `Sitara-vX.Y.Z-unsigned.ipa` is published for **AltStore / SideStore** (`https://muhib-karim.github.io/sitara/altstore.json`). Add an App Store / TestFlight distribution certificate and provisioning profile only if shipping via Apple's App Store.
