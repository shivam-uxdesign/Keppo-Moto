# Review of the Reel editor redesign plan

Review of `docs/plans/editor-redesign-plan.md`, 3 Dec 2026. It is checked against the brief, the owner's words (`user_words.txt`), the two screenshots of today's editor, the frames of the two Edits recordings, and the code in `app/src/main/java/com/ridetrack/app/studio/`.

How evidence is cited:
- **Frames:** paths are inside the session scratchpad's `redesign-frames/` folder. `r1`/`r2` and a time point to a frame on the contact sheets (`r1-sheet1s/`, `r2-sheet1s/`, one frame per second) or to the 8-per-second strips (`fine/`). No new frames were needed.
- **Code:** `file:line`, in the studio folder.

**Overall:** the direction is right, and most of the plan is careful and buildable. The main ideas hold up: one tray, one card component, selected-item rows with no sub-rows, Text typed in one place, and Cutout as a row. Nine things block the build, though:
- a phase order that removes Split from ordinary clips for three phases;
- sound blocks that will lead nowhere once the Mixer goes;
- several "second ways" still in the plan;
- a typing layout that leaves a thumbnail-sized video on small phones;
- an anchor claim the frames contradict;
- no gesture map for the video;
- a few features that exist in code but are lost;
- an undefined clock for the cutout range;
- no way left to add a second adjustment block.

---

## Must fix

### M1. Phases 2 to 4 leave ordinary clips with no way to Split
- **What's wrong:** phase 2 removes the ✂ from the transport row. But today that ✂ is the *only* Split for a normal clip: the clip tree offers Split only for a frozen still and shows Trim otherwise. The flat clip row that brings Split back only arrives in phase 5, so the test APKs from phases 2, 3 and 4 can't split a clip.
- **Evidence:** `TimelineEditor.kt:1049` (the transport ✂, the only `TimelineEdits.split` for clips); `TimelineEditor.kt:1650` (`if (seg?.still == null) "Trim" else "Split"`); `EditorTrim.kt` (no split in the Trim panel).
- **Fix:** keep the transport ✂ until phase 5 and remove it in the same phase that adds Split to the flat clip row. Or add a Split leaf to today's clip tree in phase 2.

### M2. Voice-over takes and the old music track can't be selected, and their only destination is the Mixer the plan removes
- **What's wrong:**
  - The plan's "Sound" row in 3.6 (Volume · Fades · Split · Duplicate · Hide · Delete) and "Closing [Voice] selects the newest take" both assume every sound is a selectable timeline item.
  - In the code, voice-over takes (`s.takes`, kept in the view-model state, not in the plan) and the older single music track (`s.musicUri`) have no `TimelinePick`. Tapping their blocks opens the Mixer, and so do the "No engine sound for this clip" blocks.
  - Phase 3 deletes the Mixer, so these blocks become dead taps, and voice-over loses volume, fades and delete everywhere except the Voice card.
- **Evidence:** `Timeline.kt:6-18` (no pick for takes or `musicUri`); `TimelineEditor.kt:1475-1481` (`onClick = { mixer = true }`); `TimelineEditor.kt:1445` (engine gap blocks → mixer).
- **Fix:**
  - Add a phase step *before* the Mixer goes: make voice-over takes and `musicUri` real `AudioItem`s in the plan, or give them a `TimelinePick.Take` / `TimelinePick.Music`.
  - Describe the save-format change and how old Reels load.
  - Say what tapping the "No engine sound" block does: nothing, or a toast.

