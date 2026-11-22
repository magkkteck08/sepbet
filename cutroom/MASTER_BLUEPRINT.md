# CUTROOM — Master Product & Engineering Blueprint (V1.0)

- **Product:** Cutroom
- **Project Directory:** `cutroom`
- **Android Package:** `com.cutroom.studio`
- **Platform:** Native Android (Kotlin + Jetpack Compose)
- **SDK Targets:** `minSdk = 26`, `compileSdk = 36`, `targetSdk = 36`
- **Subscription:** ₦4,000/month (Paid-only, zero free tier, zero watermarks, zero artificial feature locks)
- **Processing:** Primarily on-device (offline-first)
- **Positioning:** Lightweight professional screen recording and video editing for Android.

---

## 1. PRODUCT VISION

Cutroom is a commercial Android application for recording screens and camera video, importing media, editing multi-track timelines, integrating images and audio, applying real colour grading, and exporting polished videos on-device.

**Primary Audience:** Software developers, SaaS founders, content creators, digital marketers, business owners, social media managers, product reviewers, educators, and trainers.

**Primary Workflow:** `Record -> Edit -> Polish -> Export` inside one lightweight application.

---

## 2. APPLICATION STRUCTURE

Five primary bottom-navigation sections:

| Section | Purpose |
|---|---|
| **Home** | Recent projects and quick actions |
| **Record** | Screen and camera recording |
| **Studio** | Multi-track video editing workspace |
| **Projects** | Saved and ongoing local projects |
| **Settings** | Export defaults, storage, subscription, and preferences |

**Home Screen Requirements:** Cutroom branding, New Project button, Start Screen Recording, Record Camera Video, Import Media, Recent Projects, Available Device Storage, and Subscription Status. No social feeds, algorithmic recommendations, or advertisements.

---

## 3. SCREEN RECORDING ENGINE

Built natively on Android `MediaProjection` API.

- **Controls:** Start, pause, resume, stop, live timer, floating overlay controls, and notification-based controls.
- **Quality Options (capability-gated per device):**
  - **Resolution:** 720p, 1080p, 1440p, 4K (where supported)
  - **Frame Rate:** 24, 30, 60fps
  - **Orientation:** Portrait, landscape
  - **Audio:** Internal (API 29+ via `AudioPlaybackCapture`), microphone, or both where supported
  - **Container / Codecs:** MP4 — H.264, HEVC (where hardware-supported)
- **Mandatory Android 14-16 Compliance & Reliability:**
  - Declare `FOREGROUND_SERVICE_MEDIA_PROJECTION` with `foregroundServiceType="mediaProjection"`.
  - Request fresh `MediaProjection` consent per session (never reuse projection tokens).
  - Implement `MediaProjection.Callback.onStop()` to flush and close `MediaMuxer` cleanly on screen lock, system stop-chip tap, incoming calls, or app termination so MP4 files do not corrupt.
  - Probe `MediaCodecList` before starting and gracefully fall back if a device does not support the requested resolution/framerate/codec.
  - Display clear persistent recording indicators. Never falsely promise universal simultaneous internal + mic capture across apps that block `ALLOW_CAPTURE_BY_ALL`.

---

## 4. VIDEO EDITING ENGINE

Multi-track, non-destructive timeline supporting mixed media in a single project.

- **Timeline Actions:** Import multiple video clips, drag/rearrange, trim heads/tails, split, delete sections, duplicate, merge, pinch-zoom timeline, and real-time preview.
- **Supported Tracks:**
  1. `Video Track 1` — Main video
  2. `Video Track 2` — Secondary video & PiP overlays
  3. `Image Track` — Still images & logos
  4. `Text Track` — Titles & captions
  5. `Audio Track 1` — Original video audio
  6. `Audio Track 2` — Background music
  7. `Audio Track 3` — Voiceovers & sound effects
- **Image Integration:** Insert between clips or overlay above video; control duration, scale, position, logo overlays, fade transitions, and subtle zoom animations. Support PNG, JPG, JPEG, and WebP.

---

## 5. COLOUR STUDIO

Real-time GPU-accelerated non-destructive colour adjustments (OpenGL ES / GLSL shaders integrated with Media3).

- **12 Manual Adjustments:** Brightness, Contrast, Saturation, Exposure, Temperature, Tint, Highlights, Shadows, Sharpness, Fade, Vignette.
- **10 Editable Presets:** Cinematic, Warm, Cool, Natural, Vibrant, Moody, Film, Black & White, Soft, Corporate. Applying a preset populates editable sliders so users can fine-tune or reset without touching source media.

---

## 6. AUDIO STUDIO

- **Capabilities:** Import device music (MP3, AAC, WAV, M4A subject to decoder support), multi-track audio layering, in-app voiceover recording, independent volume control, mute per track, trim, split, reposition, fade-in/fade-out, A/V sync preservation, and basic audio ducking.
- **Licensing Rule:** Users import their own audio. Never bundle or advertise copyrighted commercial music as royalty-free.

---

## 7. TEXT & BRANDING STUDIO

- **Text:** Titles, subtitles, descriptions; font family, size, colour, background fill, alignment, positioning, shadow, outline, and restrained animations.
- **Branding:** Import custom logos, watermark placement, opacity control, and fully editable opening/closing brand screens (e.g., Brand Title / Product Intro / URL call-to-action). No baked-in static template images.

---

## 8. PRODUCT SHOWCASE MODE

Dedicated guided editing workflow with 7 customizable templates:
1. Software Showcase
2. Website Demonstration
3. Mobile Application Walkthrough
4. Business Advertisement
5. Product Feature Announcement
6. Company Introduction
7. Tutorial and How-To

