# XEUS MUSIC — V2 milestone

## Added to the project
- Media3 `MediaSessionService` foundation for playback beyond the activity lifecycle.
- Android foreground media-playback service declaration and permissions.
- Reusable Media3 video surface with native playback controls.
- LRC parser supporting multiple timestamps per line and active lyric-line lookup.
- Local playlist repository: create, rename, delete, add media and remove media.
- Device-backed Sound Lab helper for equalizer bands, bass boost and virtualizer.
- Existing AMOLED black + purple/cyan Liquid Glass UI and GitHub APK workflow retained.

## Integration / validation still required
The new components are implemented as reusable modules. The existing starter activity still needs to be switched from its activity-owned ExoPlayer to a `MediaController` connected to `PlaybackService`; until that wiring and physical-device testing are complete, background playback and system media controls are not verified.
The video surface, LRC parser, playlist repository and SoundLab helper must be connected to their corresponding screens in the next integration pass.
Before release, test Android 8–15/16 device behavior, notification permission, lock-screen controls, Bluetooth, audio focus, rotation, picture-in-picture, accessibility and signed release builds.

## Build
Open in Android Studio with JDK 17, sync Gradle and build `:app:assembleDebug`. GitHub Actions produces `XEUS-debug-apk`.
