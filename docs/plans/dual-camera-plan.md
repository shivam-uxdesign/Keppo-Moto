# Dual camera and the wide lens (0.5×)

Two optional features, discussed with the rider on 13 Dec 2026. Nothing beyond step 0 is decided:
the plan is reviewed again once the camera check's result is in.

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

## Open, decided after step 0
- The build plan (steps 1–4 as discussed: wide lens, dual recording, layouts, everywhere), adjusted
  to what the phone allows.
- Pop-up mode default (back full screen?), the HUD layout button while moving, and whether "Both
  cameras" stays on or is chosen per ride.