### M3. The plan still has second ways to do the same edit (the hard rule)
- **What's wrong:** the plan states "one way" (3.0) but keeps these:
  1. **Volume over time, twice, for the same audio.**
     - The rider's voice (Mic 1, which is the clips' own sound) gets a level line in Sound › Voice & engine (`plan.sound.lines[VOICE]`), and also a per-clip volume line in the clip's Volume card (`seg.curve`).
     - The engine gets the Voice & engine line, and also the selected engine sound's Volume card line (`AudioItem.curve`).
     - Two sets of ◆ points multiply on the same sound, and a rider can't tell which one is shaping it.
  2. **Fades, twice.** Sound › Fades sets track fades (`SoundShape.fadeIn/fadeOut` per kind). The selected sound's Fades card sets item fades (`AudioItem.fadeInMs/fadeOutMs`). Music with one item gets both.
  3. **Hide all captions, twice.** 3.5.4 says "only the eye on the Captions row", but the Caption line row in 3.6 lists "Hide all". The plan contradicts itself.
  4. **Jump cuts, twice.** The clip row's Pauses card ("Studio suggests" for this clip, "Cut all") and the Ask card's "Studio suggests" (every clip) apply the same `EditSuggestions` cuts.
  5. **Freeze frame, twice.** Clip row › Freeze and Add › More › Freeze frame both call `vm.freeze()` at the playhead. The plan admits this in its section 5 table.
  6. **Every cut's transition, twice.** Style › Transitions sets every cut, and so does "Same on every cut" in the per-cut Transition card.
- **Evidence:**
  - `EditorSoundCard.kt:54, 161-200` (Voice & engine lines on the Reel's clock).
  - `TimelineEditor.kt:1663-1675` (clip volume line, Dip/Full here) and `1756-1769` (sound item volume line).
  - `TimelineEditor.kt:1779-1786` (item fades).
  - `EditorSoundCard.kt:145-148` (track fades).
  - `TimelineEditor.kt:1806` (caption Hide all).
  - `EditorTrim.kt` + `TimelineEditor.kt:2152` (per-clip cut all) and `2257` (Studio suggests sheet).
  - `TimelineEditor.kt:1540, 1614, 1690` (freeze ×3 today).
- **Fix:** decide one home for each and write it into the plan and the feature table.
  1. **Volume over time:** keep the Sound card's Voice & engine lines (they're what the owner asked about on 2 Dec: "a timeline preview where each point is"). Drop the per-clip and per-engine-item volume lines. Convert existing points on open, or keep reading them but give them no editor. The clip's Volume card keeps only a level and Mute.
  2. **Fades:** keep item fades on the selected sound. Sound › Fades applies them to every item of the ticked tracks, writing the same `AudioItem` fields. Retire `SoundShape` fades.
  3. **Hide all captions:** remove "Hide all" from the caption row.
  4. **Jump cuts:** keep them in one place. Either the clip's Pauses card, with the Ask card linking to it ("3 pauses: show me" selects the clip and opens Pauses), or the Ask card only.
  5. **Freeze frame:** remove it from Add, since a clip is always under the playhead.
  6. **Transitions:** Style › Transitions keeps only "Studio's / Plain cuts" and Length. Kinds are set per cut, with "Same on every cut" there.

### M4. Typing cards shrink the video to a thumbnail on small phones; Edits does the opposite
- **What's wrong:** 3.0 and 3.4 say "a card never covers the video", and the K card (card + keyboard) shrinks the video into what's left.
  - On a 360 × 640 dp phone that leaves 640 − 24 (status bar) − 56 (top bar) − about 160 (handle, header, tabs, text field) − about 250 (keyboard) ≈ **150 dp of height**, a 9:16 video about **84 dp wide**. On a 411 × 891 dp phone it's about 197 dp wide.
  - The plan's own phase 4 test ("a small phone with the keyboard up still shows the text") would fail.
- **What Edits does instead:** it keeps the video at its edit-view size, uses the top bar's space ("Apply to track / Done" over the video), and lets the card cover the video's lower part. When the text being edited sits low, it **slides the video up** so the text stays above the card.
  - At r2 0:48 the title "Bike Sound" sits at y≈187 of 645. At 0:53 (card + keyboard) it's still at 187, and the card covers the video's bottom.
  - At 1:01–1:29 the new text sits low and the whole video has moved up by about 50 px ("Bike Sound" at y≈138), with its bottom under the card.
  - Frames: `r2-sheet1s/s05.png`, `s06.png`, `s08.png`.
