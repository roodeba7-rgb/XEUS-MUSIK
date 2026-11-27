# XEUS MUSIC

Premium local music and video player concept with AMOLED black, electric cyan and purple Liquid Glass styling.

## V2 milestone package
Includes the existing app foundation plus:
- Media3 background-session service foundation
- Reusable video player surface
- LRC synchronized-lyrics parser
- Full local playlist repository operations
- Device audio-effects helper
- GitHub Actions debug APK workflow

## Build
Open in Android Studio using JDK 17 and run `:app:assembleDebug`, or push to GitHub and download the APK from the Actions artifact `XEUS-debug-apk`.

**Important:** V2 adds reusable modules, but the current starter Activity has not yet been migrated to a MediaController. Therefore background playback/system controls are not yet verified. See `V2_MILESTONE.md` for exact integration status.
