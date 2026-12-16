# Architecture: SaifSpace (bd.info.saif.space)

Locked by Saif, 2026-12-16:
- Name: **SaifSpace** · Package: **bd.info.saif.space**
- **Every premium feature of the original, free for everyone** - no VIP
  tier, no paywall, no feature gates.
- **Ad-free** - no ad SDKs, no banners, no sponsored anything.
- **Open source** - Apache-2.0 (compatible with the BlackBox-family engine
  licence; attribution notices kept in repo and in-app About).
- **Non-debuggable release** - `android:debuggable="false"` explicit in the
  release manifest, R8 minify + shrinkResources, signed with Saif's
  permanent Tarique keystore via GitHub Secrets (never committed).
- Route B virtualization (many clones per app), clean-room UI/branding.
- Key feature: install any package from file (APK/XAPK/APKM/APKS/ZIP)
  inside a space, including a signature that differs from the
  system-installed copy, with fingerprint shown + mismatch warning.

## Premium feature set (all free in SaifSpace)

From the original's premium/VIP surface and category equivalents; every
item below ships ungated:
1. Unlimited clones of the same app (engine process pool permitting)
2. Multiple spaces (Space 1, 2, 3...), each with its own clone set
3. Install from file: APK / XAPK / APKM / APKS / ZIP, split bundles included
4. Different-signature / different-version package coexisting with system copy
5. Secret/privacy zone: hide clones behind lock
6. Security lock: PIN + biometric for the app and/or per space
7. Ad-free everything (the original sells this; ours has no ads at all)
8. Per-clone notification management (on/off, space-level defaults)
9. Per-clone storage management (size, clear cache, clear data)
10. Custom layout: grid density, icon size, space card arrangement, themes
    (light/dark/device), Bengali + English UI
11. Home-screen shortcuts per clone with space badge
12. Fast account switching, clone search, A-Z picker with HOT section
13. GMS support inside space (install Google services into a space where
    the engine supports it; honest failure where Google refuses)
