# Reel editor redesign: one tray, half cards, two views

Plan only, 3 Dec 2026. Nothing here is built yet. Sources: the owner's words (`user_words.txt`, and the 3 Dec feedback in the brief), the two Edits screen recordings (looked at frame by frame), the two screenshots of today's editor, and the code in `app/src/main/java/com/ridetrack/app/studio/`.

How to read the Edits references: **r1** is `edits-recording-1.mp4`, **r2** is `edits-recording-2.mp4`, and the time is minutes:seconds into that recording. The frames I looked at (1 per second for both recordings, 8 per second around every tap, card and view change, plus full-size stills) are in the session scratchpad folder `redesign-frames/`. Both recordings are silent, the phone draws no touch dots, and frame timing is approximate (±60 ms). So **I can't see haptics or exact finger positions**. Where I'm guessing, I say so.

---

## Changes after review (3 Dec)

Every point from `editor-redesign-review.md` was checked against the frames and the code before being changed here.

| ID | What I did |
|---|---|
| M1 | **Fixed.** The transport ✂ stays until phase 6, the same phase that adds Split to the flat clip row (§6). |
| M2 | **Fixed, differently from the suggested route.** Voice-over takes and the old music track are already saved in `ReelProject` (`p.takes`, `musicUri`), so there's **no save-format change**. They get `TimelinePick.Take(i)` and `TimelinePick.Music`, with rows of their own, in phase 3a *before* the Mixer goes. The "No engine sound" gap block shows a toast (§3.6, §6). |
| M3 | **Fixed, one home each.** Volume over time is only the Sound card's Voice & engine lines (owner question 4). Fades are only Sound › Fades (each sound at its own edges after N2). "Hide all" is gone from the caption row. Jump cuts live only in the clip's Pauses card (with Every clip); the Ask card only links to it. Freeze is gone from Add. Transition kinds are set only per cut. (§3.5, §3.6, §5) |
| M3 (fades) | **Disagreed with the suggested home** (refined by N2). The review wanted item fades kept and track fades retired. But takes and the old music track have no `AudioItem`, so item fades can't reach them. Track fades (`SoundShape`, Reel start/end) already cover every kind. So Sound › Fades is the one home, and old item fades are still read but have no editor. |
| M4 | **Fixed.** K cards keep the video at its edit-view size, move it up into the top bar's space, let the card cover its bottom, and pan it so the selected item stays above the card. K cards have no header row; Done is in the top bar (§3.4, §3.7). |
| M5 | **Fixed.** The frames agree with the review (r2 +9.0 s strip: the transport and filmstrip rise about 100 dp). The transport and filmstrip are now a shared element that moves with `p`; the playhead stays fixed horizontally (§1 P1, §3.3). |
| M6 | **Fixed.** Added a gesture table per state (§3.9), a direction-lock detector, and rules for captions, hold and Custom drawing. |
| M7 | **Fixed.** Replace opens Add › Clips as "Replace clip 3". The style's graphics suggestion becomes a Studio suggests item in Ask (decided, not left to the owner). "Style's colour" switch and "Every clip" in the clip's Adjust card. All are in §5. |
| M8 | **Fixed.** The range is in source time (`clipMs`, like `MaskTrack`) and clamped on every edit. `skipBehind` becomes a per-frame test in the export and in `ReelOverlay`. Cutout is greyed out on frozen and reversed clips. Reverse on a clip with a cutout hides the layer, with a toast and Undo (§3.6, §6). |
| M9 | **Fixed.** The tray's Adjust makes a **new** numbered block from the playhead to the end of the Reel (the whole Reel when the playhead is at 0), made on the first change. "Whole Reel" is a header action. An existing whole-Reel block shows as "Adjust 1" (§3.5.9). |
| S1 | **Checked frame by frame; mostly agreed.** (1) The P10 yellow lines are the text box's edges, not snap guides: at r2 1:37 they tilt −2° with the readout. Corrected. (2) With Adjust open the video doesn't shrink: the top bar hides and the video moves up into its space (r1 +2.0 s strip, 0.000 vs 0.875). Corrected. **Partial disagreement:** with Sound FX the top bar hides *and* the video does shrink (about 325 → 235 px tall, `fine/r1_sfx_open.png` 0.750 vs 1.000), so "the same happens" is true only of the top bar. (3) Delete is last in the Adjust row at r1 0:42 and fifth in the clip row at r1 1:17. Citation fixed. (4) The text card has no title or ✓ row (r2 1:01). Corrected. |
| S2 | **Fixed.** The top bar hides while any card is open. S and M cards get a 48 dp scrub bar above them. The "+" is dropped from the preview view on purpose (§3.1, §3.4). |
| S3 | **Fixed by cutting.** Split is for clips only. Copy (text), Duplicate (sound) and Hide (one sound) are dropped. Duplicate (text) is marked new in phase 6. ◆ is for video-on-top only. |
| S4 | **Fixed.** Phase 1 is now 1a (files moved, no logic change), 1b (`EditorPanel` state) and 1c (`EditorCard`), each with its own phone test. |
| S5 | **Fixed.** `ClipColor` is still read and rendered on old Reels; only its colour values stop being written (`look` stays, N4). No render change before phase 7. |
| S6 | **Fixed.** The cutout layer ships in two halves: phase 4 (row, select, eye, Delete, Edit) right after phase 3, and phase 7 (ranges, trimming). Phases are renumbered in build order. |
| S7 | **Fixed.** The eye acts on the whole row; Hide acts on one item and shows a slashed eye on its block. Row order is draw order above the clips; the Cutout row sits directly above the clips, and "behind" texts carry a person icon. |
| S8 | **Fixed.** Ask opens at M height with the field at the bottom; the keyboard comes up only when the field is tapped. |
| S9 | **Fixed.** Speech blocks on the selected clip, amber jump-cut marks and section labels all stay. |
| S10 | **Fixed.** Tray items are 56 dp. Delete is pinned at the right end of every selected row. Trim handles' touch area sits outside the block. Markers get a 48 dp touch area. K cards close with a swipe down on the tab row. |
| S11 | **Fixed.** Clips shrink to equal squares while dragging. A group moves only when its clips are next to each other. |
| S12 | **Fixed.** Live, Details and Title & stats are Reel-wide settings that live only in the Overlays card, with a status line in its header. They're not blocks. |
| Minor | **All taken:** ✕ is the only close icon; "Apply to track" becomes "Same for every text"; Keep (dismiss) on suggestions; old redline tags stay visible and deletable; level points on rows; sound rows fold; the keyboard height is remembered; search is a card with Back to close; the trip to All styles keeps history; row colours; TalkBack in every phase; a haptics fallback. |
| N1 | **Fixed: the Pauses card is built in phase 3b**, with "Every clip" (the whole-Reel list with Play / Keep / Cut and Cut all, today's `TimelineEditor.kt:2257-2290`). Until phase 6 it's opened from the Ask links and from the old clip tree's Trim leaf. The Reel-wide jump cuts never disappear between phases. |
| N2 | **Fixed.** Sound › Fades now fades **each sound at its own start and end**: a song from 0:08, a take, a detached sound. Fade in, fade out and shape, for every sound on the ticked tracks, or for the one selected. Clip sound and engine span the Reel, so their edges are the Reel's. Takes and the old music track gain optional fade fields, and old Reels play as before. Still one place to set any fade. |
| N3 | **Fixed.** Open questions 4 and 5 are marked "confirm before phase 3b", and phase 3b waits on both. |
| N4 | **Fixed.** Only the colour values (`ClipColor` preset and its grade) stop being written. `ClipColor.look` stays, because it's the "Style's colour" switch. |
| N5 | **Fixed, one rule:** a K-card video is **the larger of its edit-view size and 60% of the screen width**. That's 247 dp wide on 411 × 891 and 216 dp on 360 × 640, and every number in §3.4, §3.7 and phase 1c agrees. |
| N minor | Taken: the clip's Adjust card says "For the whole Reel, use Adjust in the tray". Tapping a Live overlay on the video = play / pause (§3.9). |
| Open questions | Former Q5–Q8 and Q3 are now **decisions** (§7). Added: the volume line (Q4) and what tray Adjust makes (Q5). Not added: the takes save format, because it doesn't change; and where suggestions live, which I decided (Ask). |

---

## 1. What I saw in Edits

### 1.1 The screen, measured

Sizes are measured on the 576 × 1296 recording, then converted at roughly 0.71 dp per pixel, which assumes a phone about 411 dp wide. Treat them as proportions, not exact values.

| Part (edit view, nothing selected, r1 0:00) | Share of screen height | About |
|---|---|---|
| Top bar: ✕, "New project ▾", 🔍, FHD, **Next ›** (white pill) | 5% | 40 dp tall |
| Preview, rounded corners, a small **⌄** at its bottom edge | 51% | 470 dp |
| Transport row: ▶, one icon, time "00:00 / 00:26", ↶ ↷ | 4% | 36 dp |
| Timeline: one row per track, eye or speaker on the left, playhead fixed in the middle, "+" at the end of the clips | 26% | 240 dp |
| Tool tray: icon + label, about 8½ visible, scrolls sideways | 5% | 48 dp wide each |

The dark background has no borders, no hint text and no second row. Most of the screen is the video.

### 1.2 Principles, each tied to frames

**P1. Two views of the same thing, joined by the filmstrip.** r2 starts in a *preview view* (r2 0:00–0:08). The video fills the full width, almost to the bottom. Under it are "⌃ Edit", a transport row and **one** filmstrip row of the main clips with the playhead. There's no top bar and no tray. Going to the *edit view* (r2 0:09.9–0:10.4): the video shrinks into a rounded card, the top bar fades in, the tray rises from the bottom, the timeline gains its track icons and an "Add audio" row, and the transport row and filmstrip **slide up about 100 dp** as the tray rises beneath them. Preview: transport at y≈528 of 645, filmstrip at y≈595. Edit: about 405 and 519 (`fine/r2_preview_to_edit_b.png`, 0.875 → 1.125). Going back (r2 0:10.5–0:11.0) is the reverse. **The playhead's horizontal position and the filmstrip's content never change.** That's the anchor, and it's why the move feels like one screen changing shape instead of a new screen. *Seen. My first draft wrongly said the filmstrip doesn't move.*

**P2. The view change follows the finger and springs back.** At r2 0:08.6–0:09.5 the video starts to shrink (top bar half faded, tray half visible), then goes back to full size without finishing. Then at r2 0:09.9 it goes all the way. That's a drag that was released too early and snapped back. The full change takes about **300–400 ms** (r2 0:10.55 → 0:11.0). *Seen; the release threshold is a guess.*

**P3. One tray. A tool opens a card. The card covers the timeline and the tray, never the video.** Adjust (r1 0:02.6–0:02.9): a card rises from the bottom in about **250 ms**. It covers the timeline, the tray and the transport row. **The top bar hides, and the video moves up into its space at about the same size** (video y 62–390 at r1 0:00 → about 38–378 at +2.875 s, `fine/r1_adjust_open.png`). The card takes about **40%** of the screen (r1 0:05). Sound FX (r1 0:49.6–0:50.0) uses a taller card (about **48%**). The top bar hides here too. **This time the video does shrink** (about 325 → 235 px tall, `fine/r1_sfx_open.png` 0.750 vs 1.000), and the transport row plus a sliver of playhead stay visible above the card. So **the top bar always gives up its space, and the video shrinks only when the card is tall.** *Seen. My first draft said the video "shrinks a little" under Adjust, which is wrong.*

**P4. A card's top is always the same.** Drag handle; a header row (Adjust: "🔖 Save adjustment" left, **✓** right); a row of text tabs with an underline (Adjust · WB · HSL · Style · Wheels · Curves, r1 0:05–0:39); content that scrolls inside the card (r1 0:08 scrolls Brightness down to Blacks). Text uses **icon tabs** instead (r2 0:52–2:22), and **has no title or ✓ row at all**: the handle, then the tabs, then the field. Its Done is in the top bar (r2 1:01). No card I saw had a Cancel button. You close with ✓ or, for the Cutouts sheet, by dragging it down (r1 2:04.9–2:05.7). *Seen.*

**P5. Going deeper stays inside the card.** In Text › Background, tapping the chosen "Outline" tile again swaps the card's content for a sub-page: "‹ Accent ✓", an Outline width slider and Reset (r2 1:56 and 2:00–2:03). ‹ returns to the tiles. No second sheet or row appears. *Seen.*

**P6. Closing a card leaves the result on the timeline, already selected.** After ✓ on Adjust (r1 0:41.5–0:42), an orange **"Adjust 1"** block appears on its own new track above the text. It's selected with yellow handles, and the tray has switched to its tools. You see at once what you made and can act on it. *Seen.*

**P7. Selecting swaps the tray for the item's own flat row.** Tapping the clip (r1 1:17) is instant (within one 125 ms frame step). The preview gets a thin yellow outline, the clip gets a yellow frame with a grab handle and its length ("26.8s"), and the tray becomes **‹** followed by one flat, scrolling row: Split, Volume, Speed, Effects, Delete, Adjust, Filters, Cutout, Voice enhance, Crop, Transform, Mirror, Overlay, Mask, Opacity, Replace, Copy, Duplicate, Slip (r1 1:17–2:11). The selected Adjust block gets a short row with Delete **last**: Split, Adjust, Copy, Duplicate, Delete (r1 0:42). In the clip row Delete is **fifth** (r1 1:17). Selected text: Split, Edit, Text to speech, Transform, Opacity, Delete, Copy, … (r2 2:23). **None of these rows has a sub-row.** When something is selected, the ⌄ on the preview goes away and the icon left of the time becomes a keyframe icon (◆+, r1 1:17). *Seen.*

**P8. Hide is one tap on the track and shows at once.** r1 2:24–2:28: the eye on the Adjust track crosses out, the block dims to about 30%, and the video loses its colour grade in the same frame. The eye on the text track hides the text. The speaker on the clip track crosses out and the waveform dims. *Seen.*

**P9. Typing text is a card that sits on the keyboard, with the video above.** With the card and keyboard up, the video keeps its edit-view size and moves up into the top bar's space. The card covers the video's lower part. When the new text sits low, the whole video slides up about 50 px so the text stays just above the card ("Bike Sound" at y≈187 at r2 0:48, then ≈138 at 1:01–1:29; `r2-sheet1s/s06.png`). After Text is tapped (r2 0:52.3–0:53.0), a placeholder "TEXT" box with a corner knob appears on the video at once. The top bar changes from "✕ … Next" to **"○ Apply to track … Done"**. A **vertical size slider** appears on the video's left edge. The card rises with seven icon tabs (Type ✎, an unknown one ⧉, Font Aa, Colour ◉, Animation ≡A, Effects A↕, Background [A]), then a text field "Text…", then the keyboard. Switching to Font (r2 1:05) closes the keyboard, and the card grows to **the same height the card plus keyboard had**, so the video doesn't jump. Font has category chips (Saved, Recent, All, Seasonal, Simple, Bold, Retro…) and two columns of tiles, each drawn in its own font. Colour has Primary / Secondary, "My colours +" and a Suggested grid (r2 1:19–1:24). Animation has All · Intro · Outro · Loop with None, Typewriter, Pop, Jump, Fade, Zoom (r2 1:45). Effects: None, Hard shadow, Soft shadow, Block offset, Neon, Glow, Halo, Shimmer, Digital, Dreamy, Blur, Transparent (r2 1:46–1:52). Background: None, Outline, Reverse outline, Background, Reverse background, Shadow (r2 1:54–2:16). Every change shows live on the video. *Seen. The ⧉ tab was never opened, so I don't know what it is.*

**P10. Direct manipulation on the video while a card is open.** With the Text card open, dragging the text on the video shows a small readout, "X-13 Y23 0° 1.00×" (r2 1:34). Pinching makes it larger and turns it ("X-124 Y539 -2° 2.39×", r2 1:37). The two long yellow lines across the frame (r2 1:37–2:06) are **the top and bottom edges of the text's own box**, not snap guides. The text is scaled past the frame's width (2.5×), so the box's sides are off screen, and at r2 1:37 both lines tilt −2°, matching the readout. *The movement is seen. I saw no snap guides and can't see whether anything buzzed. Keppo's snap guides (§3.5.3) are our own addition.*

**P11. Done returns you to the timeline with the item selected.** Text Done (r2 2:22.9–2:23.4): the card drops, the top bar goes back to "✕ … Next", and the timeline returns with the new text block selected (yellow handles) and the text's own row. A tap on empty timeline then clears the selection (r2 2:25). *Seen.*

**P12. The timeline is scrubbed by dragging the strip under a fixed playhead, and pinched to zoom.** In r2 0:21–0:35 the ruler goes from "5s" to "10s" to "2s" to "4.5s · 5.5s" while the strip moves under a playhead that stays still. *Seen.*

**P13. Edits doesn't follow "only half cards" everywhere.** Cutout on a selected clip shows a small **menu** above the tray, "Auto / Custom" (r1 1:24.8). Custom opens a **full-height sheet** "Cancel · Cutouts" (r1 1:25.7) with a "Meta AI" dot animation while it works. The sheet has its own filmstrip, "Select manually" (+ / − point tools, hint "Tap an object with the add or remove tools to refine your selection", r1 1:42), a **Track Object** button, and a yellow mask that plays through the clip with a green progress bar along the filmstrip (r1 1:56–2:04). Sound FX is a tall card with a search field ("Search sound effects") and category tabs (r1 0:50). **For Keppo the owner's rule (one tray, half cards only) is stricter than Edits, and we follow the owner.** *Seen.*

### 1.3 What the recordings don't show (so the plan doesn't claim them)

- **Tool search** (the 🔍 in the top bar is never tapped).
- **The Transform precision dial**: Transform is in the text row (r2 2:23) but never opened. The dial in this plan comes from the owner's description and Keppo's existing `PrecisionDial`.
- **Snapping, haptics or snap guides of any kind**: can't be heard or felt in a video, and no guide line appears (the lines in P10 are the box's edges).
- **Dragging blocks along the timeline**, trimming by the handles, reordering clips.
- **Voice-over, auto captions, Captions, Overlays, Filters, Stickers, the volume/ducking/fade card.** I have only the tray labels.
- **What the second transport icon does** in the edit view (a stacked-squares icon, maybe compare or fullscreen). It turns into a keyframe icon when something is selected.
- Whether Cancel on the Cutouts sheet keeps the cutout. After r1 2:05 no cutout layer appears, so probably not.
- Easing curves. I give durations from frame counts. The curves in section 4 are my choice, picked to match the "settles, no bounce" look in the frames.

