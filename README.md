# SaifSpace

<p align="center"><img src="logo.png" width="180" alt="SaifSpace logo"></p>

Run multiple accounts of the same Android app on one phone - every premium
feature free, no ads, open source.

- Package: `bd.info.saif.space`
- Developer: Saif Al-Islam Tarique
- Licence: Apache License 2.0 (see `LICENSE` and `NOTICE`)

## What it does

- Clone installed apps into isolated spaces; several accounts of one app
  stay logged in at the same time, without root.
- Multiple spaces, each with its own set of clones.
- Install any app package from a file inside a space - APK, XAPK, APKM,
  APKS or ZIP - including a package whose signature differs from the
  copy installed on the system, without uninstalling the system copy.
  SaifSpace shows the package signature fingerprint and warns when it
  differs from the system copy.
- Secret zone and PIN/biometric lock, per-clone notification and storage
  management, home-screen shortcuts, custom layout and themes,
  English-only interface.
- Completely ad-free. No analytics, no tracking, no account, no backend:
  clone data never leaves the phone.

## Honest limits

SaifSpace uses an app-virtualization engine. Apps that verify device or
app integrity (banking, payments, Play Integrity, REQUIRE_SECURE_ENV)
may detect the virtual environment and refuse to run. Google sign-in
inside a clone can fail even with Google services installed in the space.
Compatibility varies by Android version, device maker and target app.

## Status

Source built locally: host app, vendored and stripped engine, CI
workflow. First CI compile and on-device testing are pending - see
`docs/build-status.md` for exactly what is verified and what is not.
Release builds are non-debuggable and signed with the developer's
permanent key; distribution is by direct APK download (the
virtualization engine requires an older target SDK, so Google Play
distribution is not possible).

## Credits

Virtualization engine based on the BlackBox family (Apache-2.0),
including NewBlackbox and split-APK support work - see `NOTICE` for
full attribution.
