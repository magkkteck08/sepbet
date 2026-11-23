# Development Log

## Phase 1
- Scaffolded repository, Gradle 8.11.1 + AGP 8.9.1 + Kotlin 2.0.21 + Media3 1.5.1, baseline dark charcoal Compose shell, and smoke test.

## Phase 2
- Enabled Jetpack Compose across `:feature:home`, `:feature:recorder`, `:feature:editor`, and `:feature:projects` using zero new external dependencies.
- Verified navigation routes and Studio toolbar specs via unit tests and offline Gradle build.

## Phase 3
- Implemented ScreenRecordService, RecordingConfig, RecordingStateManager, and DeviceRecordingCapabilities in `:core:recording`.
- Wired RecorderScreen runtime permissions, MediaProjection consent launcher, and live recording controls.

## Phase 4
- Connected `:feature:editor` to `:core:media` (Media3 ExoPlayer + PlayerView) with strict DisposableEffect lifecycle release.
- Added TimecodeFormatter unit tests and verified offline debug build.

## Phase 5
- Implemented TimelineClip, TimelineEditorEngine, and TimelineHistory with unit tests.
- Wired Studio Trim/Split tool trays and top-bar Undo/Redo buttons.

## Phase 6
- Implemented native BitmapFactory image overlays and secondary ExoPlayer V2 PiP composition in `:feature:editor`.
- Added OverlayEngineTest unit tests and verified offline debug build.

## Phase 7
- Implemented ColourGradeState, ColourPresets, and ColourEffectBuilder (Contrast, HslAdjustment, RgbAdjustment) with unit tests.
- Connected live ColourStudioTray and Vignette/Fade preview overlays in `:feature:editor`.

## Phase 8
- Implemented multi-track audio mixing (A1/A2/A3) with synced ExoPlayer instances, Mute, Volume sliders, and Voiceover auto-ducking.
- Added AudioMixEngineTest unit tests and verified offline debug build.
