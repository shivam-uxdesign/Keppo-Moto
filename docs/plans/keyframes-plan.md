# Keyframes in the Reel editor

14 Dec 2026, on the rider's "identify where all keyframes are needed in the editor first".
A keyframe (a "point") sets a value at a time; between points the value eases from one to the next.

## Has points today

| Where | What moves | How it's set |
|---|---|---|
| Video on top (layer) | Position and size | ◆ in the transport bar (hold: clear); then drag or pinch it on the video |
| Clip, Cameras (both-camera clips) | Layout: half and half ↔ pop-up, line, reframing, pop-up corner and size, swap | ◆ in the Cameras card (built 14 Dec); a change at the playhead sets the point there; points as chips (tap: go to it, ✕: take it out) |
| Clip, Crop | Zoom and pan (`FrameKey`) | Only presets: Slow push-in, Punch-in. No point at the playhead by hand |
| Clip, Speed | Speed curve | Drawn curve points |
| Clip and sound items, Volume | Level line | Points on the line (eases per point) |
| Sound card lines | Voice and engine levels | Points on the line |

## Needed (not there yet)

1. **One way to add points everywhere.** Built (14 Dec): ◆ in the transport bar adds a point to whatever is selected (a layer: where it is; a clip with Cameras open: its layout; any other clip: its volume; a sound: its volume); hold ◆ to clear that item's points. Every point is a ◆ on its row: layers, layout points on the clip, clip and sound volume, the voice and engine lines. Tap one to go to it, hold it to take it out. The sound lines keep their graph card; only the add and the marks are shared.
2. **Text**: built 14 Dec. Position, size, turn and opacity over time (`ItemPoints`, `TextItem.keys`).
3. **Overlays and stickers** (speed, lean, emoji, arrow, circle, ride card): built 14 Dec. Position, size and turn over time (`StickerItem.keys`).

   How: select it, ◆ adds a point at the playhead (the first also marks its start). With points, dragging, pinching or twisting it on the video, the Transform card and (text) Opacity set the point at the playhead, adding one there if there's none. Between points it moves the short way round, shaped by the earlier point's ease (Transform card, "To the next", when on a point). Taken out down to one point, or cleared: it stays where that point was. Points are kept in ms from the item's start, so moving the item in time keeps them; trimming its end doesn't move them. Opacity with "track" on still sets every text's opacity, not points.
4. **Crop by hand**: zoom and pan points at the playhead (the data is there, `FrameKey`; only presets set it).
5. **Video on top**: opacity and turn (points hold only position and size).
6. **Adjust and filter over time**: e.g. lighter into a tunnel, a look fading in.

Not needed: captions (they follow the words), transitions (their own length), cutout (it follows the rider already).

## Cameras points (built)

- `ClipSegment.camsKeys`: `CamsKey(atMs, layout)`, `atMs` in ms into the clip's own recording, so speed changes, Split and Other part keep points where they were filmed. Split: both parts keep the points (each part plays its stretch).
- Between points every camera's box, reframing and corner rounding ease (slow out, slow in); a pop-up that becomes the full picture moves underneath (the bigger box is drawn under). Mode, swap, corner and size change by moving the boxes, never by a cut.
- Made video: `DualPlace` draws each camera where it is at each frame (whole 1080×1920 frames, laid on top of each other); one video per clip and set of points (`<clip>.dual-<tag>.mp4`). Preview: the cameras live, moving the same way, until it's made.
- Each point says how the cameras move on to the next: Ease in-out (default), Linear, Ease in, Ease out, Hold (stay, then cut). Saved with the point; part of the made video's tag.
- To check on the phone: the two cameras' timing in a move (the other camera's frame times are assumed to be the main clip's, as in the compositor).