- **Fix:**
  - For K cards, keep the video at a floor of at least 60% of the screen's width.
  - Let the card overlap the video's bottom, and pan the video so the selected item's box stays visible above the card.
  - Also drop the 48 dp header row in K cards, as Edits does: its text card is tabs, then the field, with no title or ✓ row (r2 0:53). Done lives in the top bar.
  - Keep "never covers" for S and M cards only.

### M5. "The filmstrip doesn't move" is contradicted by the frames and by the plan's own layout
- **What's wrong:** P1 and 3.3 say the filmstrip row and playhead stay put between the two views, and 3.3 builds the motion on that.
  - **The frames:** in Edits the filmstrip and the transport row **slide up** as the tray rises beneath them. Preview view: transport at y≈528 of 645 and filmstrip at y≈595 (r2 0:00–0:08). Edit view: transport at y≈405 and filmstrip at y≈519 (r2 0:10–0:12). That's a move of about 12% of the screen (about 100 dp), visible frame by frame in `fine/r2_preview_to_edit_b.png` (+9.0 s, 0.875 → 1.125).
  - **The plan's own layout:** the preview view (3.1) has only the 48 dp Ask pill under the filmstrip, while the edit view (3.2) needs the tray (64 dp) plus the Clip sound, Engine, Voice-over and Music rows (44 dp each) under the clips. A fixed filmstrip can't fit both.
- **Fix:** make the filmstrip and transport a shared element that moves with `p`, from their preview positions to their edit positions with the same easing. Keep the playhead fixed horizontally, which is the real anchor in the frames. Give the target positions in dp for both views.

### M6. No gesture map for the video, and several gestures collide
- **What's wrong:**
  1. **The new view change and the style swipe share one surface.** "Swipe the video up" (finger-following, with a 0.35 threshold) and "swipe sideways for the next style" are both on the video. Today's `previewGestures` only decides the direction when the finger lifts (`TimelineEditor.kt:2950-2990`), so a finger-following vertical drag needs a new detector that locks direction at touch slop. The plan doesn't say so.
  2. **Captions drag on the video today.** A vertical drag on the caption box moves the captions' height (`TimelineEditor.kt:846-860`). In the preview view, swiping up from the captions area would move the captions instead of going to the edit view, and in the edit view a swipe down could move them instead of going to the preview.
  3. **Swipe down on the video does too many things.** In the edit view it goes to the preview, "first deselects or closes a card" (3.3), and is also how a selected text, overlay or video-on-top is dragged downward. Custom cutout's "Draw a box (drag on the video)" (3.5.10) would close the card mid-drag.
  4. **Hold is ambiguous.** "Hold the video: Before your changes" and hold-to-drag a selected item on the video need a priority rule.
- **Fix:** add a gesture table per state (preview view / edit view, nothing selected / item selected / card open / Custom cutout) for tap, hold, horizontal drag, vertical drag and pinch on the video. Recommended rules:
  - The video's swipes (style, view change) work only with nothing selected and no card open.
  - Items on the video are tappable but not draggable in the preview view.
  - While a card is open, only the card's handle closes it.
  - Lock direction at touch slop.
  - Tap a text, overlay or layer on the video to select it, which the plan never states. In the preview view, that also moves to the edit view.

### M7. Features in today's code the plan loses or doesn't place
- **What's wrong:**
  1. **Replace (clip).** It's listed in the clip row but opens nothing. Today it reuses the Add dialog (`AddWhat.REPLACE`), which the plan deletes. Code: `TimelineEditor.kt:1704`, `2354-2370`.
  2. **The style's graphics suggestion on the video.** "Add the dash? Add ✕" appears for styles like Speedtrap, and nothing is added until tapped. It's not mentioned anywhere. Code: `TimelineEditor.kt:1022-1036`.
  3. **Per-clip "Style on / Style off".** This switch turns the style's colour grade off for one clip (`ClipColor.look`, applied in `StudioRenderer.kt:519`). It's lost when Look is merged into Adjust: the plan maps only the presets. Code: `EditorPanels.kt:381`.
  4. **"Look on every clip."** This is `ClipTools.colorAll`, the Apply-to-all for the clip look. Code: `TimelineEditor.kt:2095`.