**Default Scene Structure (fully editable/removable/reorderable, zero forced branding):**
1. Opening title
2. Main product demonstration
3. Product screenshots
4. Feature highlights
5. Closing brand screen

---

## 9. TRANSITIONS & EFFECTS (LIGHTWEIGHT)

- **Transitions (6):** Fade, Cross dissolve, Slide, Zoom, Wipe, Simple push.
- **Effects (7):** Blur, Background blur, Vignette, Basic zoom, Slow motion, Fast motion, Freeze frame.
- Do not bloat APK size with large effect/filter packs.

---

## 10. EXPORT ENGINE

Built on **Jetpack Media3 Transformer** over native hardware `MediaCodec`, `MediaMuxer`, and GLSL shaders, running inside a `FOREGROUND_SERVICE_MEDIA_PROCESSING` service with clean `onTimeout()` / cancellation teardown.

- **Resolution:** 720p, 1080p, 1440p, 2160p (4K where hardware-supported; never upscale low-res footage and mislabel as true 4K).
- **Frame Rate:** 24, 30, 60fps.
- **Aspect Ratios:** `16:9`, `9:16`, `1:1`, `4:5`, `Original`.
- **Controls:** Quality/bitrate selector, H.264/HEVC codec selector, MP4 container, custom filename, live progress bar, cancel export, and error recovery.
- **Rules:** Zero watermarks, zero artificial restrictions, strict A/V sync, hardware encoding first with software fallback where needed.

---

## 11. PROJECT MANAGEMENT & NON-DESTRUCTIVE PERSISTENCE

- Local storage via Room + DataStore. Original source media is strictly read-only; all edits persist as timeline/instruction graphs.
- Features: Auto-save, crash/interruption recovery, rename, duplicate, delete, resume editing, thumbnails, and export history.

---

## 12. TECHNICAL ARCHITECTURE & PERFORMANCE

- **Stack:** Kotlin, Jetpack Compose, MVVM + Clean Architecture, Hilt, MediaProjection, Android Media3 + Transformer, MediaCodec/MediaMuxer, OpenGL ES shaders, Room, DataStore, WorkManager, Storage Access Framework, JUnit + Android Instrumentation.
- **Avoid heavy third-party video frameworks** (no bloated FFmpeg bundles unless a specific isolated gap proves unsolvable natively).
- **Performance Rules:** No idle background services, no automatic cloud uploads, progressive thumbnail loading, proxy previews for heavy footage, chunked media handling, strict codec/surface release, memory monitoring, and thermal throttling awareness.

---

## 13. SECURITY, PRIVACY & SUBSCRIPTION

- **Privacy-First:** No mandatory account, local-first projects, minimal permissions, clear recording state indicators, zero hardcoded payment secrets in the APK.
- **Monetisation (Phase 13):** Cutroom Premium at **₦4,000/month** via Paystack + lightweight backend verification/webhooks. Support monthly billing, renewal tracking, failed-payment handling, cancellation, expiration, restore purchases, and signed time-limited offline entitlement caching so active offline edits are never interrupted.
- **Decoupling Rule:** Build and verify all recording, editing, colour, audio, and export features (Phases 1-12) independently of payment gating.

---

## 14. UI/UX DESIGN DIRECTION

- Dark charcoal UI (`#121214` / `#1A1A1E`), pure black editing canvas (`#000000`), restrained subtle accent colour, crisp typography, rounded controls, minimal clutter.
- **Studio Workspace Layout:** Top bar (Back, Project Name, Undo, Redo, Export) | Middle (Large Video Preview) | Bottom (Multi-track Timeline) | Lower Toolbar (Trim, Split, Audio, Text, Images, Colour, Transitions, Effects) with contextual tool trays that never crush the preview.

---

## 15. REPOSITORY STRUCTURE & DOCUMENTATION

```text
cutroom/
├── app/
├── core/
│   ├── common/
│   ├── database/
│   ├── media/
│   ├── recording/
│   ├── processing/
│   ├── rendering/
│   └── design/
├── feature/
│   ├── home/
│   ├── recorder/
│   ├── editor/
│   ├── timeline/
│   ├── colour/
│   ├── audio/
│   ├── text/
│   ├── showcase/
│   ├── projects/
│   ├── export/
│   └── subscription/
├── data/
├── domain/
├── docs/
│   ├── PRODUCT_REQUIREMENTS.md
│   ├── SYSTEM_ARCHITECTURE.md
│   ├── DATABASE_SCHEMA.md
│   ├── MEDIA_ENGINE.md
│   ├── RECORDING_ENGINE.md
│   ├── EDITING_ENGINE.md
│   ├── EXPORT_ENGINE.md
│   ├── SECURITY.md
│   ├── SUBSCRIPTION.md
│   ├── TESTING.md
│   ├── CHANGELOG.md
│   └── DEVELOPMENT_LOG.md
├── MASTER_BLUEPRINT.md
└── README.md
```

---

## 16. PHASED DELIVERY PLAN

Build strictly one phase at a time. Verify and test each phase before starting the next:

1. Project setup, multi-module architecture, Gradle version catalog, and documentation
2. UI foundation, dark charcoal theme, and 5-tab navigation shell
3. Screen recording engine (`MediaProjection`, floating controls, audio capture)
4. Media import (SAF) and Media3 playback preview
5. Multi-track timeline and core editing engine (trim, split, merge, reorder)
6. Image and video overlay composition
7. Colour Studio (OpenGL ES shaders: 12 manual controls + 10