---

## 2. Where Keppo's editor breaks these principles today

Each point is checked against the code. Line numbers are in `TimelineEditor.kt` unless another file is named.

1. **Two levels of buttons (breaks P3/P7).** The tray (`ToolTabs`, l.3241) opens a second row of tools above it from `tabTree` (l.1567). Style → Styles, Transitions; Transitions → Choose, None. That's three levels, as screenshot 01 shows. Selected items use `toolTree` (l.1622), where most tools are `parent(...)` nodes. The clip alone has Sound ›, Look ›, More › Edit ›, More › Arrange ›, More › Copy ›. `ToolBar` (l.3081) walks a path with ‹ back. Layers have Edit › Place ›, Edit › Size ›, Edit › Motion ›, Edit › Time ›. **This is the "2 levels" the owner means, and it's worse for selected items than for the tray.**
2. **Six kinds of surface for one job (breaks P3/P4).** These all do "change a setting":
   - Half cards (`HalfCard` in `EditorCards.kt`): Text, Transform, Captions, Overlays, Adjust, Sound, Cutout.
   - Inline panels with Cancel / Apply to all / Done (`PanelActions`, l.3204): Trim, Speed, Look (colour), Crop, plus `TransitionPicker`, `FilterPanel` and `VoicePanel`.
   - Bottom sheets (`StudioSheet`): Mixer (`MixerSheet` in `EditorSound.kt`), Add videos, Add sound, Studio suggests, Horn/bump, Quality, History, Stickers.
   - Dialogs: `AlertDialog` for New caption / Edit caption / Edit text (l.2302), the Add clip `Dialog` (l.2336), Discard.
   - A full-screen overlay: `TextComposer` (`EditorText.kt` l.120).
   - A separate picker: `StylePicker` (`StylesScreen.kt` l.716).