- **Fix:**
  1. **Replace:** the clip row's Replace opens the Add card on Clips, titled "Replace clip 3 (same length)".
  2. **Graphics suggestion:** make it a "Studio suggests" item in the Ask card. Or keep it as a dismissible chip on the video after a style change, in both views. Say which.
  3. **Style on / off:** put a "Style's colour" switch in the Adjust card when it targets a clip.
  4. **Look on every clip:** give the clip-target Adjust card an "Every clip" header action.

  Add all four to the section 5 table.

### M8. The cutout layer's range has no defined clock, and the render change is bigger than stated
- **What's wrong:** the cutout layer is the owner's main 3 Dec ask, and phase 6 adds `fromMs` and `toMs` to `Cutout` without saying which clock they use.
  - **Clock:** if they're Reel time, any trim, slip, speed change or move of the clip breaks them. If they're the clip's playing time, a speed change breaks them.
  - **Render change:** the plan says "two checks near l.110 and l.487". But the overlay hides "behind" text for the *whole segment* whenever a cutout exists (`skipBehind = cutTrack != null`, `StudioRenderer.kt:493`). A partial range needs that decided per frame, in the export and in the preview's `ReelOverlay`.
  - **Clips that can't have one:** reversed and frozen clips can't have a cutout at all (`CutoutMasks.fits`, `CutoutMasks.kt:34`), and the plan doesn't say what happens when Reverse is applied to a clip that has one.
- **Fix:**
  - Store the range in **source time** (`clipMs`, like `MaskTrack`), clamped to the clip's in/out on every edit.
  - Say that `skipBehind` becomes a per-frame test.
  - Grey out Cutout on frozen and reversed clips with a one-line reason.
  - Reverse on a clip with a cutout asks first, or hides the cutout layer with a toast.

### M9. No way left to make a second, partial adjustment block
- **What's wrong:** the brief keeps "Adjust (whole Reel, a block on its own track, or one clip)". The plan removes Add › Adjustment as a duplicate. But the tray's Adjust doesn't make a new block: `vm.adjustTarget()` reopens the existing whole-Reel block (`StudioViewModel.kt:1702-1706`; `Adjust.kt:86-88`). After the change, a rider can't grade only 3 seconds unless they Duplicate the whole-Reel block and trim the copy, which nobody will find.
- **What Edits does:** each Adjust makes a new numbered block ("Adjust 1", r1 0:42).
- **Fix:** decide it in the plan. Recommended: the tray's Adjust adds a **new** block from the playhead to the end of the clip under it, selected on close, as in Edits P6. The whole-Reel grade is that block dragged to full length, or Duplicate. Say what happens to the existing whole-Reel block (kept, shown as "Adjust 1").

---

## Should fix

### S1. Claims about Edits that the frames don't support
1. **The yellow lines in P10 are not snap guides.** They are the top and bottom edges of the selected text's box. The text is scaled past the frame's width (2.5×), so the box's sides are off screen. At r2 1:37 both lines are tilted −2°, exactly the text's rotation, which a snap guide wouldn't be. Frame: `r2-sheet1s/s09.png` (1:37–1:47). Keppo can still add snap guides; just don't credit them to Edits.
2. **P3, "the video shrinks a little" with Adjust open.** It doesn't shrink. It moves up into the **top bar's space, and the top bar hides**: compare r1 0:00 (video y 62–390) with 0:03 (37–375). The same happens with Sound FX at r1 0:50. Frames: `r1-sheet1s/s01.png`, `s05.png`.
3. **"Edits puts Delete in the middle (r1 0:42)."** At r1 0:42 Delete is *last* in the Adjust block's row. The middle is the clip row at r1 1:17 (Split, Volume, Speed, Effects, **Delete**, …). Frames: `r1-sheet1s/s04.png`, `s07.png`.
4. **Text card anatomy.** P9 implies the shared header. Edits' text card has no title or ✓ row (r2 0:53), which is what M4's fix relies on.

