# NEYA Phone

A virtual Android phone inside an app. Apps you import are installed and run **inside NEYA Phone** (BlackBox virtualization core, MIT/Apache licensed, vendored in `Bcore/`), not on your real phone.

- Boot animation, own home screen, status bar, Back/Home/Recent bar, wallpaper.
- **Import App (+)**: from installed apps or any `.apk` file.
- **Emulated root**: every app inside sees a working `su` (`/system/xbin/su`, `/system/bin/su`, `/sbin/su`). Your real phone is never rooted.
- Your real phone needs no root.

## Your logo and wallpaper
Upload into `app/src/main/res/drawable-nodpi/`: `neya_logo.png` (boot logo) and `wallpaper.jpg` (home wallpaper).

## APK
Each push to `main` builds the APK with GitHub Actions. Download it from the **Releases** page.

## Honest limits
Root is emulated: apps get a `su` that runs commands with the sandbox's permissions. Real uid 0 / real system partition access is impossible without rooting the real phone. Some apps (banking, games with anti-cheat, Google sign-in) may refuse to run in any virtual space.
