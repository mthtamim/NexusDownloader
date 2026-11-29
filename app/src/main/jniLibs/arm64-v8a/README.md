# aria2c binary — NOT bundled yet

This directory must contain the aria2c binary renamed to `libaria2c.so`
before the aria2 engine can run on a phone.

## Why this name

Android 10+ (targetSdk 29+) forbids `execve()` on files in the app's
writable home directory (`files/` = `app_data_file` SELinux label).
Binaries packaged as `.so` files under `jniLibs/<abi>/` are installed into
`nativeLibraryDir` (`apk_data_file`), where execution is allowed
(Phase 1 report, Task B §5). `Aria2cClient` therefore runs
`<nativeLibraryDir>/libaria2c.so` — never a copy in `files/`.

## What to put here

- File: `libaria2c.so` (the official Android aarch64 build, renamed)
- Upstream: aria2 **1.37.0** (15 Nov 2023), GPLv2
- Source asset: `aria2-1.37.0-aarch64-linux-android-build1.zip` (2.5 MB)
  from the aria2 1.37.0 release
- Do NOT download a binary from the internet at runtime and execute it —
  that path is blocked by W^X and by policy. The binary must ship inside
  the APK.

## SHA-256 pin (fill in before the first push that includes the binary)

| File | SHA-256 | Verified on |
|---|---|---|
| `libaria2c.so` (aria2 1.37.0 aarch64) | _TODO: paste the official checksum after downloading_ | — |

Until this file exists, `Aria2cClient.isBinaryPresent()` returns false and
any download requested with the ARIA2 engine fails fast with a clear
error instead of crashing. The other engines (yt-dlp, native HTTP) do
not depend on this file.

## License note

aria2 is GPLv2 (GPL-2.0-or-later). Shipping this binary means the GPL
conditions apply to it: keep the licence notice in the app and keep the
corresponding source offer documented (see app README, Licences).
This is not legal advice.