### S2. Edits behaviour the plan missed
- **The top bar hides while any card is open** (r1 0:03, 0:50), which gives the video about 56 dp. Section 3.4 never says what Keppo's top bar does with a card open. Recommend hiding it for S and M cards too.
- **A sliver of timeline with the playhead stays above the tall Sound FX card** (r1 0:50, `fine/r1_sfx_open.png`). The plan says the video "keeps playing and scrubbing" with any card open (3.0), but only Sound and Cutout have a strip to scrub with. Add a thin scrub strip with the playhead under the transport row for M cards, or drop "scrubbing" from 3.0.
- **Edits' preview view keeps undo/redo, the compare icon and the "+" at the end of the filmstrip** (r2 0:00–0:08). The plan keeps undo/redo but drops "+". Either is fine; say it's a choice.
- **Edits' Cutouts sheet has its own transport and filmstrip,** and plays the mask through with a green progress line (r1 1:56–2:04, `r1-sheet1s/s10.png`, `s11.png`). The plan covers this, which is good. But the half-card Custom canvas is only about 45% of the screen tall at M height. Recommend the card dropping to S while the Custom tab is active, so the box is drawn on a bigger video.

### S3. New features presented as if they already exist
The plan's rows include tools the code doesn't have. Each needs building or dropping, and none is costed in the phases:
- **Split** for text, sound and adjustment blocks: only `TimelineEdits.split` for clips exists (`Timeline.kt:132`).
- **Duplicate** for text and sound, and **Copy** for text. Copy has no Paste anywhere in the plan, so it does nothing.
- **Hide** for one sound: there's no per-item audio `hidden` flag, only the track mix gain.
- **◆ movement points** on text and overlays: only `LayerItem.keys` exists.

Fix: mark each "new" in the section 5 table and put it in a named phase, or cut it. Recommended: drop Copy, and keep ◆ for video-on-top only for now.

### S4. Phase 1 is three risky changes called "no visible change"
Phase 1 does three things at once:
- splits a 3,595-line file;
- replaces about 15 flags with one sealed state;
- repoints every card to a new `EditorCard` with new motion.

Fix: make it three phases.
- **1a:** move code into files with no logic change, plus a diff check.
- **1b:** the `EditorPanel` state, keeping today's surfaces.
- **1c:** `EditorCard`.

Each gets its own phone test.

### S5. Phase 5 changes the made video, against the plan's own promise
Converting `ClipColor` to Adjust presets changes the render. `colour(cs.color)` and the style grade (`StudioRenderer.kt:519-520`) are a different path from the adjust shader. The plan promises no render change until phase 6.

Fix: keep reading `ClipColor` for old Reels and only stop *writing* it, or move the conversion into phase 6 with a before/after render check.

### S6. Ship the cutout layer in two halves, earlier
It's the owner's explicit 3 Dec ask and is currently last.
- **6a, cheap, right after phase 3:** the Cutout row showing whole-clip cutouts that exist today, with select, row eye, Delete and Edit (opens the card). Hide needs one renderer check.
- **6b:** ranges and trimming (M8).

### S7. Hide has two scopes with no rule
- **Rows today hold several lanes** (`Lanes.pack`, `TimelineEditor.kt:1287-1356`): the row eye hides the whole row, and the plan also adds Hide per item.
- **Edits has one item per track,** so its eye is per item (r1 2:24–2:28) and its text row has no Hide (r2 2:23).
- **Row order vs draw order:** the plan puts the Cutout row *below* Text and Captions. Read as layers, that says "the rider is under the text", the opposite of "text behind the rider".

Fix: state the rule ("eye = the whole row; Hide = this one, shown as a slashed eye on the block"). State whether row order is draw order. If it is, put the Cutout row directly above the clips *and* mark "behind" text blocks clearly, as the plan suggests.