3. **Text two ways (the owner's 3 Dec feedback).** The Text tool and the selected text's "Words" open `TextComposer`, a dimmed full-screen typing view with its own top bar (Cancel, ≡ Centre, A Style, ✦ Fade, Done), size slider, font chips and colour dots (screenshot 02). Edit opens the Text half card with seven tabs, whose Type tab just has a "Change the words" button that opens the composer again. Look, font, colour, alignment and animation can each be set in both places.
4. **The same edit reached by different paths (breaks "one way").**
   - Volume: Sound card › Volume, and the Mixer sheet.
   - Ducking: the Sound tool's "Duck" switch, and the Sound card › Ducking tab.
   - Voice-over: the Voice tool, and the Mixer's "+ Voice-over".
   - Music: Sound › Music, the Mixer's "+ Music", and the Add sound sheet.
   - Overlay: its own tool, and Add › Overlay.
   - Adjustment block: Adjust card, and Add › Adjustment.
   - Hide captions: Captions › Hide, and the eye on the captions row.
   - Hide text, layer or adjustment: the row eye, and More › Hide.
   - Filter: Filters tool, and Style › Filter (in `toolTree(null)`).
   - Transition: Style › Transitions › Choose, and clip › Look › Transition.
   - Split: the scissors in the transport row, and clip › Split.
   - Opacity: text › Opacity, which opens Text card › Effects.
   - Per-clip colour: clip › Look › Colour (`LookPanel` presets), and clip › Look › Adjust (Adjust presets).
5. **The screen is busy (breaks the "clean first look").**
   - A permanent "Ask Studio to change it…" bar sits above the tray.
   - A hint paragraph sits under it (l.2196).
   - "N suggestions" is a pill in the top bar, beside 🔍 and ⋯.
   - The transport row has ‹ › frame steps, ✂, ↶ ↷ and ⛶.
   - A drag handle sits above the timeline.
   - The preview is about 31% of screen height in screenshot 01. In Edits it's 51%.
6. **The video can be lost.** Swiping down on the big preview *closes the editor* (`Swipe.DOWN -> if (full) close()`, l.646). It does ask before discarding changes, but one accidental swipe takes you off the editor.
7. **Cutout is invisible on the timeline (the owner's 3 Dec feedback).** `Cutout` is a field on `ClipSegment` (`StudioPlan.kt` l.105). It shows only as an "on" state on a tool. You can't see where it applies, hide it with an eye, trim it, or select it.
8. **Time is edited with nudge buttons.** "Time" parents (Earlier / Later ±500 ms, Shorter / Longer) are on text, layers, stickers, adjustments, audio and captions, even though blocks can already be dragged and snapped (`TrackBlock`, `blockSnap`, l.377). That's two ways again, and the button way is slow.
9. **Touch targets.** Timeline rows are 34 dp (`ROW`, l.240), the row-name column is 34 dp, and tree tool boxes are 48 × 40 dp. All are under the 48 dp rule.
10. **The selected text's row and the Text card disagree.** Opacity is a tool that opens the Effects tab; Words opens the full-screen composer. The rider can't predict which surface a tap will open.

---

## 3. The new editor, screen by screen

### 3.0 The rules everything below follows

- **One tray.** One row of tools. When something is selected, that item's one row of tools takes the tray's place.
- **Every tool that needs settings opens a half card** (`EditorCard`, section 3.4). A tool with no settings acts at once and says so in a toast over the video, e.g. Split, Delete, Duplicate, Freeze, Reverse. Nothing opens a second row, a bottom sheet, a dialog or a full-screen editor. The only dialog left is "Discard your changes?" on close.
- **S and M cards never cover the video.** The top bar hides, the video moves into its space and shrinks only as much as needed, and a 48 dp scrub bar above the card keeps play and scrubbing. **K cards (typing) overlap the video's bottom** instead, so the video stays big (§3.4, §3.7).
- **Closing a card returns to the edit view with what you made selected on the timeline** (P6, P11).
- **One way to each edit.** If two entries remain, they open *the same card at the same tab*. Example: Cutout from the tray, and Cutout from the selected clip.
- Touch targets ≥ 48 dp everywhere. Labels are plain words.

### 3.1 The preview view (the editor opens here)

The rider is coming from an automatic Reel. The first thing they should see is that Reel, big.

```
┌──────────────────────────────┐
│ (status bar)                 │
│                              │
│      VIDEO, full width,      │  ~72% of height, 9:16, corners 0
│      edge to edge            │
│                              │
│            ⌃ Edit            │  inside the video's bottom edge
├──────────────────────────────┤
│ ▶   0:03.7 / 0:23.7   ↶  ↷   │  transport, 48 dp
│ ───────────┃──────────────── │  filmstrip of the clips, 56 dp, playhead fixed
│ ( ✦ Ask Studio to change it ) │  48 dp pill
└──────────────────────────────┘
```

- **What's on screen:** only the above. No top bar except a small **Post** pill at top right (open question 2) and a ✕ at top left, both on a dark scrim over the video. ✕ is the only "close the editor" icon in both views. Edits also shows a "+" at the end of the filmstrip here (r2 0:00–0:08); **we leave it out on purpose**, because adding clips belongs to the edit view.
- Gestures on the video are in the table in §3.9.
- **Drag the filmstrip:** scrubs. Pinch does nothing here; zoom belongs to the edit view.
- **Ask pill:** opens the Ask card (§3.8).

### 3.2 The edit view

```
┌──────────────────────────────┐
│ ✕   Reel name ▾        🔍  Post│  top bar 56 dp
│                              │
│        VIDEO (rounded 16)    │  ~45% of height, 9:16 fitted
│               ⌄              │  ⌄ inside its bottom edge (hidden while something is selected)
│ ▶  ◆   0:03.7 / 0:23.7  ↶  ↷ │  transport 48 dp (◆ only when a movable item is selected)
│ ─────0:02──────┃──0:04────── │  ruler
│ 👁 Captions  [uh audio…][abhi…│  rows, 44 dp each, 48 dp touch
│ 👁 Text      [T TESTING]     │
│ 👁 Cutout       [░rider░]    │  (only when a cutout exists)
│ 🔊 Clips   [Hook ▢ Setup ▢]  │  64 dp, thumbnails, + at the end
│ 🔊 Engine  ~~~~~~~~~~~~~~    │
├──────────────────────────────┤
│ ✦Ask Style Text Capt Over So…│  tray: 64 × 64 dp items, scrolls
└──────────────────────────────┘
```

**Top bar** (56 dp):
- **✕** closes the editor (the same icon as in the preview view). It asks "Discard your changes?" only if there are changes. The **⌄** on the video only ever means "go to the preview view".
- **Reel name ▾** opens the *Reel card* (3.5.12): Quality, Safe zones, History.
- **🔍** opens tool search.
- **Post** works as today.

Gone from the top bar: ⋯ (its items move into the Reel card) and the suggestions pill (moves into the Ask card).

**Transport** (48 dp):
- ▶ plays and pauses.
- **◆** appears only when a video-on-top is selected (the only item with movement points today, `LayerItem.keys`). It adds a movement point at the playhead, replacing Layer › Motion › Move here. Hold ◆ to clear the points. Movement points on text and overlays are not in this redesign.
- Time.
- ↶ undoes; **hold ↶ to open History** in the Reel card.
- ↷ redoes.
- Two-finger tap = undo, three-finger tap = redo. Kept.

Gone from the transport row: ‹ › frame step (the Sound card keeps its own, where precision matters), ⛶ (the two views replace it) and, **in phase 6 only**, ✂ (Split then lives in the clip's row; until then the ✂ is the only Split for a normal clip, `TimelineEditor.kt:1049, 1650`).

**Timeline:**
- **Rows are 44 dp** (48 dp touch area); the clips row is 64 dp. Each row has a 48 dp column on the left with its eye or speaker. Its name shows as a label only the first time the editor opens, then as a tooltip on long-press; Edits shows no names, only icons (r1 0:00).
  - Because names are hidden, rows are told apart by block colour and a small icon on each block: Adjust orange `#F97316` ◐, Overlays amber `#F59E0B` ▦, Text purple `#8B5CF6` T, Captions slate `#64748B` CC, Cutout teal `#14B8A6` hatched with a person, Video on top pink `#EC4899` ▣, Voice-over blue `#60A5FA`, Music green `#34D399`. These are today's colours wherever one exists.
  - Every eye, speaker and icon-only tool has a TalkBack label ("Hide the Text row", "Text row hidden").
- **Row order, top to bottom:** Adjust, Overlays, Text, Captions, Video on top, **Cutout**, **Clips**, Speed and ride moments, Clip sound / Mic 1 voice, Engine (Mic 2) with its horn and bump marks, Voice-over, Music.
  - **Above the clips, row order is draw order:** a higher row draws on top. The Cutout row sits directly on the clips because the cut-out rider is drawn right over its own clip.
  - The one exception is text marked "behind the rider": it draws under the Cutout layer and carries a person icon on its block so the exception is visible.
  - Old redline tags on old Reels (`plan.redlines`) still show as ticks on the ruler and can be tapped and deleted, like old stickers. Nothing new can be added.
- The sound rows fold, as today (`soundRowsOpen`): under the clips, a "▾ Sound · 3" row opens or closes them. They're open by default when a voice-over or music exists. The voice and engine level points stay drawn on their rows (`LinePoints`). They're edited in Sound › Voice & engine.
- Rows that are empty don't show. "+ Add audio" appears as a ghost row under the clips when there is no music, as in Edits r2 0:12. It opens Sound › Add.
- The playhead is fixed in the middle. Drag the rows sideways to scrub; pinch to zoom (0.25×–8×, kept); scroll up and down when the rows don't fit.
- **Tap a block:** selects it (§3.6). Tap empty space or ‹ to deselect.
- **Hold a block, then drag:** moves it in time. It snaps to cuts, the playhead, the start and end of what was said, ride moments and other blocks' edges, with a buzz and a vertical guide line on each snap (kept from today's `blockSnap`). Dragging up or down moves it to another lane of the same row, where the row allows it.
- **Clips, reordering:** hold a clip and every clip shrinks to an equal 56 dp square thumbnail (160 ms), so a long clip at high zoom can still be moved. Drag it between others; the rest slide apart; release drops it and the strip grows back. This replaces Move left / Move right.
- **Selected block's edges:** yellow handles that trim with the same snaps. The visible handle is 16 dp, but the 48 dp touch area sits **outside** the block's edges, so even a 30 dp caption block keeps its middle free to drag.
- **Markers:** the 10 dp dots stay, but each gets a 48 dp touch area on the ruler. Tap one to select it.
- **The white square between two clips** is the cut (as in screenshot 01). Tap it to open the Transition card for that cut.
- **The selected clip keeps today's marks:** story section labels on the block (Hook, Setup…), amber marks where jump cuts are suggested, and while the Pauses card is open, light blocks where the rider talks, over both the kept part and the unused ghost frames (today's `EditorTrim` speech blocks).
- **Hide has two scopes:**
  - **The row's eye or speaker** hides or mutes the whole row (every lane): the row dims to 35% and the icon gets a slash. The video changes in the same frame (P8).
  - **Hide in an item's row** hides just that item. Its block dims and shows a small slashed eye.
  - Hidden items are kept but left out of the preview and the made video, exactly as today's `hidden` flags work.
  - Sounds have only the row speaker: there's no per-item audio `hidden` flag, and adding one isn't worth it.

**Tray** (64 dp tall, **56 dp per item**, about 7½ visible, so Ask through Voice show without scrolling and the cut-off item says "it scrolls"). Order:

> **✦ Ask · Style · Text · Captions · Overlays · Sound · Voice · Filters · Adjust · Cutout · Add**

Ask comes first because asking is the fastest way to change an automatic Reel. After it, tools are ordered by how often a rider changes an automatic edit (look → words → graphics → sound → picture). The tray remembers its scroll position per session.

The hint paragraph is removed. Instead, each card says what to do in one line, under its tabs, the first time it opens.

### 3.3 Moving between the two views

- **Preview → edit:** follows the finger on ⌃ Edit or on the video (an upward drag; see §3.9 for when the video takes it). Progress `p` goes 0 → 1 with the drag distance; full at 240 dp of travel.
  - On release, if `p > 0.35` or the fling is faster than 1,000 dp/s upward, it animates to 1; otherwise back to 0 (P2).
  - A tap on ⌃ Edit animates 0 → 1 directly.
  - Animation: 320 ms, emphasized-decelerate easing `cubic-bezier(0.05, 0.7, 0.1, 1.0)`, no overshoot.
- **What moves with `p`:** everything is drawn with `graphicsLayer` translation, scale and alpha between two *measured* layouts, never relaid out per frame.
  - The video's size and corner radius (0 → 16 dp).
  - **The transport row and the filmstrip, as one shared element:** they slide from their preview positions to their edit positions with the same easing (P1).
    - On a 411 × 891 dp phone (24 dp status bar), preview: video 24–640, transport 640–688, filmstrip 688–744, Ask pill 760–808.
    - Edit: top bar 24–80, video 80–440, transport 440–488, ruler 488–512, then the rows down to the tray at 803–867. The filmstrip lands on the clips row: about 650–714 with Text and Captions rows above it.
    - Other phones use their own measured positions.
  - **The playhead stays fixed horizontally** and the filmstrip's content doesn't scroll during the move. That's the anchor.
  - The top bar: alpha 0 → 1 over `p` 0.3–1.
  - The tray: slides up 64 dp and fades in over 0.4–1.
  - The other timeline rows and the eye/speaker column fade and grow in around the clips row over 0.2–1.
  - The Ask pill: fades out over 0–0.3.
- **Edit → preview:** tap the ⌄ on the video, or swipe the video down (§3.9). Same animation backwards, 280 ms, emphasized-accelerate `cubic-bezier(0.3, 0, 0.8, 0.15)`.
- **Back (system):** closes the card, else deselects, else goes edit → preview, else closes the editor (with the discard question).

### 3.4 The half card (`EditorCard`, one component for every tool)

**Anatomy (S and M cards):**
- 4 × 36 dp drag handle.
- Header row, 48 dp: the title on the left ("Adjust · whole Reel", "Speed · clip 2", "Cutout · clip 2").
  - An optional right-side action in grey text, e.g. "Save as preset", "Every clip", "Whole Reel".
  - **✓** on the right as a 48 dp target.
- Tabs, 44 dp, text with a 2 dp underline. The tabs scroll if they don't fit, and the selected tab scrolls into view.
- A one-line hint under the tabs, shown the first time only.
- Content that scrolls inside the card.

**Anatomy (K cards: Text, and Captions › Words while typing):** as in Edits (r2 1:01), **no header row**.
- Handle, then the tabs, then the content. Text uses icon tabs, each with a small label.
- The card's options ("Same for every text", Done) move into the top bar's place.
- K cards close with Done, or by swiping down on the handle or the tab row. That matters because Done sits in the hardest corner to reach one-handed.

**Heights:**

| Height | Share of screen | Tools | The video |
|---|---|---|---|
| **S** | 40% | Adjust, Filters, Transition, Speed, Volume, Opacity, Pauses, Slip, Place, Horn, Transform | the top bar hides and the video moves into its space; it shrinks only if it still doesn't fit |
| **M** | 50% | Style, Overlays, Captions, Sound, Cutout (S while its Custom tab is open, for a bigger canvas), Add, Crop, Reel, Voice, Ask (until its field is tapped), Search | the same, so it shrinks more |
| **K** | card + keyboard | Text, Captions › Words while typing, Ask while typing | **One rule: the larger of its edit-view size and 60% of the screen width**, its top at the status bar (in the top bar's space). The card overlaps its bottom, and the video pans up so the selected item's box stays 16 dp above the card. 411 × 891 dp: edit view 202 dp wide → **247 dp** (439 dp tall). 360 × 640 dp: **216 dp** (384 dp tall). |

The K card's total height (card + keyboard) stays the same when the keyboard comes or goes (P9). The keyboard's height is remembered in prefs after the first time, so even the first open doesn't jump. Until it's known, 300 dp is assumed. Drag an M card's handle up to grow it to 70% when a list is long (Overlays, Add); the video shrinks to match.

**What stays visible while a card is open:**
- The video, playing and tappable.
- For S and M cards, **a 48 dp scrub bar** directly above the card: ▶, the time, and a thin strip of the clips under a fixed playhead (drag to scrub). This is Edits' Sound FX layout (r1 0:50), used for every S and M card so "keeps playing and scrubbing" is true everywhere.
- **Not** the top bar, the tray or the timeline rows. The card covers them (P3), and the top bar hides (r1 0:03, 0:50).

**Open:** rises from the bottom, 260 ms emphasized-decelerate. The video moves and resizes in the same 260 ms. The top bar, tray and timeline fade to 0 in the first 120 ms.

**Close:** ✓, a swipe down on the handle or header (more than 96 dp, or a fling), or the system back. 200 ms emphasized-accelerate.
- **Every change is applied as you go, and closing doesn't undo it.** Undo is the way back, and each change is one undo step, as today (`vm.change` / `vm.drag` + `endDrag`).
- There's no Cancel button anywhere (P4). Today's Speed/Look panels have a Cancel that rolls back to `panelFrom`; that becomes going back in the History card.
- **While a card is open, only its handle, header, tab row (K) or ✓ closes it.** A swipe down on the video never does (§3.9).

**Sub-pages:** a tool that needs a detail setting (outline width, a colour picker, a curve channel) replaces the card content with "‹ Title ✓". The ‹ slides back, 200 ms, and the card's height doesn't change (P5).

**After close:** if the card made or chose an item, that item is selected on the timeline and its row scrolls into view (P6).

### 3.5 Every tool's card

#### 3.5.1 ✦ Ask: covered in section 3.8.

#### 3.5.2 Style (M)
**Tabs: Styles · Transitions.**
- **Styles:** today's `StylePicker` content (favourites first, a frame of the ride drawn in each style), as a 3-column grid of 9:16 tiles.
  - Tapping a tile puts that style on the Reel at once (the same as a sideways swipe). Hold a tile for "Make it a favourite".
  - "All styles" at the end opens the Styles page. The editor's state, undo history and playhead must survive the trip there and back (a test in phase 3b).
- **Transitions:** only what applies to the whole Reel:
  - "Studio's transitions" and "Plain cuts everywhere" as two big tiles.
  - A Length row: Short · Normal · Long.
  - **Transition kinds are set per cut, and only there.** Tap a cut's square on the timeline to open the **Transition card (S)**, "Transition · cut 3": the kinds (`pickerOrder(vibe)`) as tiles, plus "Same on every cut" in the header. The cut loops on the video while the card is open (today's `loopAt`).
- Closes to: nothing selected.

#### 3.5.3 Text (K): the only way to make or change on-screen text

**Making text:** tapping Text in the tray *immediately* adds a text item at the playhead, 3 s long, in the style's look and placed at `Tok.TITLE_Y`, then opens this card on Type with the keyboard up (P9). If the rider closes the card with nothing typed, the item is removed and no undo step is left behind.

**Top of screen while the card is open (as in Edits r2 1:01):**
- The top bar is replaced by "☐ Same for every text" (left; today's "Apply to track") and **Done** (right).
- The video keeps its edit-view size, moved up into the top bar's space and panned so the text's box stays above the card (§3.4 K).
- The text has a yellow box and a corner knob: drag to move, pinch to size and turn, knob-drag to size and turn with one finger.
- A readout ("↔ 0  ↕ 12  0°  1.0×") appears while dragging.
- A vertical **size slider** sits on the video's left edge, 40% of the video's height.
- **Snap guides, our addition** (Edits shows none, P10): the centre lines (vertical and horizontal), the caption line, the safe-zone edges and level (0°) each show a thin guide line and buzz once on each snap. Today's `Placed` already snaps and buzzes; we add the lines.

**Tabs (icons, each with a text label under it so a rider can read them; 7 × 48 dp):**
1. **Type** (keyboard). The text field with the words; typing changes them live on the video. Enter adds a line.
2. **Font.** Chips: Style's · Recent · Bold · Serif · Clean · Handwritten · My brand. Tiles in two columns, each label drawn in its font (`fontChoices(vibe)`).
3. **Colour.** Text / Background (when the background has one). Colour dots: the look's own first, then the style's and the brand's (`ColourDots`), then "+" for any colour (a sub-page with a hue/brightness picker).
4. **Background.** Style's own · Plain · Outline · Box · Handwritten (`TextLook`). Tapping the chosen one again opens a sub-page for its detail (outline width, box roundness) where the renderer supports it; otherwise there's no sub-page.
5. **Effects.** None · Shadow · Neon · Glow (`TextEffect`), and the **Opacity** slider (0–100%; the dial clicks at 100%).
6. **Animation.** In / Out chips over the tiles Fade · Pop · Type on · Slide · Bounce · None (`TextAnim`).
7. **Align.** Left · Centre · Right, as three 48 dp tiles.

"Behind the rider" moves **out** of Effects. **Decided:** it stays a switch on each text, set in the Cutout card's "Text behind" tab, and a text that's behind shows a person icon on its block. Using row order for this instead is a later option.

**Done** → the text is selected on the Text row with its row of tools (§3.6).

**Removed:** `TextComposer` (the full-screen overlay) and the "Text on the video" / "Edit text" `AlertDialog`s. **This answers the owner's "Text is shown as two different ways".**

#### 3.5.4 Captions (M; K while typing)
**Tabs: Style · Font · Colour · Position · Words** (today's `CaptionsCard`, kept).
- **Words:** every line in order. Tap one to type in place: the keyboard comes up and the card goes to K.
  - Also: "+ Line at the playhead", "Fix a word everywhere", and "Read this clip again" (Hinglish kept as said).
- Tapping the words on the video opens this card on Words with that line ready to type.
- **Position** is the only way to move the captions up or down. Dragging the captions on the video while this card is open does the same thing, live. With no card open, a drag on the captions does nothing (§3.9).
- Hide all captions: **only** the eye on the Captions row. The "Hide captions" tool and the caption row's "Hide all" are removed.
- **Removed:** the New caption / Edit caption dialogs.

#### 3.5.5 Overlays (M, can grow to 70%)
**Tabs: Live · Ride cards · Details · Callouts · Title & stats** (today's `OverlaysCardBody`).
- **Every graphic is a thumbnail tile** drawn by the Share page's own renderers with the ride's numbers. That's the owner's "every overlay graphic is shown as thumbnails".
- **Ride cards and Callouts** are added at the playhead as blocks on the Overlays row. On close, the newest one is selected.
- **Live, Details and Title & stats are Reel-wide settings, not blocks.**
  - They're switched on and off only here.
  - The header shows what's on, e.g. "On: Speed · Title".
  - They aren't on the timeline, so closing the card with only these changed selects nothing.
- The header's right action is "Use for new Reels".

#### 3.5.6 Sound (M): the one place for track sound; the Mixer sheet goes
**Tabs: Volume · Ducking · Fades · Voice & engine · Add.**
- **Volume / Ducking / Fades:** today's `SoundCardBody`. Ticked tracks are edited together, which is the owner's "edit both audios at once".
  - Each track's row has a mute toggle, the same state as the timeline speaker.
  - Volume gets "Clean up voice" (today's `cleanVoice`, moved here from the Mixer).
- **Fades is the only place for fades, and a fade always sits at the edges of its own sound** (the owner's "fading on sound clips", 2 Dec).
  - The tab lists the sounds on the ticked tracks: "Song · 0:08–0:23", "Voice-over take 2", "Detached · clip 3". Each has fade in, fade out and shape (Linear · Smooth · Fast · Slow, today's `FadeShape`).
  - A dial change applies to every listed sound that is ticked (all by default), or to just one when the card was opened from a selected sound.
  - **Where each kind stores it:**
    - Sounds that are `AudioItem`s (songs, detached sounds) use their own `fadeInMs/fadeOutMs/fadeShape`. These already exist and already play (`Tracks.kt:190, 203`).
    - Voice-over takes and the old music track gain the same three optional fields, next to their existing saved data in `ReelProject` (an older app ignores them). The mixer applies them at the take's or song's edges. This is new mixing code, but it only changes the sound once a rider sets a fade.
    - Clip sound and engine sound run the whole Reel, so their edges *are* the Reel's start and end, which is today's `SoundShape.fadeIn/fadeOut`.
  - Old Reels: a Reel-edge fade already saved on music or a voice-over (`SoundShape`) keeps playing. It shows in the list as "Older fade at the Reel's edge · Remove", so nothing plays that the rider can't see.
- **Voice & engine is the only place for volume over time** (owner question 4):
  - The two level lines on the Reel's clock, with ◆ points and eases (Smooth, Linear, Ease in, Ease out, Hold).
  - Its own clip strip to scrub, ‹ › frame steps, and "+ At playhead" (today's `VoiceEngineGraph`).
  - This answers "should there be a timeline preview where each point is" and "can I move back and forth in the video".
  - Per-clip and per-sound volume lines (`seg.curve`, `AudioItem.curve`) are no longer edited. Old points keep playing. When a selected clip or sound has some, its Volume card shows "Older volume points: Remove".
- **Add:**
  - Music or a sound from the phone.
  - Engine sound from the second mic, when there is one and it isn't added yet.
  - "A clip's own sound: select the clip, then Detach sound" (a line of text, not a button).
- **Removed:**
  - The `MixerSheet`. Its volume sliders duplicate Volume; its mute is the speaker icon. **Solo is dropped (decided)**: mute covers it.
  - The "Add sound" sheet.
  - The "Duck" switch in the old Sound tree.

#### 3.5.7 Voice (M)
One tab.
- A big **record** button (72 dp). Recording starts at the playhead, plays the Reel with its sound turned down, and shows a red "Recording 0:04" pill on the video (today's `VoicePanel`, `RecordingPill`).
- A list of takes, each with play and delete.
- A switch, "Write captions from it", on by default.
- The take appears on the Voice-over row as it records. Closing selects the newest take (`TimelinePick.Take`, §3.6).

#### 3.5.8 Filters (S)
One row of filter tiles, each a small frame of the clip at the playhead in that filter (today's `FilterPanel`), and an **Amount** dial under it. Filters stay their own tool, as decided earlier.

#### 3.5.9 Adjust (S)
**Tabs: Adjust · WB · HSL · Style · Wheels · Curves · Presets** (today's `AdjustCardBody`; Presets becomes a tab instead of a row).
- Header right: "Save as preset". Each knob is a precision dial that clicks at 0; tapping the chosen knob again resets it.
- **From the tray: makes a new adjustment block**, as in Edits (r1 0:42, "Adjust 1") (owner question 5).
  - The block runs from the playhead to the end of the Reel, so it's the whole Reel when the playhead is at 0.
  - It's only made on the first change, so opening and closing the card leaves nothing behind.
  - Blocks are numbered "Adjust 1, 2…".
  - The header action **"Whole Reel"** stretches the block over everything.
  - An existing whole-Reel block on an old Reel is kept and shows as "Adjust 1".
  - On close the block is selected (P6).
  - Today's `vm.adjustTarget()` reopens the whole-Reel block (`StudioViewModel.kt:1702`); it becomes "new block from the playhead".
- **From a selected adjustment block:** works on that block.
- **From a selected clip:** works on that clip only ("Adjust · clip 2"). Two extras appear here only:
  - **"Style's colour" switch**: today's per-clip Style on / off (`ClipColor.look`, `EditorPanels.kt:381`).
  - **"Every clip"** in the header: today's "Look on every clip" (`ClipTools.colorAll`).
- **Clip › Look › Colour (`LookPanel`) is merged into this card.**
  - Its presets ("Warm", "Cool"…) are offered as Adjust presets.
  - Old Reels' `ClipColor` is **still read and rendered exactly as before**. The new editor stops writing only its **colour values** (the preset and its grade). `ClipColor.look` is still written, because it *is* the "Style's colour" switch. So the made video doesn't change (S5).
  - A one-line hint: "For the whole Reel, use Adjust in the tray" (Every clip and a whole-Reel block look alike but are stored differently).
  - A clip with an old look shows "Older look: Warm · Remove" at the top of this card.

#### 3.5.10 Cutout (M; S while Custom is open): makes a **cutout layer** (§3.6)
**Tabs: Auto · Custom · Background · Text behind.** The card acts on the clip under the playhead, or the selected clip; the title says "Cutout · clip 2".
- **Clips that can't have one:** on a frozen or reversed clip (`CutoutMasks.fits`), Cutout is greyed out in the tray and the clip row. Tapping it shows "Cutouts work on clips that play forwards".
- **Auto:** one big tile, "Find the rider". Tapping it starts the search, with progress on the tile ("Finding the rider… 40%").
  - "Every clip" in the header. "No one found here: try Custom" when it fails.
  - When done, a **Cutout** block appears on its row (the card stays open).
- **Custom:** the **video above the card becomes the canvas**. No separate screen, unlike Edits P13. The card drops to S height so the video is bigger.
  - "Draw a box": drag on the video. While this tab is open, a drag on the video draws and never closes anything (§3.9).
  - "+ Keep" / "− Remove" taps on the video refine it, where supported. Today's code supports the box and "Find the edges inside it".
  - **Follow it** tracks it through the clip. Progress shows as a filling bar along the scrub bar's strip, as in Edits r1 1:56, plus "Following… 60%".
  - The rider can scrub to check any frame. The mask shows as a 40% teal tint on the video while this tab is open.
- **Background:** Keep · Blur · Dim · Black & white · Colour (+ dots), and "Same on every clip".
- **Text behind:** every text on this clip with a switch, "Behind the rider".
- **Closes to:** the new cutout layer selected.

#### 3.5.11 Add (M)
**Tabs: Clips · Over the video · Marker.**
- **Clips:**
  - "From your phone" (system picker).
  - "From your rides and saved clips", with a search field ("Find what you said…") and the list with thumbnails (today's `adding` dialog content, moved into the card).
  - Tapping one inserts it at the playhead.
  - **Replace:** the clip row's Replace opens this same tab titled "Replace clip 3 · same length" (today's `AddWhat.REPLACE`). Tapping one swaps it in.
- **Over the video:** the same list for video on top (picture in picture).
- **Marker:** "Add a marker at the playhead".
- **Removed from Add:**
  - Overlay and Adjustment: they have their own tools.
  - Freeze frame: it's only in the clip row, since there's always a clip under the playhead.
  - Tag redline: the redline light was dropped on purpose.

#### 3.5.12 Reel (M), from "Reel name ▾" (or hold ↶)
**Tabs: Quality · Safe zones · History.**
- **Quality:** today's `QualityPicker`.
- **Safe zones:** a switch and a picture of where Instagram's buttons sit.
- **History:** today's `HistorySheet` list. Tap a step to go back to it.
- The Reel name can be changed at the top of the card.

#### 3.5.13 Tool search (M, K while typing)
🔍 opens search as a card: the results list fills the card and the field sits at its bottom with the keyboard. Back or a swipe down closes it.
- Results are tools only (no music, per the owner), each with its trail ("Clip › Speed", "Text › Animation").
- Tapping one does exactly what tapping it in the tray or a row does: opens the card at the right tab. For clip tools, it selects the clip under the playhead first.
- Today's `ToolSearch` index walks the old tree; it's rebuilt from the new flat rows plus each card's tabs.

### 3.6 What a selected item shows

When something is selected:
- The tray becomes **‹** followed by a flat row that scrolls (no sub-rows; P7).
- **Delete is pinned at the row's right end, outside the scroll**, in red, behind a 1 dp divider. It's never reached by habit while scrolling, and never 13 items away. (Edits has Delete last in the Adjust row, r1 0:42, and fifth in the clip row, r1 1:17.)
- The video shows a yellow outline on what's selected (the clip's frame, or the item's box).
- The ⌄ on the video hides.
- The block gets yellow trim handles and its length.
- Tools that need settings open a card **for that item**.
- Tools marked *(new)* don't exist in today's code and are built in the named phase.

| Selected | Row (in order) · pinned | Notes |
|---|---|---|
| **Clip** | Split · Speed · Volume · Adjust · Cutout · Crop · Pauses · Freeze · Reverse · Replace · Duplicate · Copy look · Paste look (when copied) · Use all · Slip · Detach sound · Save clip · Select more · **Delete** | **Speed** card (S): Steady / Curve tabs (today's `SpeedPanel` + `RampEditor`), with "Every clip" in the header.<br>**Volume** card (S): this clip's level and Mute. No volume line; Sound › Voice & engine is the one place for that.<br>**Crop** card (M): Frame (shapes, drag corners on the video) · Turn (rotate 90°, mirror) · Camera (slow push-in, punch-in) · Reset.<br>**Pauses** card (S): **the one home for jump cuts.** "Studio suggests" cuts for this clip (play, cut or **Keep** each), "Remove pauses", and "Every clip" in the header for the whole Reel (today's Trim panel suggestions and the Studio suggests sheet).<br>**Slip** card (S): a precision dial for which part of the clip plays (replaces Earlier / Later part).<br>**Replace** → Add › Clips "Replace clip 3".<br>**Reverse** on a clip with a cutout: the reverse happens, the cutout layer is hidden (kept, greyed, "Hidden: reversed clips can't have a cutout"), and a toast offers Undo.<br>Trimming is by the handles only; moving is hold-and-drag. |
| **Several clips** (Select more) | Paste look · **Delete N** | Tap clips to add them to or remove them from the selection. **Clips next to each other** move together by dragging the group. When the selection has gaps, dragging does nothing and shows "Only clips side by side move together". |
| **Text** | Edit · Transform · Duplicate *(new, phase 6)* · Hide · **Delete** | **Edit** opens the Text card on Type (the same card as §3.5.3).<br>**Transform** card (S): Size · Rotate · Left–right · Up–down, each on the `PrecisionDial` (clicks at 1×, 0°, the middle), plus Reset.<br>Opacity is in Edit › Effects (one way). Time is by handles and drag. Copy and Split are **not** offered (dropped: no Paste exists, and Split for text isn't built). |
| **Caption line** | Edit words · Look · Read again · **Delete** | Edit words / Look open the Captions card on Words / Style. Timing: drag the line's edges (today's ±200 ms nudge goes). Hiding is only the row eye. |
| **Overlay** (ride card, callout) | Design (ride cards) · Transform · Duplicate · Hide · **Delete** | Design opens the Overlays card on Ride cards with this card's design marked; tapping a tile changes it. |
| **Video on top** | Place · Transform · Shape · Frame · Opacity · Volume · Adjust · Hide · **Delete** | **Place** card (S): Corner, Split, Stack… (`LayerPreset`). Transform as for text. **Opacity** and **Volume** cards (S): one dial each. Movement points: ◆ in the transport row. |
| **Adjustment block** | Edit · Duplicate · Hide · **Delete** | Edit opens the Adjust card on this block. Split isn't offered: trimming and Duplicate do the job. |
| **Cutout layer** (new) | Edit · Background · Text behind · Hide · **Delete** | Edit opens the Cutout card on Auto or Custom (whichever made it); Background and Text behind open it on those tabs. Behaviour is described below the table. |
| **Sound item** (detached clip sound, engine, a song added as an item) | Volume · Sound card · **Delete** | **Volume** card (S): this item's level. **Sound card** opens Sound with this sound picked: Fades for its own edges, plus ducking and the voice & engine lines. Mute is the row speaker. Time: drag and handles. |
| **Voice-over take** (`TimelinePick.Take`, new in phase 3a) | Play · Sound card · **Delete** | Sound card opens Fades with this take picked. Takes are already saved with the Reel (`ReelProject.takes`), so no save-format change. Moving a take in time isn't offered: record it again. Delete is today's take delete from the Voice panel. |
| **Old music track** (`TimelinePick.Music`, new in phase 3a; `musicUri`) | Replace · Sound card · **Delete** | Replace opens Sound › Add. Already saved in `ReelProject.musicUri`. |
| **Engine horn / bump mark** | Reduce horn · Mute the engine here · Keep it | Tapping a mark on the Engine row opens a small **Horn** card (S) with these three (today's noise sheet). |
| **"No engine sound" gap block** | — | Not selectable. A tap shows a toast: "No engine sound was recorded for this clip". |
| **Marker** | **Delete** | |

**How the cutout layer behaves** (the owner's 3 Dec ask):
- **Where it is:** its own **Cutout** row, directly **above** the clip row (Edits-style "another layer on the timeline"). There's one block per clip that has a cutout, under its part of that clip, with a teal hatched fill and a person icon.
- **Its range is stored in source time:** `fromMs` / `toMs` in the clip's own file time (`clipMs`, like `MaskTrack`), defaulting to the clip's whole in/out. On every edit it's clamped to the clip's in/out:
  - **Speed changes** don't move it, because source time doesn't depend on speed.
  - **A trim or slip** shortens it to whatever is still inside the clip.
  - **A split** gives each half the part of the range that falls in it.
  - **A move** carries it along with the clip.
  - **A clip delete** removes it.
  - If clamping leaves nothing, the cutout is removed, with a toast and Undo.
- **Select:** tap it. The video shows the mask's edge as a thin teal outline at the playhead.
- **Hide:** the row eye hides every cutout; Hide in its row hides this one. Hidden means the clip plays as filmed, any background change goes away, and "behind" text draws in front. That's exactly what the made video does too.
- **Trim:** drag its edges (it moves on the Reel's clock on screen, but stores source time). It can't go past its clip's edges, and it buzzes at the clip edge. A shorter cutout means the background change and text-behind apply only for that part, e.g. a title behind the rider for the first 2 s.
- **Move:** it can't be dragged in time on its own, because it's the same picture as its clip. A hold-drag on it only shows "A cutout stays with its clip".
- **Delete:** removes the cutout from that clip. The found outlines stay in the cache, so turning it back on is instant.
- **Rendering:** `skipBehind` (`StudioRenderer.kt:493`, today true for the whole segment whenever a cutout exists) becomes a **per-frame test**, "is this frame inside the cutout's range and not hidden", in the export and in the preview's `ReelOverlay`. The background change and the rider pass use the same test.

### 3.7 Typing text

There's one way, described in §3.5.3:
- The keyboard sits under the K card and the card sits on the keyboard (`imePadding`). The card + keyboard height is fixed while the card is open. Switching to a non-typing tab hides the keyboard and fills that space with the tab (P9).
- **The video is the larger of its edit-view size and 60% of the screen width** (the one rule in §3.4). It sits at the top, in the top bar's space, and pans so the text being edited stays 16 dp above the card. Its bottom is covered by the card (r2 1:01–1:29). That's 247 dp wide on a 411 × 891 dp phone and 216 dp on a 360 × 640 dp phone, not a thumbnail.
- System back first hides the keyboard, then closes the card. A swipe down on the tab row closes it too.
- Tapping the video outside the text hides the keyboard.
- The same rules apply to Captions › Words, Ask and Search while typing.

### 3.8 Ask Studio

- **Entries:** ✦ Ask is the first item in the tray (edit view), and the pill under the filmstrip (preview view). Both open the same card.
- **Ask card: M height first, K only while typing.**
  - The header shows "Ask Studio".
  - **"Studio suggests"** comes first (moved from the top-bar pill). **This is the one home for every suggestion Studio makes on its own:**
    - "3 pauses to cut ›" selects the clip and opens its Pauses card. That's a link, not a second way to cut.
    - "Add the dash?": the style's graphics suggestion that today floats on the video (`TimelineEditor.kt:1022`). It moves here as a suggestion with **Add** and **Keep as is**. Nothing floats on the video any more.
    - "Captions out of step on clip 4 ›".
    - Each suggestion can be dismissed with **Keep as is** (today's Keep).
  - Then Studio's last reply (today's `askReply`) and the idea chips (today's `askIdeas`).
  - The field sits at the bottom of the card: "Change it… (e.g. 'hook pe zoom karo', 'shorter, 15 s')". **Tapping it raises the keyboard and the card goes to K**, with the suggestions collapsed to one line ("3 suggestions ›").
  - Send → the change applies as one undo step, the card stays open with the reply, and the video plays the changed part.
- A small dot on ✦ Ask in the tray (and on the preview's Ask pill) means Studio has suggestions.

### 3.9 Gestures on the video, by state

One detector on the video **locks the direction at touch slop** (8 dp), so a vertical drag can follow the finger while a sideways swipe stays a style swipe. Today's `previewGestures` only decides the direction when the finger lifts (`TimelineEditor.kt:2950–2990`), so it's replaced. "Item" means a text, caption, overlay or video on top drawn on the video.

| State | Tap | Hold | Sideways drag | Vertical drag | Pinch |
|---|---|---|---|---|---|
| **Preview view** | On an item: go to the edit view with it selected (captions: Captions card on that line). Elsewhere: play / pause. | "Before your changes" while held | Next / previous style | Up: to the edit view (follows the finger). Down: nothing. Items are **not** draggable here. | nothing |
| **Edit view, nothing selected** | On an item: select it. On a Live overlay (speed, lean…) or elsewhere: play / pause. | "Before your changes" | Next / previous style | Down: to the preview view (follows the finger). Up: nothing. Captions aren't draggable. | nothing |
| **Edit view, an item selected** | On the selected item: nothing. On another item: select that one. Elsewhere: deselect. | On the selected item: starts a drag (buzz). Elsewhere: "Before your changes". | On the selected item: move it. Elsewhere: nothing (no style swipe while something is selected). | On the selected item: move it. Elsewhere: nothing. | On the selected item: size and turn it |
| **A card open** (except Text and Custom) | Play / pause | "Before your changes" | Nothing | Nothing (only the card's handle closes the card) | nothing |
| **Text card** | On the text: nothing. Elsewhere: hide the keyboard. | — | Move the text | Move the text | Size and turn the text |
| **Captions card** | On a line: Words, at that line | — | — | Move the captions up or down (Position) | — |
| **Cutout card, Custom tab** | "+ Keep" / "− Remove" point, where supported | — | Draw the box | Draw the box | nothing |

Rules behind the table:
- The video's own swipes (style, view change) work only when nothing is selected and no card is open.
- Items can't be dragged in the preview view.
- While a card is open, a swipe on the video never closes it.
- Hold always means "before your changes", except on a selected item.

---

## 4. Feel

**Motion.** All durations are measured from Edits frames, rounded; the easing curves are my choice, picked to match the settled look in the frames.

| What | Duration | Easing | What moves with it |
|---|---|---|---|
| Preview → edit (finger-driven, then settles) | 320 ms after release | emphasized decelerate `(0.05, 0.7, 0.1, 1)` | video size and corners; transport + filmstrip slide up together; top bar fades in; tray rises; rows grow around the clips row. The playhead stays put horizontally. |
| Edit → preview | 280 ms | emphasized accelerate `(0.3, 0, 0.8, 0.15)` | the same, reversed |
| Card rises | 260 ms | emphasized decelerate | the top bar, tray and rows fade out in 120 ms. The video moves into the top bar's space (and shrinks for M, or pans for K) in step. |
| Card closes | 200 ms | emphasized accelerate | the video returns; the top bar and rows fade in over the last 120 ms; the new or edited block flashes its selection |
| Card sub-page | 200 ms | standard `(0.2, 0, 0, 1)` | content slides sideways 24 dp + fade |
| Tab change | 150 ms | standard | the underline slides; content cross-fades |
| Select / deselect | instant (≤ 1 frame) for the outline; 120 ms cross-fade of the row | standard | the tray row swaps (Edits r1 1:17 is instant) |
| Clip reorder starts | 160 ms | standard | clips shrink to equal squares; they grow back on drop |
| Eye / speaker | instant on the video; 150 ms dim of the row | linear | |
| Snap of a dragged block | the block jumps to the snap point (no animation); the guide line fades in over 80 ms | | |

There's no bounce or overshoot anywhere. While anything animates, the video keeps playing; animations are drawn in `graphicsLayer` so the player isn't laid out again each frame.

**Haptics** (Compose `HapticFeedbackType`). None of this is seen in Edits; it's our choice.
- **LongPress** when a hold starts a drag (a block, a clip reorder, a selected item on the video).
- **TextHandleMove** on each snap: a block to a cut, the playhead or an edge; text to a centre or level guide; a dial to 0, 1× or the middle; the playhead to a cut when scrubbing slowly. Keep today's rule that a fast drag passes through snaps without buzzing.
- **Confirm** when a long job finishes (cutout found, followed, voice captions written) on API 30+. Older phones get a single LongPress.
- None on ordinary taps.

**How selection is shown:**
- A 2 dp yellow-white outline on the item on the video (Keppo's accent colour, not Edits' yellow).
- A 2 dp frame and 16 dp-wide trim handles on the block, with their 48 dp touch area outside the block.
- The row's ‹ and the item's name as the row's first label ("‹ Text").

**Cards:**
- 18 dp top corners on the surface colour.
- No scrim over the video, because the video must stay bright to judge the edit.
- Swipe down closes. The card follows the finger and closes past 96 dp, else springs back in 200 ms.
- Long lists scroll inside the card; the header and tabs never scroll away.

**Keyboard:** see §3.7. The keyboard never covers the card's tabs or the text being typed, the video never jumps when the keyboard comes or goes, and its height is remembered so the first open doesn't jump either.

---

## 5. Every current feature, and where it lives now

*(new)* marks a tool today's code doesn't have.

| Today | New place | Change |
|---|---|---|
| Style tool › Styles (`StylePicker`) | Style card › Styles | separate picker → card |
| Swipe the video for the next style | the same, with nothing selected, in both views (§3.9) | kept |
| Style › Transitions › Choose / None | Style card › Transitions: Studio's / Plain cuts + Length | 3 levels → 1 card |
| Transition kind for one cut (clip › Look › Transition) | tap the cut's square → Transition card, "Same on every cut" | **one home** for kinds |
| Filters tool (`FilterPanel`) | Filters card | inline panel → card |
| Style › Filter (in the nothing-selected tree) | — | **removed** (duplicate of Filters) |
| Captions › Look / Add a line / Hide | Captions card (Style… Words, "+ Line"); hide = row eye only | Hide tool and caption-row "Hide all" **removed** |
| Captions word highlighting, band, English under Hinglish | Captions card › Style | kept |
| Drag the captions up or down on the video | Captions card › Position, or drag while that card is open | moved inside the card (§3.9) |
| Tap words on the video | opens Captions card › Words on that line | dialog → card |
| New caption / Edit caption dialogs | Captions card › Words | **removed** |
| Caption › Time (±200 ms) | drag the line's edges | nudge **removed** |
| Text tool → `TextComposer` | Text tool → new text + Text card on Type | full-screen overlay **removed** |
| Text card (Type, Font, Colour, Effects, Background, Animation, Align) | Text card: Type, Font, Colour, Background, Effects (+ Opacity), Animation, Align | Type now types in place |
| "Apply to track" | "Same for every text" | renamed |
| Selected text: Edit, Transform, Opacity, Words, Time, More › Hide/Delete | Edit · Transform · Duplicate *(new)* · Hide · Delete | Opacity and Words fold into Edit; Time → handles |
| Transform card (precision dials) | Transform card | kept |
| Text › Effects › Behind the rider | Cutout card › Text behind; person icon on the text block | moved (decided) |
| Overlays tool (Live, Ride cards, Details, Callouts, Title & stats, Use for new) | Overlays card, thumbnails; Live/Details/Title are Reel-wide switches, not blocks | kept |
| The style's graphics suggestion on the video ("Add the dash? Add ✕") | Ask card › Studio suggests (Add / Keep as is) | moved off the video |
| Add › Overlay | — | **removed** (duplicate) |
| Selected sticker/overlay: Change, Design, Size ›, Time ›, More › | Design · Transform · Duplicate · Hide · Delete | Size → Transform; Time → handles |
| Old emoji stickers (`StickersSheet`) | still show and can be selected and deleted; no way to add | sheet **removed** (stickers dropped on purpose) |
| Old redline tags (`plan.redlines`) | still show on the ruler and can be deleted; no way to add | Tag redline **removed** |
| Adjust tool (6 tabs, presets row; reopens the whole-Reel block) | Adjust card, Presets as a tab; **makes a new block from the playhead**, "Whole Reel" in the header | changed (owner question 5) |
| Add › Adjustment | — (the tray's Adjust now makes new blocks) | **removed** |
| Adjust block: Edit, Time ›, More › Duplicate/Hide/Delete | Edit · Duplicate · Hide · Delete | Time → handles |
| Clip › Look › Colour (`LookPanel`) presets | Adjust card on the clip › Presets | **merged**; old `ClipColor` still rendered; its colour values no longer written (`look` still is) |
| Clip › Look › Style on / off (`ClipColor.look`) | Adjust card on a clip › "Style's colour" switch | moved |
| Clip › Look › Apply to all (`ClipTools.colorAll`) | Adjust card on a clip › "Every clip" | moved |
| Clip › Look › Adjust | clip row › Adjust | kept |
| Cutout tool / clip › Look › Cutout (a clip setting) | Cutout card → **Cutout layer** on its own row | now a timeline layer |
| Cutout Auto / Custom / Background / Text behind, "Every clip" | Cutout card tabs | kept; Custom draws on the video above the card |
| Sound tool tree (tabs, Mixer, Duck, Music, More › Detach) | Sound card (Volume, Ducking, Fades, Voice & engine, Add) | tree **removed** |
| `MixerSheet` (levels, mute, solo, clean voice, + Music, + Voice-over) | Sound card; mute = speaker icons; clean voice in Volume | sheet **removed**; **solo dropped** |
| Tap a voice-over take or the old music block (opened the Mixer) | selects it: `TimelinePick.Take` / `.Music` *(new)* | no save change |
| Tap a "No engine sound" block (opened the Mixer) | toast | — |
| "Add sound" sheet | Sound card › Add | sheet **removed** |
| Voice & engine level lines with eases | Sound card › Voice & engine; points also drawn on the rows | kept: **the one volume-over-time editor** |
| Clip volume line, Dip / Full here (`seg.curve`) | — (Voice & engine lines instead); old points still play, "Remove" offered | editor **removed** (owner question 4) |
| Sound item volume line (`AudioItem.curve`) | — (Voice & engine lines instead) | editor **removed** (owner question 4) |
| Track fades (Sound › Fades, Reel start/end) | Sound card › Fades: each sound at its own edges (clip and engine sound: the Reel's edges) | kept and widened: **the one fades editor** |
| Sound item fades (`AudioItem.fadeInMs/Out`, shape) | Sound card › Fades, per sound | moved into the one fades editor |
| Engine mic row, horn/bump marks + sheet | Engine row; tap a mark → Horn card | sheet → card |
| Voice tool (`VoicePanel`) | Voice card | inline panel → card |
| Voice-over automatic captions | Voice card switch "Write captions from it" | kept |
| Selected sound: Volume ›, Fades ›, Time ›, More › Delete | Volume · Sound card · Delete | fades go to the Sound card; Time → drag/handles |
| Sound rows show / hide (`soundRowsOpen`) | "▾ Sound · 3" fold row under the clips | kept |
| Clip › Trim panel (handles, jump cuts, speech blocks, Use all) | handles on the timeline; Pauses card (with speech blocks); Use all in the row | panel split into handles + card |
| Remove pauses / jump cuts ("Studio suggests" sheet, per-clip "Cut all") | clip row › Pauses, "Every clip" in its header; Ask links to it | **one home**; top-bar pill **removed**; Keep kept |
| Amber jump-cut marks, story section labels on clips | kept on the clip blocks | kept |
| Clip › Speed (steady, ramps, curve points) | clip row › Speed card (Steady · Curve) | kept |
| Freeze frame (clip, More › Edit, Add) | clip row › Freeze only | Add's copy **removed** |
| Reverse | clip row › Reverse (a cutout on that clip is hidden, with Undo) | kept |
| Crop / frame shapes, rotate, mirror, push-in, punch-in (`CropPanel`) | clip row › Crop card | kept |
| Clip volume level, mute, detach | clip row › Volume card (level, Mute); Detach sound in the row | kept |
| Arrange › Move left/right | hold-and-drag the clip (clips shrink to squares) | buttons **removed** (decided) |
| Several clips: Move left / right | drag the group when the clips are side by side | changed |
| Arrange › Earlier / Later part | clip row › Slip (dial) | kept, as a dial |
| Replace clip (`AddWhat.REPLACE` dialog) | clip row › Replace → Add card › Clips "Replace clip 3" | dialog → card |
| Select more | clip row › Select more | kept |
| Copy › Duplicate / Copy look / Paste look / Save clip | clip row, flat | kept |
| Delete clip | pinned at the right end of the clip row | kept |
| Split (transport ✂ and frozen-clip leaf) | clip row › Split (phase 6); transport ✂ stays until then | ✂ **removed in phase 6** |
| Video on top: Place ›, Size ›, Shape, Motion ›, Time ›, Opacity, Frame, Hide, Volume, Delete | Place · Transform · Shape · Frame · Opacity · Volume · Adjust · Hide · Delete; ◆ for movement | levels flattened |
| Add › Clip / Video on top (dialog) | Add card › Clips / Over the video | dialog → card |
| "Add videos" sheet (+ end of clips) | the + at the end of the clips opens Add card › Clips | sheet **removed** |
| Markers (Add › Marker) | Add card › Marker; select (48 dp touch) › Delete | kept |
| Safe zones (⋯ menu, More) | Reel card › Safe zones | moved |
| Quality (⋯ menu) | Reel card › Quality | moved |
| History (⋯ menu) | Reel card › History; hold ↶ | moved |
| Undo / redo, 2- and 3-finger taps | transport ↶ ↷; gestures kept | kept |
| ‹ › frame step (transport) | Sound › Voice & engine keeps its own | removed from transport |
| ⛶ Bigger video / swipe down to the big preview | the preview view (§3.1) | replaced |
| Swipe down on the big preview closes the editor | — | **removed** (it lost the video too easily) |
| Hold the video: before your changes | kept, both views (§3.9) | kept |
| Ask Studio bar (always on) | ✦ Ask in the tray + pill in the preview view → Ask card | moved |
| Tool search (🔍) | 🔍 in the top bar → search card, tools only | kept, re-indexed |
| Hint paragraph under the tray | a one-time line in each card | **removed** |
| Timeline height handle | — (the card system and the two views decide the height) | **removed** |
| Speed and ride moments row | kept under the clips | kept |
| Eye / speaker on rows | kept, 48 dp targets, whole row | kept |
| Snapping with a buzz (blocks, text) | kept, plus guide lines (our addition) | kept |
| Post | top bar (and the preview view, open question 2) | kept |

---

## 6. Build phases

Each phase leaves the app working and could ship as a test APK. They're ordered from least to most risky. **The made video doesn't change until phase 7**: phases 1–6 are editor-only (S5), except two additions that only act once the rider uses them: phase 3b's fades on takes and the old music track (N2), and phase 4's `hidden` check for a cutout. Old Reels render the same throughout.

Every phase:
- Unit tests where the logic is pure: the panel state machine, cutout ranges in `TimelineEdits`/`Cutouts`, the tool search index, adjust-block creation.
- `./gradlew lint test`.
- A test APK only when the owner asks.
- A phone test that includes **one TalkBack pass** over whatever changed (labels on icons, eyes and tools).

### Phase 1a: split `TimelineEditor.kt` into files (no logic change)
- Move the preview, the timeline, the tray and rows, and the cards into their own files. Bodies move unchanged: no renames, no behaviour edits.
- Check with a diff that every function body is the same before and after.
- At 3,595 lines in one composable, the file is why tools keep getting doubled.
- **Test:** a full pass of today's editor on the phone. Nothing should differ.

### Phase 1b: one "what's open" state, today's surfaces kept
- Replace about 15 flags (`card`, `cutoutTab`, `soundCard`, `adjustOpen`, `captionsOpen`, `overlaysTab`, `cutAt`, `filterOpen`, `voiceOn`, `clipTab`, `typing`, `mixer`, `soundOpen`, `adding`, `styleOpen`…) with one `EditorPanel?` sealed type plus a tab:
  - Style, Text(id), Captions(line?), Overlays, Sound, Voice, Filters, Adjust(target), Cutout(clip), Add(mode), Reel, Ask, Search.
  - Speed(clip), Volume(target), Crop(clip), Pauses(clip), Slip(clip), Transform(id), Place(id), Opacity(id), Transition(cut), Horn(mark).
- Each panel still opens today's sheet, panel or card.
- **Test:** every tool still opens what it did; only one thing is ever open; rotate with something open and come back; the back button closes things in order.

### Phase 1c: `EditorCard`
- Build the one card component (§3.4: S/M/K heights, the header or K's headerless form, tabs, sub-pages, ✓, swipe down, the motion, the scrub bar, the top bar hiding, the video moving and panning).
- Point today's `HalfCard` callers at it.
- **Test:** each existing card opens and closes with the new motion; the video stays visible and playing; scrub with a card open; a K card on a 360 × 640 dp phone (or the smallest emulator profile) shows the video 216 dp wide (the larger of the edit-view size and 60% of the width, §3.4).

### Phase 2: the two views and a quiet frame
- Preview view (§3.1), with the finger-driven move (§3.3): transport and filmstrip as one shared element, playhead fixed horizontally.
- The new video gesture detector, with direction lock and the §3.9 table.
- The new top bar: ✕, the Reel card replaces ⋯, suggestions move to Ask, plus the transport row.
- The hint paragraph, ⛶ and the frame steps go. **The ✂ stays** (it's the only Split for a normal clip until phase 6).
- Swipe-down no longer closes the editor.
- Ask moves into the tray and the preview pill.
- **Test:**
  - Open a Reel: it opens in the preview view.
  - Drag ⌃ Edit halfway and let go: it springs back. Then drag fully.
  - Scrub in both views. Swipe styles in both views. A diagonal swipe picks one direction.
  - Hold to compare.
  - Swipe up starting on the captions: it goes to the edit view and doesn't move the captions.
  - Play while switching views: no stutter.
  - The system back order. Split a clip with ✂.

### Phase 3a: every sound selectable (before the Mixer goes)
- `TimelinePick.Take(i)` and `TimelinePick.Music` with their rows (§3.6). Both are already saved in `ReelProject`, so no save-format change.
- The "No engine sound" block shows a toast.
- **Test:** select a take and delete it, then Undo; select the old music and replace it; tap the gap block.

### Phase 3b: one tray, every tool a card
- Style, Filters, Voice, Add (with Replace) and Reel become cards. Search becomes a card.
- Owner questions 4 and 5 are answered (3 Dec): per-item volume lines with the timeline visible under the card; tray Adjust makes new blocks.
- The Sound card absorbs the Mixer and the Add sound sheet, and Solo goes. It's now the only editor for fades (each sound at its own edges, N2) and the voice and engine lines. The other volume-line editors are removed; existing values keep playing.
- **The Pauses card is built here (N1):** this clip's suggested cuts (Play / Keep / Cut), Remove pauses, speech blocks, and "Every clip" for the whole-Reel list with Cut all (today's Studio suggests sheet, `TimelineEditor.kt:2257-2290`). Until phase 6 it opens from the Ask links and from the old clip tree's Trim leaf, so the Reel-wide cuts never disappear.
- Studio suggests moves into Ask, including the style's graphics suggestion.
- The tray's Adjust makes new blocks (M9).
- The `tabTree` parents go.
- Tool search is re-indexed.
- **Test:**
  - Each tray item opens one card at the right height with the video visible; nothing opens a second row or a sheet.
  - Sound volume on two ticked tracks at once.
  - Record a voice-over and see it captioned.
  - The Add flows: phone picker, ride search, Replace.
  - History from hold ↶.
  - Adjust from the tray at 0:05 makes "Adjust 2" from 0:05; "Whole Reel" stretches it.
  - All styles and back keeps undo.
  - An old Reel with item fades or Reel-edge fades sounds the same.
  - Fade out a song that starts at 0:08, and fade in a voice-over take.
  - From Ask, "3 pauses to cut ›" opens Pauses; Every clip → Cut all.

### Phase 4: the cutout row (whole clips, the cheap half, right after 3b)
- `TimelinePick.Cutout(clipIndex)`: a Cutout row showing today's whole-clip cutouts, with select, the row eye and Hide (a `hidden` field, one renderer check), Delete, and Edit (opens the Cutout card).
- Cutout is greyed out on frozen and reversed clips. Reverse hides the cutout, with a toast.
- **Test:**
  - Auto on a night clip, a visor clip and a full-body clip. Auto is still untested on real clips, so this is the first real check.
  - The row appears. Hide the row and confirm the made video matches. Delete, then Undo.
  - Reverse a clip that has a cutout.

### Phase 5: text one way
- Text tool = a new text + the Text card on Type with the keyboard: the K card, Same for every text and Done in the top bar, the size edge slider, the drag readout, snap guides on the video, and the video panned above the card.
- `TextComposer` and the text/caption `AlertDialog`s are deleted. Captions › Words types in place; Position is the only caption drag.
- **Test:**
  - Add text and type Hinglish.
  - Switch to Font with the keyboard up: the video doesn't jump.
  - Drag and pinch on the video while the card is open; snap to centre (buzz); Done selects it.
  - Edit it again from the row. Empty text + Done leaves nothing behind.
  - Fix a caption word by tapping it on the video.
  - On a 5.5" phone with the keyboard up, the video is still large and the text sits above the card.
  - Close by swiping the tab row.

### Phase 6: flat rows for selected items
- `toolTree` becomes flat rows (§3.6), with Delete pinned at the right end.
- **Split moves into the clip row, and the transport ✂ goes, in this same phase (M1).**
- The clip panels (Speed, Crop, Look) become cards. The Trim panel's last role (handles) moves to the timeline; Pauses, built in 3b, moves into the clip row. Look merges into the clip's Adjust card: presets, Style's colour, Every clip. `ClipColor` is still read and rendered; only its colour values stop being written (`look` stays).
- "Time" nudges go: edges are trimmed with outside handles everywhere. Markers get 48 dp touch.
- Hold-and-drag reorders clips, with clips shrinking to squares. Group drag for side-by-side clips.
- Tap a cut's square for its transition. ◆ for video-on-top movement points.
- Duplicate for text *(new)*. Rows become 44 dp with 48 dp touch; the tray goes to 56 dp items.
- **Test:**
  - No row has a sub-row.
  - Trim text, overlay, sound and adjust blocks by the handles with snaps, including a 0.5 s caption.
  - Reorder three clips by dragging, at high zoom.
  - Split a clip from the row.
  - Speed curve. Crop shapes. Pauses "Every clip".
  - Transform dials click at 1×, 0° and the middle.
  - Delete is pinned. With one thumb, reach every tool.
  - An old Reel with a "Warm" clip look renders the same as before.

### Phase 7: cutout ranges (the render change)
- `fromMs` / `toMs` on `Cutout`, in source time, clamped on every edit (§3.6).
- `skipBehind` becomes a per-frame test, and so do the background change and the rider pass, in `StudioRenderer` (near l.110 and l.487–527) and in `ReelOverlay`.
- Trim handles on cutout blocks. Custom draws on the video above an S-height card.
- **Test:**
  - Trim a cutout to 2 s with a title behind the rider. Check the saved video frame by frame at the edge.
  - Speed the clip up 2×: the cutout still covers the same moment.
  - Slip and trim the clip; split it and both halves keep their part.
  - Delete the clip and the cutout goes.
  - Custom box + Follow it.

### Phase 8 (later, behind a switch): cutouts made by the style
- A style can say "title behind the rider on the hook".
- Studio runs Auto on the hook clip after the Reel is made, and offers the result in **Studio suggests** ("Put the title behind you?"), or applies it on its own if the owner chooses that in open question 3.
- **Test:** across 10 real rides, how often Auto finds the rider well enough.

#### Phase 8, part 2: Audio FX (decided 3 Dec)
The owner wants real control over sound: everything manual, with sliders; anything found automatically is only marked for the rider to decide. No mic sync.

**Where:** a new **Audio FX** tab in the Sound card, for the selected sound (clip, take, engine, music, detached sound). Not "Sound FX": in Edits and CapCut that is a sound-effects library, which we don't add. The tab is a list of rows, each with an on switch; tapping a row opens its controls inside the card (‹ back, P5).
1. **Noise:** amount 0–100 %; "Learn from here" (mark a quiet stretch).
2. **Wind:** low-cut (off / 80 / 120 / 180 Hz) and a gust tamer (a fast compressor on the lows only), amount.
3. **Voice ↔ Background:** two levels, so the rider picks how much engine stays under the voice.
4. **EQ:** presets Helmet voice, Clear voice, Engine weight, Exhaust, Phone mic; a 5-band curve to drag.
5. **Even out** (compressor, amount) and **Soften S** (de-esser, amount).
6. **Fix a sound:** a zoomable waveform and spectrogram of the sound; horns found are marked (today's horn finder, `EngineNoises`, run on every sound); a box can be drawn round any sound. Each: Keep / Lower by X dB / Fill from around. The card says plainly that a horn over speech can't be taken out cleanly.
- On the card: **Hold to hear the original**, **Every clip**, a **level meter** that warns when sound distorts.
- Reel-wide (Sound card header): **Loudness: Ready for Reels** (−14 LUFS) with a limiter so peaks never distort.

**How:**
- `SoundFx` (per sound, saved with it; default off, so old Reels sound the same). Fix-a-sound boxes are in source time, so trims, speed, splits and slips keep them.
- **One chain, two places:** low-cut, gust tamer, EQ, compressor, de-esser, limiter and the meter are `BaseAudioProcessor`s (like `GainProcessor`, `EngineCleanProcessor`). The renderer adds them per item; the preview gets the same chain through its `AudioSink`, reading the current item's settings live, so a slider is heard at once.
- **Noise and Voice ↔ Background:** DeepFilterNet3 (ONNX, ~8 MB, Apache/MIT; onnxruntime is already in the app for Silero VAD). The first time a recording needs it, a prepared copy is made in the background (progress shown on the clip) holding the original and the separated voice; the sliders mix the two live (background = original − voice). The preview plays that copy's sound with the clip's picture.
- **Fix a sound** is written into the prepared copy (STFT: lower the box, or fill it from the sound either side in time), redone only for the marked stretch.
- **Loudness:** measured on the finished sound at save (BS.1770); if it's off, a sound-only second pass sets it, the video copied as is.

**Build steps (any order):** (a) `SoundFx`, the chain, the light tools, meter, hold-to-compare, Every clip; (b) loudness + limiter; (c) the model, prepared copies, Noise and Voice ↔ Background; (d) waveform zoom, spectrogram, Fix a sound, horns on every sound.

**As built (3 Dec), where it differs:**
- **Preview isn't instant.** Media3 1.5's preview player can't take a per-item processor chain, so clips with Audio FX are made into their own sound file with the export's exact chain (`soundMix(fxClips = true)`) and played on a third player, with those clips muted on the picture player. A change is heard ~1 s later (more for a long clip). Hold: original unmutes the clip and mutes the FX sound.
- Noise uses a spectral noise print (learnt from the marked second, else the quietest part); the model does Voice ↔ Background. Prepared copies (cache/audiofx) are made in the tab's background with progress, and again before export if missing.
- Low cut is a slider (0–300 Hz) rather than steps.
- Ready for Reels is a switch at the top of the Audio FX tab (it's Reel-wide).
- Music (the Reel's track and songs on rows) gets Wind, EQ, Even out and Soften S only.

**Test:** settings survive save/load, split, speed, slip; preview and saved video match (same processors); EQ/compressor/limiter maths on test tones; a 2 kHz tone boxed and lowered by 12 dB; loudness lands within 1 LU of −14; an old Reel renders byte-for-byte the same sound. On the phone: a windy helmet clip, a horn over engine, a horn over speech, a 60 s clip's prepared copy time.

---

## 7. Open questions for the owner

**Decided here, no longer questions** (the owner asked for calls to be made, 2 Dec):
- Reorder clips by hold-and-drag only.
- Drop the ±0.5 s time buttons for handles.
- Drop Solo.
- No sound effects in this redesign.
- Text behind the rider stays a per-text switch, shown with a person icon.
- Every Studio suggestion lives in the Ask card.
- Takes become selectable without a save-format change.

**Owner's answers (3 Dec):**
- Q1: the editor **opens on the timeline** (edit view), not the big preview.
- Q2: no Post in the editor. A **Save** button saves and goes back to the previous screen (the Studio page), which has the Post button.
- Q3: style-made cutouts are offered in Studio suggests, as recommended.
- Q5: **yes**: tray Adjust makes a new numbered block from the playhead; "Whole Reel" in the header.
- Q4: **volume lines live on each item only** (clip, voice take, music, the engine sound under each clip). No whole-Reel voice/engine lines: their points are split onto the items once. Tray › Sound with nothing selected selects the clip under the playhead and opens its Sound card; a selected item's Volume opens the same card. Points move with their item. Ducking, Reel-edge fades and "Every clip" stay whole-Reel.
- **Per-clip cards keep a short timeline visible** (video on top, the clip and sound rows in the middle, the card at the bottom). Tapping another item moves the open card to it without closing. This applies to Sound, Cutout and Adjust on a clip, and any other per-item card.
- Q1 consequence for phase 2: the editor opens in the edit view; the big preview is one swipe/tap away. Q2 consequence: the top bar's right action is **Save** (saves, goes back to the Studio page with Post); no Post in the editor.

**Still for the owner** (3b is built on the recommendations to 4 and 5, so it waits for your answer to both):
1. **Where does the editor open: the big preview or the timeline?** *Recommendation: the big preview.* Most riders change little; they should see their Reel first, and one swipe up gets them to the tools.
2. **Should Post show in the big preview?** Edits hides everything there. *Recommendation: yes, a small Post at the top right,* because "watch it, then post it" is the common path and it shouldn't need a trip to the timeline.
3. **Style-made cutouts: apply them on their own, or offer them?** *Recommendation: offer them in Studio suggests until Auto has been checked on real clips (phase 4),* then decide.
4. **Confirm before phase 3b: which volume-over-time editor stays?** Today the same sound can be shaped by the Sound card's Voice & engine lines *and* by per-clip or per-sound volume lines. *Recommendation: keep only the Voice & engine lines* (what you asked for on 2 Dec). Existing per-clip points keep playing and can be removed, but not edited.
5. **Confirm before phase 3b: what should Adjust in the tray make?** Today it always reopens the one whole-Reel grade. *Recommendation: a new numbered block from the playhead, as in Edits,* which is the whole Reel when the playhead is at 0, with "Whole Reel" one tap away. This is the only way to grade part of the Reel once Add › Adjustment goes.

---

## Appendix: Edits frame index used above

| Moment | Recording, time |
|---|---|
| Edit view, nothing selected | r1 0:00; r2 0:12 |
| Preview view ("⌃ Edit") | r2 0:00–0:08 |
| Preview → edit, abandoned drag | r2 0:08.6–0:09.5 |
| Preview → edit, completed | r2 0:09.9–0:10.4 |
| Edit → preview | r2 0:10.55–0:11.0 |
| Adjust card opens | r1 0:02.6–0:02.9 |
| Adjust tabs (Adjust, WB, HSL, Style, Wheels, Curves) | r1 0:03–0:40 |
| Adjust card closes, "Adjust 1" block selected | r1 0:41.4–0:42 |
| Tray scrolled (Audio … Sound FX, Cutout, Sticker, Paste) | r1 0:43–0:49 |
| Sound FX tall card | r1 0:49.6–1:11 |
| Clip selected, flat row | r1 1:17–2:13 |
| Cutout Auto/Custom menu | r1 1:24.8 |
| Cutouts full sheet, select, track | r1 1:25.7–2:04 |
| Cutouts sheet dragged down | r1 2:04.9–2:05.7 |
| Eye / speaker toggles | r1 2:24–2:28 |
| Timeline pinch zoom | r2 0:21–0:35 |
| Text tool → placeholder + card + keyboard | r2 0:52.3–0:53.0 |
| Text tabs: Font, Colour, Animation, Effects, Background | r2 1:05–2:16 |
| Text dragged/pinched with readout and guide lines | r2 1:34–2:10 |
| Background sub-page "‹ Accent ✓" | r2 1:56; 2:00–2:03 |
| Text Done → text selected, its row | r2 2:22.9–2:24 |
