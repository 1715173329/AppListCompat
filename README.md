# AppListCompat

An Xposed module that restores app lists on Android 17 for two apps
that use older Android package APIs.

- App Ops 9.0.7 (1708)
- Storage Isolation 8.8.1 (36842)

For more comprehensive App Ops fixes, we recommend
[FixAppOps](https://github.com/david082321/FixAppOps). It also restores
the ability to switch between users and work profiles on Android 17.

## Setup

1. Enable AppListCompat in a framework supporting libxposed API 101 or 102.
2. Select the supported apps you use. Leave System Framework unchecked.
3. For Storage Isolation, open AppListCompat's settings in your Xposed
   manager and tap **Allow** to grant read access to package names.
   Storage Isolation still needs its server.
4. Restart the selected apps.

AppListCompat has no launcher icon. Use the module manager to change settings.

For Storage Isolation, AppListCompat tries Sui, then root, then the
standard Android package API. Without Sui or root, the list is limited
to apps visible to the primary user. App Ops uses its own permissions.

## Build

Use JDK 25, Bash and zip. Place Android SDK 36's `android.jar`, Build Tools
36's `aapt2`, `d8.jar` and `apksigner.jar` in `build/tools/`.

```sh
./scripts/fetch-deps.sh
./scripts/test.sh
./scripts/build.sh
```

Debug and preview builds use `build/AppListCompat-v<version>-<commit>.apk`.
Release builds use `build/AppListCompat-v<version>.apk`.
For release signing, see `./scripts/signing.sh --help`.

## License

[GPL-3.0-or-later](LICENSE)