### S8. The Ask card at K height leaves almost no room
"Studio suggests", the last reply and the idea chips all sit above a field that's on the keyboard, so on a normal phone the list gets about 100–150 dp.

Fix: open Ask at M height with the field at the bottom, and raise the keyboard only when the field is tapped. Then the card goes to K, with suggestions collapsed to one line ("3 suggestions ›").

### S9. Things lost from the clip's Trim panel
- The Trim panel shows **where the rider talks** as light blocks over the whole recording (`EditorTrim.kt:62`).
- The clip block shows **amber marks for suggested jump cuts** (`TimelineEditor.kt:1235-1238`).
- The clip block shows **story section labels** (Hook, Setup…; screenshot 01, `TimelineEditor.kt:1228-1233`).

Fix: say that the selected clip block shows the speech blocks on its unused (ghost) frames and on the kept part, and that amber marks and section labels stay.

### S10. Targets and reach
- **The tray:** 64 dp items show about 6½ of 11. Edits shows about 8½ at about 48 dp (r1 0:00). At 56 dp, about 7½ show and the targets stay ≥ 48 dp. Ask, Style, Text, Captions, Overlays, Sound and Voice would be visible without scrolling.
- **The clip row:** 19 tools with Delete last means about 13 items of scrolling to delete a clip. Recommend Delete as a fixed item pinned at the row's right end (outside the scroll), so it's never reached by habit and never far.
- **Trim handles:** 48 dp handles on a short block (a 0.5 s caption is about 30 dp wide at default zoom) cover the whole block. Put the handles' touch area *outside* the block's edges.
- **Markers:** the marker dots are 10 dp today (`TimelineEditor.kt:1139-1146`), and the plan doesn't say how they get to 48 dp. Give them a 48 dp touch area on the ruler.
- **Text Done:** it's in the top-right corner (as in Edits), the hardest reach one-handed. Also let a swipe down on the card's tab row close it, which the plan's 3.4 card rule allows. Say so for K cards.

### S11. Clip reorder and multi-select drag are unspecified
- "Hold and drag reorders clips": say that the clips shrink to equal square thumbnails while dragging, as CapCut and Edits-style editors do. Otherwise reordering a long clip at high zoom is impossible.
- "Move is by dragging the group": say what happens with clips that aren't next to each other, or keep the group's Move left/right for now.

### S12. Live overlays switched on in the Overlays card aren't on the timeline
Live, Details and Title & stats are "switched on", not added as blocks. So they can't be selected, hidden by an eye or trimmed. That contradicts the card rule "after close, the made item is selected" (3.4).

Fix: say they're Reel-wide and live only in the Overlays card, with a small "Live: on" line in its header. Or make them blocks. Decide.

---

## Minor

- **Close icon:** the preview view closes with ✕, the edit view with ⌄. Use one icon for one action.
- **"Apply to track"** is editor jargon. Use "Every text" or "All text on this row".
- **Studio suggests in Ask** loses the per-suggestion **Keep** (dismiss) that today's sheet has (`TimelineEditor.kt:2280`). Keep it.
- **Old redline tags** (`plan.redlines`, `TimelineEditor.kt:1131-1138`) still exist on old Reels. Say whether they stay visible and deletable, like old stickers, or are dropped on load.
- **Level points on the timeline:** keep the voice and engine level points drawn on their rows (`LinePoints`, `TimelineEditor.kt:1377, 1424`). The plan doesn't mention them, and they're the timeline view of the points the owner asked for.
- **The sound rows' show/hide** (`soundRowsOpen`) isn't mapped.
- **Keyboard height on first open:** the "card + keyboard height stays fixed" rule needs the keyboard height before the keyboard first shows. Remember the last height (in prefs) so the first open doesn't jump.
- **Tool search:** say where the results list draws (over the video? as a card?) and that Back closes it.
- **"All styles"** leaves the editor for the Styles page. Say the edit and undo history survive the trip.
- **Row names:** they show only the first time. With only eyes and speakers, the Text, Overlays, Adjust and Cutout rows must differ by block colour and icon. Give the colours.
- **Accessibility:** no phase tests TalkBack. Icon-only rows and the hidden row names need content labels.
- **Haptics:** the plan uses the Confirm haptic on API 30+. Say what older phones get (none, or a single tick).

