# SaifSpace engine: provenance, stripping, dependencies

## Vendored source

- `Bcore/`, `black-reflection/`, `compiler/` vendored from
  ALEX5402/NewBlackbox at pinned commit
  `89b59836c66f173756a4ae258cf379a957649820` (Apache-2.0).
  The upstream sample `:app` UI was not taken.
- Split-APK support from MaxCloner commit
  `c8a7b2081ce037659b7ed6607a92b9188724234`: the 4 engine files
  (BEnvironment, CopyExecutor, PackageManagerCompat, BActivityThread)
  applied cleanly with `git apply`. The AntiDetection.cpp line from that
  commit was not taken (file deleted, see below).
- SaifSpace extension: `InstallOption.splitFiles` +
  `BlackBoxCore.installPackageAsUser(File, List<File>, int)` so bundle
  import (XAPK/APKM/APKS/ZIP) passes an explicit split list into the
  same copy/extract/dex-path machinery.

## Stripped (per engine audit, all verified by grep)

- Log exfiltration: `LogSender`, `BlackBoxCore.sendLogs` +
  `LogSendListener` + device-info builder, `ClientConfiguration.
  getLogSenderChatId` (hardcoded upstream chat id), SimpleCrashFix
  upload calls. No replacement telemetry; no network endpoint remains
  in Bcore.
- Fake location: `ILocationManagerProxy`, `BLocationManager`,
  `BLocationManagerService`, location entities/AIDL, service
  registration, fake-cell branches in ITelephonyManagerProxy.
  Clones use the real location service (pass-through).
- Device-identifier spoofing: `AndroidIdProxy`, `DeviceIdProxy`,
  `IDeviceIdentifiersPolicyProxy`, `IPhoneSubInfoProxy` deleted;
  telephony ID methods returning md5(host package) removed.
  Pass-through only.
- Anti-detection: native `AntiDetection.cpp`, `VirtualSpoof.cpp`,
  `VMClassLoaderHook` + `hideXposed` (Java + JNI), `AntiVirtualDetectProxy`,
  anti-detect ContentProvider skipping, `StackTraceFilter`.
- Root hiding: `isHideRoot`, IOCore su-path rules, su-package hiding.
- FLAG_SECURE disabling: config + window-session flag stripping.
- VPN mode: `ProxyVpnService`, `VpnCommonProxy`, `IVpnManagerProxy`,
  VPN start path, manifest service + BIND_VPN_SERVICE permission.
- Prebuilt jars: upstream `assets/empty.jar` and `assets/junit.jar`
  deleted. JUnit support removed. `empty.jar` is generated in CI from
  `tools/emptydex/Empty.java` with d8. Dobby remains a prebuilt static
  library (`libdobby.a`, arm64 only; armeabi-v7a copy deleted) because
  its source is not in the upstream repo - recorded as a known risk.
- Manifest: 323 permission declarations -> 221 unique after dedupe and
  pruning signature-level/never-granted (INSTALL_PACKAGES,
  DELETE_PACKAGES, READ_LOGS, INTERACT_ACROSS_USERS, ...), SMS
  send/write/broadcast, call-log write, account-management and OEM
  svoice/scloud sets. Compatibility cost: clones needing those exact
  permissions will fail those features; core social/messaging/game
  cloning is unaffected. `usesCleartextTraffic=false`.
- Bcore dependencies pruned: material, appcompat, toml4j and the
  `libs/` fileTree removed (unused); LauncherTheme reparented to a
  framework theme. Kept: androidx.core 1.13.1 (NotificationCompat etc.),
  FreeReflection 3.2.2 via JitPack (hidden-API bypass, engine-critical).

## Host app choices (APK size)

- Kotlin + framework Views, no Compose, no Room: registry is
  SharedPreferences + JSON. Dependencies beyond the engine: Kotlin
  stdlib only. System font, WebP launcher icons (~37 KB total),
  arm64-v8a only, R8 minify + shrinkResources.
- No animation APIs anywhere; window animation style is null.
- No ads/analytics SDKs. The app itself makes no network calls
  (clones use the network as themselves).

## Build

GitHub Actions (`.github/workflows/build.yml`): JDK 21, SDK 35,
NDK 29.0.13846066, empty.jar generated, `:app:assembleRelease`,
apksigner/aapt verification (package, debuggable, certs), APK size +
SHA-256 in the log, artifact + `latest` release. Signing uses the
Tarique keystore from GitHub Secrets when present; otherwise the APK
is debug-signed and CI logs a loud warning - such a build is not a
release. Local Gradle compile is not possible in the development VM
(Java TCP sandbox), so first compile evidence comes from CI.
