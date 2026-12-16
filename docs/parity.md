## Parity: 89.3 / 100

features 89.3  (28 counted, must-haves 14 of 17 done)

Not shippable yet: 3 must-have features are not done.

## By area, weakest first
- compat                        50.0  (1 features)
- release                       50.0  (2 features)
- settings                      85.7  (4 features)
- core                          93.5  (17 features)
- privacy                      100.0  (2 features)
- ui                           100.0  (2 features)

## Missing, in build order
- [must] core: Clone notifications delivered independently, partial  (F07 incl battery-whitelist guidance; built in source, device/CI verification pending)
- [must] core: Second account stays logged in and online simultaneously, partial  (Data of both accounts never mixes; built in source, device/CI verification pending)
- [must] release: Non-debuggable signed release APK, partial  (debuggable=false explicit, R8, Tarique keystore via GitHub Secrets, verified on shipped APK; built in source, device/CI verification pending)
- [should] compat: Works on current Android versions, partial  (Route A inherits system support; Route B needs per-release patches; built in source, device/CI verification pending)
- [should] release: In-app updater from own release channel, partial  (Sideload distribution, no Play; built in source, device/CI verification pending)
- [should] settings: Per-clone notification on/off, partial  (S11; built in source, device/CI verification pending)

## Left out on purpose (not scored)
- VIP subscription for premium features: SaifSpace has no VIP tier: every premium feature is free for everyone (Saif 2026-12-16)
- Original virtualization engine and compatibility patches: Their proprietary moat; clean-room only
- Their brand name icon and store listing: Rebuild under Saif own brand
- Their VIP payment base and ad network accounts: Not transferable
- Device profile identifier randomize (Device ID Android ID MAC serial build props): Deliberately excluded: identifier spoofing stripped from engine; SaifSpace reports the real device honestly

## Yours, not in the original (not scored)
- Backup / export clone list (not account data)
- Repackaging third-party APKs with new package and signature
- Bypassing REQUIRE_SECURE_ENV banking or Play Integrity checks
- Stealth hiding from device owner or MDM
- Completely ad-free with no ad SDKs
- Open source Apache-2.0 with attribution notices
- All premium features free with no paywall or gates
- Rename a clone with a custom label
- Update a clone from the installed app
- Storage summary across all clones
- Keep clones online foreground service

## Layout diff
Not run yet: clone screenshots need a built APK on Saif's Redmi Note
10 Pro (Android 17). Reference screens S03-S15 saved from Saif's own
screenshots 2026-12-16; clone screens will be captured at the same
viewport after first CI build + install, then imgdiff.py.

## Behaviour diff (honest)
- Ads/VIP/Get points in original; SaifSpace none, all premium free — keep
- Install from file: SaifSpace adds signature fingerprint + mismatch
  warning — keep (better)
- Reset Device identifier spoofing in original; deliberately excluded
  in SaifSpace — keep excluded
- Extra in SaifSpace: rename clone, clone info, clear cache/data,
  update clone, stop all, keep-clones-online, space notes, config
  backup/restore, local crash logs, permission management

## Verdict
Not shippable yet: partial must-haves await CI compile + Android 17
device verification, not missing code. Next: push + CI on Saif's word,
signing secrets, device test matrix, clone screenshots for layout diff.