---

## Open questions

**The plan should decide these itself, because the owner asked it to** ("make calls yourself as a senior product manager", 2 Dec):
- **Q5 (drag to reorder), Q6 (drop the time buttons), Q7 (drop Solo), Q8 (no sound effects):** the recommendations are clearly right. State them as decisions and take them off the owner's list.
- **Q3 (text behind):** decide the per-text switch and the person icon, and keep the row-order idea as a later option.

**Missing questions that are real owner decisions:**
1. **Which volume line wins?** (M3) Recommend the Sound card's Voice & engine lines. Existing per-clip points would be folded in, or kept but not editable.
2. **What does Adjust from the tray make?** (M9) Recommend a new block from the playhead, as in Edits.
3. **Where do Studio's suggestions live?** In the Ask card, on the video as chips, or both kinds in Ask (M7, item 2). Recommend all in Ask, with a dot on ✦ Ask.
4. **Should voice-over takes become items saved with the Reel?** (M2) This is a save-format change: older app versions can't read it.

**Keep for the owner:** Q1 (opens on preview), Q2 (Post in the preview view) and Q4 (style-made cutouts).

---

## Verdict

**Yes, the plan is ready to build once M1 to M9 are fixed.** Each fix is a decision or a re-ordering, not a redesign. The structure (two views, one tray, `EditorCard`, flat selected-item rows, one Text card, a Cutout row) is sound and matches both the owner's words and the frames.

Phase 1 (as split in S4) can start while M2, M3, M8 and M9 are being written into the plan, because none of those touch phase 1.

---

## Second pass (3 Dec, after the plan's revision)

I checked each fix in the plan's body (§3–§7), not just in its "Changes after review" table. I also re-checked its two disagreements against the frames and the code.

### The nine must-fixes

| ID | In the body? | Where |
|---|---|---|
| M1 | **Yes.** The ✂ stays until phase 6, the phase that adds Split to the clip row. Phase 2's test includes "Split a clip with ✂". | §3.2, phases 2 and 6 |
| M2 | **Yes.** `TimelinePick.Take` and `TimelinePick.Music` come in phase 3a, before the Mixer goes in 3b. The gap block shows a toast. There's no save-format change, which I confirmed: takes and `musicUri` are already saved (`ReelProject.kt:23, 27, 123, 138`). | §3.6, phase 3a |
| M3 | **Yes,** with one home for each: volume lines, fades, caption hide, Freeze, transition kinds, and jump cuts (the Pauses card; Ask only links to it). The fades home differs from my suggestion; see the disagreements below. | §3.5.2, §3.5.6, §3.5.11, §3.6, §3.8 |
| M4 | **Yes.** K cards have no header. The video keeps its size, moves into the top bar's space, is overlapped by the card and pans to keep the text in view. There's a 60%-of-width floor and a 360 × 640 dp test. | §3.4, §3.7, phase 1c |
| M5 | **Yes.** P1 is corrected. The transport and filmstrip move together as one element, the playhead stays fixed horizontally, and there are measured positions for both views. | §1.2 P1, §3.3 |
| M6 | **Yes.** There's a gesture table per state, a direction lock at 8 dp, and the four rules I asked for. Phase 2 tests a swipe up that starts on the captions. | §3.9 |
| M7 | **Yes.** Replace opens Add › Clips. The style's graphics suggestion moves into Ask. The clip's Adjust card gets the "Style's colour" switch and "Every clip". | §3.5.9, §3.5.11, §3.8 |
| M8 | **Yes.** The range is stored in source time and clamped on every edit, with each case listed. `skipBehind` becomes a per-frame test in the export and the preview. Frozen and reversed clips are greyed out, and Reverse hides the cutout with Undo. | §3.6, phases 4 and 7 |
| M9 | **Yes.** The tray's Adjust makes a new numbered block from the playhead, made on the first change, with a "Whole Reel" header action. | §3.5.9, phase 3b |

