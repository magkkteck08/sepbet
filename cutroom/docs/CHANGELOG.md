# Changelog

## [0.1.0] - Phase 1
- Initialized 21-module Android project for Cutroom (`com.cutroom.studio`), API 36, Hilt, Compose, Room, Media3, and documentation.

## [0.2.0] - Phase 2
- Implemented dark charcoal Cutroom design system and lightweight custom vector icon set in `:core:design`.
- Built 5-tab navigation shell (Home, Record, Studio, Projects, Settings) with real device storage readout and 7-track Studio workspace UI.

## [0.3.0] - Phase 3
- Built native Android MediaProjection ScreenRecordService with Android 14-16 foregroundServiceType="mediaProjection" compliance.
- Added live Pause/Resume/Stop notification actions, draggable floating overlay controls, MediaStore MP4 output to Movies/Cutroom, and unit tests.

## [0.4.0] - Phase 4
- Added non-destructive SAF video import and MediaMetadataHelper in `:core:media`.
- Mounted live Media3 ExoPlayer inside Studio preview canvas with custom scrubber, play/pause, timecode, and multi-clip V1 timeline.

## [0.5.0] - Phase 5
- Built non-destructive TimelineEditorEngine (Trim Start/End, Split at Playhead, Duplicate, Delete, Reorder) and TimelineHistory (Undo/Redo) in `:core:media`.
- Connected Media3 ClippingConfiguration in StudioScreen so all trims and splits play back immediately.

## [0.6.0] - Phase 6
- Added ImageOverlayItem, PipVideoOverlayItem, and OverlayEngine in `:core:media`.
- Wired live image/logo overlays (position, scale, duration, fade, subtle zoom) and synced V2 PiP video playback in StudioScreen.

## [0.7.0] - Phase 7
- Built Colour Studio in `:core:rendering` with 12 manual controls, 10 editable presets, and Media3 GPU Effect builder.
- Wired live preset chips, manual adjustment sliders, and real-time ExoPlayer GPU grading in StudioScreen.

## [0.8.0] - Phase 8
- Built Audio Studio in `:core:media` (AudioMixState, AudioMixEngine with auto-ducking, and VoiceoverRecorder).
- Wired live A1 Original, A2 Music (SAF import), and A3 Voiceover (in-studio recording) playback and mixing in StudioScreen.
