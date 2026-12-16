# SaifSpace test plan (replica-test, 2026-12-16)

Local static suite: tools/static_test.py — 21/21 passed 2026-12-16
(XML, package, debuggable=false, allowBackup=false, cleartext off,
transparent logo byte-for-byte, transparent launcher icons, developer
vector, no ad/analytics SDK, animation only portrait entrance,
Dark/Light/Device, About English only, backup excludes PIN, engine
strip greps, drawable refs, feature matrix, no secrets).
Contrast: tokens dark + light, 12/12 pairs AA or better.

Device cases (Redmi Note 10 Pro, after first CI build — not yet run):
- F01-H1 clone WhatsApp, sign in second account, both online
- F01-H2 clone Telegram/Facebook/Instagram/Messenger
- F01-H3 second clone of same app in Space 2
- F01-H4 install APK/XAPK/APKM/APKS/ZIP from file
- F01-E1 different-signature package beside system copy, warning shown
- F01-N1 corrupt bundle, mixed-certificate splits, zip-slip entry
- F02-H1 launch clone from grid and from home-screen shortcut
- F03-H1 fast switch original <-> clone
- F05-H1 delete clone, original untouched; delete space confirm
- F06-H1 secret zone hide/unhide behind PIN + biometric
- F07-H1 clone notifications independent; battery guidance
- E1 reboot persistence; E2 original app update; E3 long app names;
  E4 Dark/Light/Device recolor every screen; E5 BN/EN switch;
  E6 backup then restore config; E7 GMS install + Google sign-in attempt