The should-fixes (S1–S12) and the minor points are all reflected in the body too.

### The plan's disagreements

1. **S1.2 (the video does shrink with Sound FX): I accept it.** `fine/r1_sfx_open.png` (0.750 → 1.000 s) shows the video going from about 325 to about 235 px tall while the top bar hides. My review was wrong to say the same as Adjust happens there. Only the top bar part was right.
2. **M2 (no save-format change): I accept it.** I checked it in `ReelProject.kt`.
3. **M3, fades (keep the track fades, drop the per-sound fades): I partly accept it.**
   - One home is right, and the reason holds: takes and the old music track have no `AudioItem`, so per-sound fades can't reach them.
   - But track fades only act at the **Reel's** start and end (`SoundLines.kt:41-49`).
   - So a song added at 0:08, or a detached clip sound in the middle of the Reel, can no longer have its own fade in or out adjusted (`Tracks.kt:190, 203`). Its fade shape can't be changed either. Only the defaults remain.
   - The owner asked for fading on "sound clips" (2 Dec).
   - This is **should-fix N2** below, not a blocker.

### New problems the revision introduced

**Must fix**
- **N1. From phase 3b to phase 6, there's no way to apply jump cuts across the whole Reel.**
  - Phase 3b moves "Studio suggests" into Ask as links ("3 pauses to cut ›" opens the clip's Pauses card).
  - But the Pauses card, with its "Every clip" header, only comes in phase 6 ("Trim → Pauses").
  - So in the phase 3b, 4 and 5 builds, the whole-Reel "Cut all N" and the cross-clip list (Play / Keep / Cut, today's `TimelineEditor.kt:2257-2290`) are gone. The link can only reach the old per-clip Trim panel.
  - This is the same kind of gap as M1.
  - **Fix:** keep the full suggestions list, with Cut all, inside the Ask card until phase 6, and switch it to links in phase 6. Or build the Pauses card in phase 3b.

**Should fix**
- **N2. Fading a sound at its own start and end.** Make Sound › Fades fade each ticked track **at each of its sounds' own start and end** rather than only the Reel's:
  - sounds that are `AudioItem`s already store these fields;
  - takes and the old music track need the same in the mixer.

  Or keep a "Fade in / out" pair on the selected sound's Volume card. That's a different edit from a whole-track fade, not a second way to make the same one.
- **N3. Phase 3b builds two owner questions before they're answered.** It removes the per-clip and per-sound volume-line editors (owner question 4) and changes what the tray's Adjust makes (owner question 5). Either list both under "Decided here" or hold phase 3b until the owner answers.
- **N4. "Stops writing `ClipColor`" contradicts the "Style's colour" switch.** That switch *is* `ClipColor.look` (§3.5.9 and phase 6). Say instead that only the colour values stop being written and `look` stays.
- **N5. The K-card video floor contradicts "keeps its edit-view size".** On the plan's own 411 × 891 dp layout, the edit-view video is 80–440, which is 360 dp tall and about 202 dp wide. That's below the 60%-of-width floor (247 dp). Pick one rule: the K video is the larger of the two, or the floor is "the edit-view size".

**Minor**
- "Every clip" in a clip's Adjust card and a whole-Reel adjustment block give the same look by two routes, though they're stored differently. A one-line hint in the card ("For the whole Reel, use Adjust in the tray") is enough.
- §3.9 doesn't say what tapping a Live overlay (speed, lean…) on the video does, now that those aren't blocks. Recommend: play / pause, like empty video.

### Verdict after the second pass

**Yes, ready to build once N1 is fixed.** Phases 1a–3a can start now.
- N1 has to be fixed before phase 3b.
- N2 to N5 are one-line decisions that can be written in before the phases they touch.
