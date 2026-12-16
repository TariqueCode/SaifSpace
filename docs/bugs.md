# SaifSpace bugs (replica-test, 2026-12-16)

No reproduced bugs from the local static suite (21/21 passed).
Three initial test failures were test-script false positives
("no analytics" copy, android.R.drawable, env-var names) — fixed in
tools/static_test.py, not app bugs.

## To check (device/CI, not yet reproduced)
- First CI compile of stripped engine tree (reflection/AIDL refs)
- R8 minified release clone launch
- WhatsApp/Telegram/Facebook/Instagram/Messenger clone behaviour
- Clone notifications + OEM battery killing on Redmi Note 10 Pro
- Different-signature file install beside system copy
- GMS install and Google sign-in inside clone
- Dobby prebuilt arm64 static lib (documented engine risk)
- Signing secrets absent in new repo -> debug-signed fallback APK
