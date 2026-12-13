# Dual camera and the wide lens (0.5×)

Two optional features, discussed with the rider on 13 Dec 2026. Step 0 (the camera check) ran on
14 Dec; its results are below. Nothing beyond step 0 is built.

## Agreed so far
- **Both cameras:** optional, on/off. Recording is vertical (9:16).
- **Two layouts:** half and half (back on top, front on the bottom), or one full screen with the
  other as a pop-up. Switchable at will.
- **Separate streams:** each camera is saved as its own video, so the layout can be changed freely
  after recording.
- **Sound:** exactly as today.
- **Photos:** from both cameras.
- **Everywhere:** Moments, the HUD viewfinder, Moment viewer, Studio and Reels, sharing, Storyboard
  Shoot mode, Keppo Journal export.
- **Wide lens:** 0.5× / 0.6× on back and front, where the phone allows it.
- Test phone: Nothing Phone (2a).

## Step 0: camera check (built)
Test builds, Profile → Developer → "Camera check (test builds)". It runs in about 40 s and saves nothing.
- Reads every camera and lens the phone lists: facing, focal length, field of view, zoom range,
  stabilisation, biggest video size, and which camera pairs the phone says can run together.
- Lists what CameraX offers apps: each camera's zoom range and the pairs it can run together.
- Films through the same path Moments uses (camera → H.264 encoder), for real:
  - each camera alone at 1×, then at its lowest zoom: frame rate, and which lens actually answers
    (active lens id and focal length from the camera's own results)
  - both cameras together at 1080p, then 720p: size and frame rate for each, and whether the back
    camera can still zoom out while both run
- Heat at the start and end of the check.
- "Share the result" sends the report as text.

## Camera check results (Nothing Phone (2a), 14 Dec 2026, 1:38–2:01 AM, before Nothing OS 5)
- **Both cameras together: yes.** The phone and CameraX allow the back+front pair. Both ran
  together at 1440×1080 (4:3) and at **1920×1080 (16:9)**; running both cost neither camera any
  frame rate.
- **0.5×: no.** Apps see only camera 0 (back, main lens) and camera 1 (front); the lowest zoom is 1×
  on both, alone and together. The ultra-wide isn't offered to apps. **Dropped** for this phone.
- **Front frame rate:** left free it drops with light (16 fps in the dark, 20–23 with the room
  lights on); held at 30 (`CONTROL_AE_TARGET_FPS_RANGE` [30,30], offered by the phone) it holds 30.
  Two 5-second clips saved for the rider to compare.
- **Heat:** the phone reported thermal status SEVERE at every reading while idle, cool and not
  charging (headroom 0.82, battery 38 °C). Moments treats SEVERE as "film in low power", so **every
  13 Dec ride was filmed at 640×480** (4 of the last 10 rides); 5–9 Dec rides were 1440×1080 with
  no SEVERE readings.
- Today's Moments asks for 1080p without an aspect ratio, so it films **1440×1080 (4:3)**.

## Heat rule fix (proposed, before dual cam; waiting for the rider's OK)
Today (`MomentRecorder.watchThermal`): status ≥ SEVERE → low power (640×480); ≥ CRITICAL → video
paused. On the 2a the status sticks at SEVERE, so rides silently drop to 640×480.
- First: re-run the check after Nothing OS 5 installs. If SEVERE is gone, it was a stuck state, and
  the fix below is still worth it as a guard.
- Low power is decided from **thermal headroom** (`getThermalHeadroom`, forecast 10 s; ≥ 0.95 →
  low power, back below 0.85 → full quality) and **battery temperature** (≥ 45 °C → low power).
  Status only pauses video at CRITICAL. Where headroom isn't available, the status rule stays.
- Readings every 30 s while filming, logged with each change.
- The HUD says so when filming drops to low power ("hot · low quality"), so it's never silent.

## Front camera held at 30 fps (proposed, after the rider watches the two clips)
Moments' front camera asks for [30,30] when the phone offers it: smooth video, darker at night.
Also used for dual cam's front stream.

## Dual cam, updated by the check
- Both streams **1920×1080, 16:9**, each with its own encoder and buffer (not 4:3: full screen in
  pop-up mode keeps more detail).
- No 0.5× on the 2a.
- Layout controls: prototype at https://claude.ai/artifact/JxHND7QJtDr29AMs7RsMdv (half and half
  with a draggable line and per-half reframing; pop-up that snaps to corners, S/M/L; swap).

## Decided 14 Dec 2026
- Layout prototype approved.
- Front clips: both look fine → hold the front camera at 30 fps.
- Pop-up default: **back camera full screen**, front in the pop-up.
- HUD: **stays as it is today**; no layout button. With "Both cameras" on, both are recorded;
  off, recording is as today.
- "Both cameras", once on, stays on for every ride.

## Open
- The check again after Nothing OS 5.
- Switching "Both cameras" on/off during a ride (asked 14 Dec; proposal: allowed, takes effect at
  once unless a video is being filmed, then when it ends; the cameras restart, so ~1–2 s of
  buffer is lost at the switch).