14. Backup/restore of SaifSpace configuration and clone list (not other
    apps' account data), export/import settings
15. In-app updater from Saif's own release channel (sideload distribution)

Explicitly NOT built, premium or otherwise: device/SIM/location spoofing,
Xposed modules, anti-detection for banking/Play Integrity/REQUIRE_SECURE_ENV
apps, stealth hiding from device owner/MDM, signature spoofing that presents
a modified package as official.

## Stack (Android-native, local-only, no backend)

| layer | choice | why |
| --- | --- | --- |
| Language/UI | Kotlin + Jetpack Compose | Saif's app line; premium classic UI, themes fully recolor |
| Engine | Pinned NewBlackbox Bcore (Apache-2.0) + MaxCloner split-APK patch, audited, spoofing/Xposed stripped | Only viable Route B base; see route-b-research.md |
| Local DB | Room (SQLite) | Clone/space/settings registry; no server, no account |
| Min/target SDK | minSdk 26, targetSdk 28 (engine requirement), compileSdk 35 | Sideload/own-site distribution; Play-ineligible, accepted |
| ABI | arm64-v8a primary release; armeabi-v7a separate APK later if needed | Modern phones first |
| Build | GitHub Actions, JDK 21, NDK 29.0.13846066 pinned, Gradle wrapper | Same pipeline as SaifTube/SaifCulus; isolated build of third-party engine code |
| Signing | Tarique keystore from encrypted GitHub Secrets | Permanent identity, in-place updates |
| Licence | Apache-2.0 + NOTICE attributions | Open source as ordered |

No backend, no API, no analytics, no ads SDK, no crash-reporting phone-home.
The only network use is the optional in-app update check against Saif's own
release URL, user-triggered or clearly disclosed.

## Data model (Room)

```
Space      id, name, sort_order, lock_type (none|pin|biometric),
           pin_hash (nullable), hidden (bool), created_at, updated_at
Clone      id, space_id FK -> Space (cascade), virtual_user_id,
           package_name, label, version_name, version_code,
           source (installed_app | file_import),
           signature_sha256, signature_matches_system (bool|null),
           split_count, data_size_bytes, notifications_enabled,
           shortcut_created, sort_order, status (ready|broken|updating),
           created_at, last_launched_at
Settings   singleton: language (bn|en|device), theme, grid_columns,
           icon_size, notification_master, lock_type, pin_hash,
           battery_whitelist_ack, update_check_enabled
ImportJob  id, file_name, format (apk|xapk|apkm|apks|zip), package_name,
           state (parsing|installing|done|failed), error, created_at
```

Indexes: Clone(space_id, sort_order), Clone(package_name),
unique Clone(space_id, package_name, virtual_user_id).
Engine owns actual clone data directories; Room is the registry/UI truth
and must reconcile with engine state on startup (orphan cleanup both ways).

## Engine interface (our code wraps Bcore; UI never calls Bcore directly)

```
Engine.init(context)
Engine.listInstalledApps(): List<InstalledApp>      // picker, HOT + A-Z
Engine.cloneInstalledApp(pkg, space): Result<Clone>
Engine.installFromFile(uri, space): Flow<ImportProgress>  // bundle parse + splits
Engine.launch(clone)
Engine.deleteClone(clone)                            // data destroyed, warn first
Engine.cloneDataSize(clone) / clearCache / clearData
Engine.installGms(space) / gmsState(space)
Engine.signatureInfo(pkgOrFile): fingerprint + matchesSystem
```

## Build order (vertical slice first)

1. **Spike slice:** engine audit -> Bcore AAR in CI -> minimal host
   (space card grid + add picker + install-from-file) -> test on Saif's
   phone: WhatsApp/Telegram/Facebook/Instagram/Messenger clone, second
   clone of same app, different-signature file install, notifications,
   reboot persistence, delete safety.
2. **Must-haves:** spaces, unlimited clones, shortcuts, search, per-clone
   notifications/storage, signature warning UI, BN/EN, themes.
3. **Premium set:** secret zone, PIN/biometric lock, custom layout,
   backup/restore config, GMS manager, in-app updater, About/licences.
4. **Hardening:** OEM battery guidance, broken-clone repair flow,
   original-app update handling, accessibility, release signing +
   non-debuggable verification (aapt/apksigner check on the shipped APK).

## Risks that bite

- Engine compatibility per Android release and per target app (permanent).
- GMS/Google sign-in inside clones unreliable; phone-number-login apps core.
- Broad host permissions (300+ in engine manifest) - trim to what clones
  plausibly need, explain in-app, Play Protect warnings possible.
- Host can observe clone data by design: no analytics/ads, open source so
  anyone can verify, plain-language privacy note in-app.
- Split-bundle formats vary (XAPK/APKM/APKS/ZIP layouts): parser must
  validate package/signature consistency across splits before install.

## Design rules (locked with the logo, 2026-12-16)

Logo supplied by Saif as a transparent PNG, byte-for-byte (`logo.png`), never recolored and NEVER given a background anywhere (app, launcher, README).
Color language and tokens in `docs/brand.md`: black/deep-navy surfaces,
cyan-to-magenta signature gradient, cyan ring = original account,
magenta ring = clone. **No animations anywhere** - instant state
changes only. **Keep final APK size small** - WebP assets, minimal
dependencies, R8 + shrinkResources, arm64 primary; APK size reported
with every release. Test device: Saif's Redmi Note 10 Pro
(Android version to confirm).

## Operations per flow (no server API - engine interface is the API)

| operation | does | who | input | output | flow |
| --- | --- | --- | --- | --- | --- |
| Engine.init | start virtual environment, reconcile registry | app start | context | ready / error | all |
| listInstalledApps | picker data, HOT + A-Z, system tab | user | - | app list | F01 |
| cloneInstalledApp | clone installed app into a space (all splits) | user | package, space | Clone / failure reason | F01 |
| installFromFile | parse APK/XAPK/APKM/APKS/ZIP, verify split certificates, install into space | user | file uri, space | progress, Clone / error | F01 key feature |
| signatureInfo | fingerprint + matches-system check | user | package or file | SHA-256, bool | F01 warning |
| launch | open clone account | user | clone | target app | F02 |
| switchAccount | fast switch original <-> clone | user | clone | target app | F03 |
| createShortcut | home-screen shortcut with space badge | user | clone | shortcut | F04 |
| deleteClone | destroy clone + data, original untouched | user, confirm | clone | done | F05 |
| setSpaceLock / unlock | PIN/biometric gate, secret zone | user | space, secret | locked/unlocked | F06 |
| setCloneNotifications | per-clone notification toggle | user | clone, bool | done | F07 |
| cloneStorage / clearCache / clearData | storage management | user | clone | bytes / done | settings |
| installGms / gmsState | Google services inside a space | user | space | state | premium |
| backupConfig / restoreConfig | export/import spaces+clone list+settings | user | file uri | done / error | premium |
| checkUpdate | own release channel update check | user | - | version info | release |

Webhooks: none. Background jobs: startup registry reconciliation,
clone data-size refresh (on settings open, not periodic polling),
optional user-triggered update check. No analytics, no ads, no
crash-reporting upload - ever.

## Parts that bite (architect checklist)

- Idempotency: installing the same package into the same space twice
  must reuse or clearly replace, never duplicate registry rows
  (unique constraint in schema.sql).
- Races: clone launch while import/delete is running - serialize
  engine operations per clone.
- Reconciliation: engine state vs Room registry after crash, original
  app update/uninstall, or SaifSpace update - orphan cleanup both ways.
- Bundle parsing: zip-slip, oversized entries, mixed certificates
  across splits, missing base APK - reject with a clear reason.
- Permissions: host holds broad permissions for clones; request at
  point of use with rationale, never all upfront.
- Data deletion: delete clone and delete space must destroy engine
  data, not just registry rows; confirm dialog says so plainly.
- Backup: config backup must never include other apps' account data
  or PIN hashes in plain form.
