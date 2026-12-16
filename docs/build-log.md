# SaifSpace build log (replica-build, local only)

All screens built locally in Kotlin + framework Views (small APK).
Clean-room: every line written from recon/design specs; no original
code, assets or copy. Screenshots for replica-diff come after the
first CI build + device install (no local Gradle compile possible).

| screen | date | state | notes |
| --- | --- | --- | --- |
| Lock (PIN/biometric) | 2026-12-16 | done | PIN hash, biometric prompt |
| Home (spaces, clone grid, FAB) | 2026-12-16 | done | space chips, add/delete space, account rings |
| Clone long-press menu | 2026-12-16 | done | shortcut, secret hide, notifications, storage, stop, delete |
| Install Apps picker | 2026-12-16 | done | Installed/System tabs, HOT, A-Z, search |
| Install from file | 2026-12-16 | done | APK/XAPK/APKM/APKS/ZIP, zip-slip/size guards, split certificate check, fingerprint + mismatch warning |
| Settings | 2026-12-16 | done | Theme Dark/Light/Device, grid, PIN, biometric, secret zone, GMS, all-files, backup/restore config, update check |
| Secret zone | 2026-12-16 | done | PIN-gated hidden clones |
| About & Developer | 2026-12-16 | done | fully English; transparent logo; developer vector portrait tinted per theme; profile from saif.info.bd; FAQ; licence |
| Engine (vendored, stripped) | 2026-12-16 | partial | NewBlackbox stripped + split patch; needs first CI compile + device test |

Feature matrix: must 17 yes / 3 partial, should 3 yes / 3 partial,
could 3 yes, skip 7. Partials are built in source but await CI
compile and Redmi Note 10 Pro device verification (second account
online, clone notifications, current-Android compatibility,
non-debuggable signed release, in-app updater page, per-clone
notification enforcement).

Next: /replica-test locally (static checks), then push + CI build
only on Saif's word.

## Gap pass from reference screenshots S03-S13 (2026-12-16, local)
Home overflow menu (Files, Settings, Manage apps, Notifications,
Group by, Apps per row 2-6, Show hidden toggle, Restart engine =
stop all clones + honest toast, Share), Group by space/flat/app,
Manage apps (per-space cards, icon/label/package/storage+cache,
checkboxes, select all, bulk delete confirm), Notifications
(per-space master + per-clone toggles persisted), Private space PIN
keypad (dots, Clear/backspace, Cancel/Next, confirm twice, verify
current, remove), Auto-install Google Play services toggle,
Crash logs (local handler, viewer, share/clear, never auto-upload),
Permission management (status + system settings links), System app
settings, Developer website / Explore rows (no membership, ads,
points or fake rating), Picker Space Auto/Custom target, picker
overflow (Select multi-clone / Space / Import from file), About
device line (model, Android/API, ABI). Static test 21/21.

## Feature curation pass (2026-12-16, Saif: keep only what is needed)
Removed (unnecessary or duplicate for a clone app):
- Home overflow: Files (system picker, no clone function), Share
  (redundant; About/GitHub carry the link), Settings item (gear icon
  already on home), Restart engine (was only stop-all in disguise).
- Settings: Developer website + Explore more apps rows (About &
  Developer already links both), Security PIN dialog row (duplicate
  of Private space PIN keypad, same PIN), Grid columns row
  (duplicate of Apps per row). Storage dialog removed, superseded
  by Clone info + Clear cache/data.
Kept: clone, install-from-file with fingerprint, spaces, secret
zone/PIN/biometric, manage apps, notifications, group by, apps per
row, permission management, local crash logs, backup/restore,
updater check, GMS + auto-GMS, About & Developer.
Added (genuinely useful for dual-space use):
- Rename clone (custom label persisted in registry, shown in grid,
  manage, notifications, shortcut short+long label with space no.)
- Clone info dialog (package, space, source, installed version,
  storage/cache, created date, signature fingerprint + match state)
- Clear cache / clear data (confirm) from clone menu and Manage
  apps row tap; Manage apps storage summary header (total+cache)
- Update clone from installed app (re-install into same space,
  honest failure; data survival needs device proof -> partial)
- Stop all clones (home overflow)
- Keep clones online toggle: foreground service, low-priority
  notification, persisted pref, restarts on app open; honest OEM
  kill note in settings (device proof pending -> partial)
Skipped: per-clone icon change / clone export of account data
(engine has no safe API; account-data export also a privacy risk),
scheduled auto-stop (no clear user need, adds background surface).
Static test 21/21 after curation.

## Space-card menu pass (2026-12-16, screenshots S14-S15, local)
Space card ⋮ (and chip long-press, so flat/by-app grouping keeps it):
Install app in this space (picker targeted to that space, subtitle
"Space · <note or number>"), Space name/note (persisted per space,
shown on card, chip, picker subtitle/chooser, import confirm,
Manage apps and Notifications headers; empty restores "Space N";
carried in config backup/restore; cleared when the space is
deleted), Uninstall all apps in this space (destructive confirm
naming the space + clone count, deletes only that space's clones
via engine, registry updated, space itself and other spaces kept),
Delete this space (moved here from chip long-press, only when more
than one space). Curation kept intact.
Excluded on purpose: the original's "Reset Device" / Device profile
identifier randomize (Device ID, Android ID, Bluetooth/Wi-Fi MAC,
serial, build properties). That is device-identifier spoofing, which
was deliberately stripped from the vendored engine in the audit;
SaifSpace shows the real device read-only in About and does not
forge identifiers for clones. No menu entry added for it.
Static test 21/21; braces balanced, no duplicate functions, XML valid.

## English-only pass (2026-12-16, Saif's instruction, local)
Saif: app language is English only. All 237 t(en, bn) calls in
MainActivity became the English string; Language setting row,
Prefs.language/setLanguage/isBengali and the S string table removed;
keep-alive notification English only; config backup no longer writes
a language key and restore ignores it in old backups. About/developer
profile/vector/transparent logo untouched (the developer "Communication:
English and Bengali" fact from saif.info.bd stays — it describes the
developer, not the UI). Verified zero Bengali characters
(U+0980-U+09FF) in app/src/main/java and res.
