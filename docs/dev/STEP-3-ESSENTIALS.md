# Step 3: essentials

The goal of this step: the scope is easy to see and easy to steer while it is being used as a
music visualizer, including in a car. One item at a time, each one ending in a build on a phone.
The design language stays as it is today; the settings redesign is step 4.

Quotes are Ben's, 2026-11-13.

## Order

1. Scope stays dim after SETTINGS closes (fixed)
2. Fixed brightness (done)
3. More zoom, and a zoom dial
4. "Open external player" button
5. HDR beam (decided after a check that rides in the first build)

## 1. Scope stays dim after SETTINGS closes

> there is a long standing bug when switching apps/opening settings, it's like the settings are
> still open and the scope is dimmed until after like 3 seconds of the main screen being looked
> at or a physical tap to restore the scope clarity/brightness.

> When I open settings then go back to the scope, that scope brightness doesn't come back. I
> think it's because of the settings menu lowering the scope brightness because of text
> readability (the settings menu is partially transparant). Happens every time I open the
> settings and go back to the scope, it's a bit laggy when returning.

> It's because the settings dims it. When I go back to the screen, I can wait a couple of
> seconds then the media keys pop up and it fixes itself, but when I swipe settings away it's
> dark. Either I have to tap or wait a couple seconds.

State: fixed in 25b0d64. Ben's check on the S25: "fixed".

The cause:

- An open sheet lays a dark veil (40 % black) over the scope (`ui/Sheets.kt`, `SheetHost`).
- The bug needed one gesture: swiping the sheet away with a finger on its body, the list that
  scrolls. Back, the close key and a drag on the title bar never showed it, and the first
  measurements used only those.
- The sheet took every leftover scroll from its body as a pull on itself, a fling's leftovers
  included. After the finger lifted, the list's fling ran on for 2 to 3 s and carried the
  sheet off the screen. The release was settled only when that fling ended, and the veil
  stayed up for all of it. A tap on the veil closed the sheet at once: the "physical tap".

Measured on the S25, a steady tone through capture, 120 fps screen recordings read in 0.25 s
rows:

1. Ben's fingers, build 33b4e78: five closes, each dark until his next touch, 1.25 to 2.5 s.
   Beam light 7.9 against 13.4 clear, top text 0.404 against 0.678: both about 60 %, the veil.
   The display's own brightness never changed.
2. A scripted swipe on the sheet's body, hands off after, same build: dark from 4.75 s to
   7.0 s, 2.25 s with no touch, then the console.
3. The same script on 25b0d64: clear, console up, in the first row after the sheet left.

The fix:

- Only a finger's drag pulls a sheet (`SheetPullConnection`). The release is settled the
  moment the finger lifts, before the body can fling, and it takes the fling's whole speed.
- The veil is drawn from the sheet's presence: it thins as the sheet is pulled away and fades
  with the sheet's exit.
- All six sheets share the one host, so all six have it.
- A test holds the rule: `onlyTheFingerPullsASheetAndTheReleaseSettlesBeforeTheBodyCanFling`.

Ruled out on the way: the display's brightness (no brightness events during the dark spells),
Android's own bars (none were up), the keep-awake flag, the 1.2 s warm-up (it runs only when
the renderer is first made), every timer in the Kotlin code except the 4 s controls timer.

## 2. Fixed brightness

> a "fixed brightness" feature (if android supports it). a button then a brightness slider
> below it. A lot of phones have automatic brightness, mine included, and I feel like having it
> fixed to something I set it to (actual screen brightness) would be awesome.

- A button (on or off) and a slider under it, in SETTINGS, DISPLAY.
- Android applies a window's brightness only while that window is in front, so the phone's own
  setting returns when the app leaves. No permission is needed.
- Moving the slider turns the feature on.
- Saved with the other settings and carried by settings export.
- To measure on the S25: whether the top of the slider reaches the outdoor boost that
  auto-brightness can reach.

## 3. More zoom, and a zoom dial

> to pickup certain subtle sounds We might need like 25x zoom in. Up from 7x yes. The .1 zoom
> out seems to be good. And for this addition aswell, we need the up/down single finger zoom
> and *multi finger* pinch zoom working well/playing nicely together. If there is another
> swipe/control surface that needs to be removed in order to do that that's quite alright.

> while the times multiplyer next to the finger is nice/looks cool, it's hard to read at times,
> if we has some *vector style graphics*, think like half of a circle coming in from the right
> side of the phone with the times/zoom multiplyer that goes away when at the zoom level the
> user wants, that's easy to read, and the half circle/vector/grid style? [...] graphics taking
> up 2/3rds of the width of the display *about*. Kinda like a *dial*...

- Zoom range becomes 0.1× to 25× (today 0.1× to 7×).
- One-finger up/down and two-finger pinch both zoom and must not fight. Another swipe may be
  removed to make room.
- The readout becomes a dial: half a circle that comes in from the right edge, about two thirds
  of the screen width, drawn in the scope's own vector and grid style, with the multiplier in
  large figures. It leaves when the fingers lift.

After three drafts on a page (all pictures), the shape changed and two requirements were added:

> Maybe we can make it more into an oval shape, or think "tape measure", or something like that
> for the edges so you still have visibility into what measurement is coming up but it can
> bend/loop in different ways, it's kinda covering the main center image a bit more than I'd
> like

> there should be some deadspace at the bottom/touch awareness so that when people are swiping
> up for the settings menu and down to get rid of the settings menu they can do so w/o changing
> screen size. And we'll also need to see what this looks like in landscape with the controls
> in the middle of the screen

State: built, waiting for Ben's hand on the S25.

- The range is 0.1× to 25× in one place, `ZoomRange.kt`; the gestures, the saved setting, the
  settings archive and the SETTINGS rule read it there. The engine clamps to the same pair
  (`rust/src/engine.rs`). Automatic gain keeps its own 0.1 to 6.
- The SETTINGS GAIN rule is now a log track, so 1× is not squeezed into its first 4 %.
- Replaced on 2026-12-01 by the wire below. The first dial (`ui/ZoomDial.kt`) was a half oval
  on the chrome's right edge, 150 dp wide and up to
  260 dp tall each way (0.46 of the frame's height, so close to a half circle in landscape).
  Its scale is a tape: the value under the pointer is the zoom, ticks bunch toward both ends,
  1× is the home tick in the beam's colour, bars mark 0.1 and 25. Figures are 42 dp. Every
  colour comes from the room's palette.
- One dial for the one-finger drag and the pinch. It comes in while a zoom gesture runs and
  leaves 0.6 s after the fingers lift. Glow and the lock notes keep the small box at the finger.
- It lives inside the rotated chrome, so in landscape it sits on the viewer's right. It draws
  over the console's right end only while zooming.
- Dead space: a touch born in the lowest 88 dp of the chrome never zooms, in every rotation
  (`StageGesturePolicy.bornInChromeBand`). Portrait already had this on the phone's bottom edge,
  plus 24 dp around the visible controls; landscape did not, because there the chrome's bottom
  is the phone's side. While a sheet is open the stage is not there at all, so swiping a sheet
  away cannot zoom.
- A firmer tick marks arriving at 0.1 or 25; the light tick at 1× stays.
- Kept as they were on 11-13: two fingers sideways stepped the mode, two fingers up or down
  set glow. Both were cut on 12-01, see "Scope shortcuts" below.
- Tests: `ZoomDialMathTest`, two in `StageGesturePolicyTest`, three lines in the engine's
  manual-gain test.

### The dial as a live wire, 2026-12-01

Ben, 11-13, after holding the half oval:

> I like how it looks in landscape but honestly holding the phone portrait it needs some work.
> Very big, doesn't really blend in with the scope at all and kinda takes attention away from
> it, we'll go over it later. Just a design thing

Ben, 12-01:

> Getting the dial into a different style, I have a reference photo i'll share. Something
> you've already made, but given an "phosphor/live electricity analogue" feel in sync with
> the music/colors

> on the right side of the screen, making sure that a full scope image is as visible as
> possible w/o the dial getting in the way, I would like a mockup before implementing.

The mockup page showed the half oval as it was (19.32 % of the screen, 161 dp wide) beside
three wires. His four calls, saved 12:34, with no notes:

- the wire: B, the live wire (of A ruler, B live wire, C afterglow)
- the figure: the bigger one, 22 dp (the half oval's was 42 dp)
- at rest: gone, no hairline left behind
- landscape: the same wire

State: built, on the S25 since 12-01 12:48, waiting for Ben's hand and eyes.

- One wire, 9 dp in from the chrome's right edge, 150 dp either side of the pointer (less on
  a frame shorter than 357 dp). No ground plate: the scope is whole behind it. On the mockup
  the wire painted 0.46 % of the screen and was about 100 dp wide at the figure's row.
- The tape is straight and logarithmic, 64 dp per natural-log unit, so a doubling is 44 dp
  anywhere. 35 ticks from 0.1 to 25; figures at 0.1, 0.5, 1, 2, 5, 10 and 25; 1× is the home
  tick. Ticks and figures fade toward both ends. Larger values wait below the pointer.
- The pointer is a hot spot on the wire, a bright 20 dp tick, and a small triangle at the
  glass edge. The figure sits left of it, right-aligned, two decimals under 10× and one
  above, with the × in the same run.
- Colour: every stroke is the live beam colour at some heat (`ZoomDialMath.hot`). The dial
  has no colour of its own and reads nothing else from the room.
- Music: the renderer keeps the loudest frame energy (RMS before gain) since the dial last
  asked (`LevelHold` in `rust/src/engine.rs`, `PhosphorNative.levelSinceLastRead`). It rides
  the frame the renderer already drains, so there is no second audio tap. `DialSignal` turns
  that into a level, measured against the track's own recent loudest so a quiet track still
  moves the wire, and into beats: a jump over the running average. The level leans the wire,
  up to 4.5 dp; a beat sends a pulse out along the ticks at 420 dp a second.
- The music is read only while the dial is up. At rest nothing is drawn and nothing is read.
- Reduced motion: the wire stands still and no pulse runs.
- The bar listens with the same ear (2026-12-05). The renderer keeps a second hold of the
  same measure (`BAR_LEVEL`, `PhosphorNative.barLevelSinceLastRead`), so the bar hears every
  frame whether or not the dial is up, and neither reader empties the other's. `BarSignal`
  feeds it to a `DialSignal` once a frame while the bar is on the glass: the glass is as lit
  as the sound is loud against its own recent loudest (0.24 when it has gone soft, 1 at its
  loudest, 0.03 when the engine says the beam has come to rest), and a beat lifts the three
  transport stones, leaves a ring where each lands, enlarges the tower's lamp and sends a
  pulse back along the seek wire from the head at 170 dp a second. How hard a beat lands is
  how far it rose over its bar (`BarSignal.accent`): an even kick hops, the hit that stands
  out of its song also rocks the stones. The constants were set on eight songs fed frame by
  frame outside the project; `BarSignalTest` holds them with synthetic series. With motion
  reduced nothing listens: the glass is lit or dark and nothing hops.
- Gone with the oval: the ground plate, the inner arcs and spokes, the bars at 0.1 and 25,
  and the ZOOM / MIN / MAX caption. At a stop the tape simply ends at the pointer; the firmer
  tick in the hand stays.
- Kept: it comes in while a zoom gesture runs and leaves 0.6 s after the fingers lift; one
  dial for the drag and the pinch; the dead-space rules.
- Tests: `ZoomDialMathTest` (tape, fade, lean, pulse, figures, colour, and `DialSignal` on
  silence, a kick every half second, and a steady tone), one in the engine's tests.
- Read on the S25, 12-01 12:48, portrait, capture mirroring Ben's own music, one scripted
  zoom drag (350 px up over 2.6 s, then the same distance back):
  - a shot about 1.5 s into the drag shows the wire, its lean, the ticks, the pointer with its
    triangle at the glass edge, and `8.00×` in the figure, nothing clipped; tape figures 2
    and 5 above the pointer and 25 below it
  - no crash and no link error in the log after the install
  - the tape figures (9 dp) are faint over a busy scope; the big figure reads clearly
- Open:
  - Ben's hand and eyes: does the wire move with his music, is it bright enough, are the tape
    figures readable.
  - Unread on a device: landscape, the pinch, reduced motion, the stops, the other rooms, and
    whether the lean and the beats follow real music. The beat rule was tuned on drawn
    signals. One still cannot show motion.
  - A second shot in the same drag showed no dial. Its time inside the drag is unknown (the
    first shot took an unmeasured while to save), so it may simply be after the dial left.
  - Whether the scripted drag put the zoom back exactly where it was is unread.
  - Unread whether any room draws the scope on a light ground. The wire assumes a dark one.
  - Nothing but the tape's end says MIN or MAX now.

### Scope shortcuts, cut 2026-12-01

Ben, 12-01 13:10, after an hour with the build in his hand:

> there seems to be this swipe or tap gesture that changes scope view/mode, please ensure
> that only the selected options in settings for double tap play/pause are active, I keep
> accidentally activating it.

> There's also some sorta finger combo that turns on a longer glow setting, same as above, I
> don't want any swipe shortcut other than the one outlined in settings.

- What he was hitting: two fingers travelling sideways stepped the mode, two fingers
  travelling up or down set glow. Neither was named in SETTINGS or anywhere on the chrome.
- Both are gone. Two fingers on the scope now only pinch. `StageGestureHost` lost `modeStep`,
  `currentGlow` and `setGlowAbsolute`, so the stage has no way to reach mode or glow.
- What a touch on the scope can still do: one-finger drag and two-finger pinch zoom, a single
  tap shows or hides the controls, a pull from the bottom band brings the console and
  SETTINGS, and a double tap plays or pauses only while DOUBLE TAP PLAYBACK is on.
- Mode changes by the MODE key and SETTINGS; glow by its rule in SETTINGS.
- `stepMode` in `ScopeModel.kt` has no caller left outside its test. Left in place.
- Test: `theScopeHasNoShortcutThatSettingsDoesNotName` in `StageGesturePolicyTest`.
- Ben, 12-01 13:18, with the build in his hand:

  > Love love love it :) The player select works well, zooming in/out with two or 1 fingers
  > works well.

  and at 13:24: "Hand test passes".

## 4. "Open external player" button

> we'll add a "open external player" button, that will integrate whatever album art, media
> controls, metadata etc. that we can while still letting whatever somebodies preferred app is
> be its own thing.

Capture already mirrors another app's title, art and transport. The button opens that app.

### Built 2026-12-01

> Oh yeah, and the "open in external player" button fo sho

- A `PLAYER ↗` key at the right end of the title line in the console. It shows only while
  capture mirrors another app's media session, so it needs the same NOTIFICATION ACCESS that
  track names and cover art need. The deck and the mic never show it.
- It sits on the title line because the title is the other app's. The transport row had no
  room left at 360 dp.
- Pressing it tries two doors in order: the player's own now-playing screen (the session
  activity, the door its media notification uses), then the player's launcher screen. If
  neither opens, a short toast says so.
- No new permission and no package query. Phosphor asks Android to start the other app and
  never reads the installed-app list, so the key cannot show the player's name.
- Rule and tests: `ExternalPlayerPolicy`, `ExternalPlayerPolicyTest`.
- Read on the S25, 12-01 12:30, portrait, VLC playing a local file at media volume 0:
  - the key drew at the right end of the title line, beside `BitsKrieg — Unknown Artist`,
    no clipping
  - one press brought VLC to the front; the log read `open external player: door=0`, the
    now-playing door, and Android did not block the start from the service
- Ben, 12-01 12:35, after using it:

  > that player button is pretty handy

- Ben, 12-01 13:10:

  > Lastly, that player button is useful, but it adds some deadspace to the interface. I'm
  > wondering if it's possible to make the album track text to have a faint shadow/indicator
  > that does that same thing, just have the button be the track name?

- Changed 12-01: the `PLAYER ↗` key is gone and the title line is the key. While capture can
  open the player, the title draws a faint glow in the beam colour behind its letters and a
  small `↗` at its end; a press brightens both and opens the player by the same two doors.
  The line is plain-text height again, and the 8 dp under it belongs to the touch area. In
  the deck and the mic the title is plain text, as before.
  Test: `theTrackTitleIsThePlayerKey` in `StageGesturePolicyTest`.
- Open:
  - The touch area is the full title line but only about 27 dp tall. Unread in the hand.
  - Read on the S25 12-01 13:17: glow and `↗` drew, the line was plain-text height. The
    marquee clipped the glow to the text's own box, a square cut at the line's left end.
    Ben: "I think it's worth fixin up."
  - Fixed the same day (`haloRoom` in `ui/Console.kt`): the title is measured 6 dp larger on
    every side without changing the line's size, and both ends fade to nothing across those
    6 dp, so scrolling letters fade out instead of being cut. Read 13:37 in a 540-px-wide
    screen recording only: title and `↗` drew, no square edge visible, the glow too faint at
    that size to judge. Ben's eyes are the read.
  - Unread: a long title scrolling under the press, landscape, the other rooms, and players
    other than VLC (Spotify, YouTube Music). The launcher door and the toast have not run on
    a device.
  - In the 12:30 shot the mirrored transport showed paused at 0:04 although VLC had reported
    playing a few seconds earlier. Unread whether VLC paused itself at volume 0, or the
    test's own tap on the stage did it.

## 4b. Sideways under scope lock, 2026-12-01

Ben holds the phone sideways with the scope's rotation locked. The display stays portrait
(`ROTATION_0`) and Phosphor turns its whole chrome a quarter (`Presentation(chromeQuadrant = q)`,
`uprightRotate`). Frame read 13:24:47: the console takes about 38 % of the short side.

> Noticing some usability glitchyness in landscape for the settings menu and live wire zoom
> in/out.

> Landscape is weird, lemmi show you. Had the phone rotation locked

To "the bottom 88 dp and the top strip don't zoom ... drags that start there do nothing":

> Bingo!

> The other issue I have is that when scrolling through settings, it will go down then come
> back up before getting to the end of the page..

Two causes, both from the chrome being turned while a rule still read the display:

- **Zoom zones.** The dead band and the console's pull door were tested against the phone's
  bottom edge. Sideways that edge is at the viewer's side, under the thumb, where the dial
  draws: 88 dp of plain scope that refused every zoom. A second band on the chrome's own
  bottom had been added on 11-13 beside it. And a zoom that travelled into either band died
  until every finger lifted.
  - Now there is one band, in chrome space (`StageGesturePolicy.bornInChromeBand`): the
    lowest 88 dp of the chrome as the viewer sees it, in every rotation. It is the dead space
    Ben asked for on 11-13 and, while the console is away, the door that pulls it up. The
    pull is read in chrome space, so "up" is the viewer's up.
  - Birth is the only test. A finger born in the band never zooms; a zoom born above it keeps
    its zoom wherever it travels.
  - Upright, the chrome's bottom is the phone's bottom, so portrait keeps its band. What
    changed there: a zoom-out drag no longer dies when it reaches the last 88 dp.
  - Unchanged: the 56 dp strip at the phone's top (Android's status-bar pull; sideways it is
    at the viewer's side) and the 24 dp around visible controls, which pauses a zoom while a
    finger is over them.
- **The settings page climbing back.** Compose 1.11 measures a flick's speed from each
  pointer's raw display position (`VelocityTrackerAddPointsFix`, on by default; read in the
  bytecode of `DefaultVelocityTracker.addPointerInputChangeWithFix`, which calls
  `getOriginalEventPosition`). A turned layer does not turn those positions. So a flick up
  the turned sheet was measured along the phone's other axis, and the page coasted on the
  finger's sideways drift: forward, backward or not at all.
  - Seen on the S25 13:30 in a screen recording: a scripted straight flick of 450 px in
    160 ms moved the page by the drag distance and coasted zero.
  - Fix: while anything scrolled is drawn turned (`RotationDetent.contentTurned`: the chrome
    under scope lock, or a sheet under UI PLACEMENT lock), the flag is off and Compose reads
    the finger inside the node (`readFlicksInContentSpace` in `PhosphorScreen.kt`). Upright,
    the flag stays as Compose ships it.
  - Cost while turned: a node that moves under the finger reads slower than the finger. The
    sheet's flick-to-close from a scrolled-to-top page is that case, so sideways it may need
    distance more than speed. Unread.
- Tests: `theBandFollowsTheChromeNotThePhone`, `onlyBirthInTheBandRejectsAndItLatchesUntilANewSequence`
  (`StageGesturePolicyTest`), `flicksAreReadInContentSpaceWheneverTheContentIsTurned`
  (`RotationDetentTest`). `rotatedFixturesIdentifyPhysicalBottomNotLocalBottom` is gone: it
  held the rule this replaces.
- Device read after install, 13:37: the phone was upright by then. Upright, a drag born in
  the bottom band drew no dial, a drag born above it drew the dial, the console came and
  went. Nothing of the sideways fix was read by script.
- Ben, 12-01 13:51, after trying it in his hand:

  > Works perfectly

  He did not say which of the three he tried, or which way the phone was held.
- Open:
  - Sideways: flick the settings page both ways; zoom from the side where the dial draws;
    pull the console up from the viewer's bottom; close the sheet by flick.
  - The sheet enters from the side sideways while its pull and its close drag are vertical.
    Not touched.
  - The console's size sideways is a design question, below.

Ben, 13:24, on the sideways layout itself:

> there needs to be a redesign of the landscape view because the controls are tkaing up too
> much vertical real estate. You know a split keyboard? Maybe something like that for UI
> elements, but honestly was thinking of cracking open my notebook in the part and making
> some sketches for that. Not pressing right now, and would go along with the rest of the
> UI/interface resign nicely.

Parked with the one-glass-theme redesign. His sketches come first.

## 5. HDR beam

> Is HDR also a potential button we could have in order to make the beam brighter?

> they should be able to interact/stack. "the higher the fixed brightness, the less room HDR
> has above it." might be a useful "?" help box tip, UI ideas *(for later)*

- The S25 screen reports HDR10, HDR10+ and HLG. Thin bright lines on black suit HDR.
- Today the scope draws an 8-bit standard surface and its brightest point is white.
- Unknown: whether the phone's graphics driver offers the renderer an HDR surface. The first
  build of this step logs the surface formats the driver offers; the decision follows that.
- Fixed brightness and HDR stack. The higher the fixed brightness, the less room HDR has above
  it; that sentence is a candidate for a "?" help tip later.

### Built 2026-12-01

> HDR testing, yeah that's important. We'll get that dialed in first, see if there's a difference

> I'll let you know how HDR on/off feels at different brightnesses once you get that working

- The driver's answer (Adreno 830, logged at start):
  `[Rgba8UnormSrgb, Rgba8Unorm, Rgba16Float, Rgb10a2Unorm]`. Rgba16Float is the HDR surface.
- SETTINGS, DISPLAY: HDR BEAM on/off and a BEAM BOOST rule, 1 to 8 ×. Off by default, boost
  3 × by default. Saved as `hdr_beam` and `hdr_boost`; both ride settings export and import.
  Moving the rule turns HDR on.
- On: the scope surface is reconfigured live to Rgba16Float, which Android composes as scRGB
  linear, extended range. The window asks for HDR colour mode, and on Android 14+ the scope
  surface asks for extended-range brightness equal to the boost. Beam and flash colours are
  scaled so they land at boost × white in linear light. Grid, background and controls are
  unchanged.
- Off: the same 8-bit sRGB surface as before this change.
- A note under the rule shows the headroom the screen gives right now (`Display.hdrSdrRatio`).
- Ben, 12-01 12:46, after looking with HDR on:

  > The HDR on the beam looks nice :) weirdly enough I noticed it when the settings were
  > pulled up over the scope the most, looks nice.

  A guess, not measured: a sheet lays a 40 % black veil over the scope and the chrome is
  drawn in standard range, so the beam is the one thing left above white.
- Read on the S25, 12-01 12:05, fixed brightness 82 %, boost 3.0:
  - `hdr beam: true, boost 3.00, surface Some(Rgba16Float)`, no crash, 120 fps after the switch
  - SurfaceFlinger: scope layer dataspace `V0_SCRGB_LINEAR`
  - `displayBrightnessNits=1500`, `sdrWhitePointNits=389.29`, `currentHdrSdrRatio=3.85`
  - the app's note read `3.9 × headroom`
- Ben, 12-01 13:52, on the on-against-off read at different brightnesses:

  > Already did this, i believe it's working well.

  He gave no per-level detail, and said nothing on colour or on boost above headroom.
- The default stays off. Ben, 12-01 14:01, after I said I would hold it off until the battery
  cost is read:

  > I'll keep my settings the way they are, I'll lyk if I notice any excess power drain. But as
  > for the default settings the app will have, might be a good idea.
- Open:
  - The window layer reported `desiredHdrSdrRatio=5` while the boost was 3.0, so the screen
    gave more headroom than the boost asks for. Where the 5 comes from is unread.
  - Whether colours shift between the sRGB and scRGB paths.
  - What the beam looks like when boost is set above the headroom.
  - Battery cost of the 16-bit surface.

## Parked for step 4

- A developer control surface for debug builds: set source, mode and theme and read state back
  without taps. The Play build stays closed.

### What the redesign has to answer, Ben 2026-12-01 14:01

Ben will sketch the upright view, the sideways view and the theme in a notebook before any code.
His sketches come first; a mockup page follows them. His words on what the interface lacks today:

> The main problems I'm running into with it right now is that I think the interface rn is lacking
> - visual distinction between settings at a glance and what they do
> - Menus/submenus could be organized into better categories and take too many presses to get to
> - Could incorporate the live scope rendering more into the project
>
> But honestly, it works well enough.

Read as three tests for any design: a setting can be told from its neighbours without reading
it; the settings a person changes most are one press away; the scope shows through the
interface.

The theme, Ben 2026-12-01 11:49. One theme in place of the three:

> Going to one theme, think glass and the system interface refracting/blending/text showing as
> a live signal pusing through to the user. Think apple liquid glass and a precise scientific
> instrument.

His third lack and this theme point the same way: the scope showing through the interface.
His words on the sideways view are at the end of section 4b.

Nothing here is built or drawn yet.

### Ben's notebook page, 2026-12-03: ideas, not instructions

Ben, 12-03 12:32, after trying to write the redesign down:

> I tried writing something down for the UI, but honestly After sitting with it for 20 minutes,
> I know what small things I would change, and overall I'm really happy with it

Ben, 12-03 13:39, with a photo of the page:

> Basically don't take any of it as instruction, just some sketches of ideas at the time

> Was trying to come up with a better landscape view, and thinking of what symbols to use to
> denotate meaning/organize settings better

What the page shows, as Nexus read the photo. The symbol meanings are not confirmed by Ben.

- Sideways. All controls sit along one long edge. One corner holds the transport keys
  (previous, play, next) and three symbols. The other corner holds the album art. Between them
  is a thin strip: the title and artist written along the seek line. The scope has the rest of
  the screen and comes down between the two corner blocks. This is the split-keyboard idea
  from section 4b.
- Upright. A header with notched top corners. "Song name" sits in a strip, with play and the
  seek line under it. The album art is in the top right corner with the label SRC. His note
  beside it: "Portrait - Album art in top right".
- Symbols. A television with two antennae, the transport keys, a symbol that looks like a
  plug, and a sun or flower. One pair of marks is crossed out.

A difference from today's build: sideways under scope lock, the app draws the upright console
turned a quarter. The sideways sketch is a separate layout.

The photo is kept outside this repository. Nothing here is built or decided, and the small
changes Ben has in mind are not listed yet.

Ben, 12-03 15:20, on that reading:

> Yeah, that was the idea

(the sideways split)

> Yes to the upright one aswell, although idk if implementing album artwork would really be
> worth it/relevant?

> was trying to think of 3 symbols, the TV with the little antenna for scope view/mode, and
> the plug/cables for source/signal source, and then a settings wheel

So the three symbols are confirmed: television = scope view or mode, plug = signal source,
wheel = settings. Nexus had read the wheel as a sun.

Read from the source on 12-03, not run:

- The three symbols match the three keys on today's console (`ui/Console.kt`): MODE opens the
  mode sheet, SRC opens the source sheet, and the handle key opens the overflow. The keys
  already carry designators with the same meaning: V for the tube on MODE, J for the input
  jack on SRC.
- Settings is two presses today: the handle, then SETTINGS in the overflow. MODE and SRC are
  one press each. A settings key of its own would make it one.
- Album art already reaches the screen's state (`ScopeUiState.artwork`, set in
  `MainActivity.kt`). No composable reads it, so nothing on the scope screen draws it.

Nexus's opinion on album art, given to Ben: no as a picture. The scope is already the picture
of the song, the title already names the track and opens the player, and the microphone has
no cover. If the cover is ever used, colour is the better use. Without the art, the second
corner of the sideways layout can hold the three symbols, with transport in the first.

Ben answered at 15:27, quoting the colour line: "I agree." Nothing here is built or decided.

### The mock page and Ben's look at it, 2026-12-03

Ben, 15:27, the order for a mock:

> Mock it, take away the quick settings menu and just have that settings wheel, let's see how
> the mock turns out, see if you can't take some liberties in the mock style, I'll give it a
> good look after, and incorporate something that makes the UI feel more alive, or, some of
> that design direction you mentioned before, even if it doesn't change anything major,
> prototyping is all

The mock is one HTML page in Nexus's workshop (`phosphor-mobil3/2026-12-03-notebook-mock/`),
not in this repo: today's screens beside a live canvas mock, sideways and upright, the quick
settings menu gone and one settings wheel in its place. Read from the source for it: all eight
things in today's quick settings menu (PiP, light, room, settings, FPS, HUD, GRID, AUTO PiP)
already have a second place inside SETTINGS, so removing the menu loses no function.

Ben's look, received 12-03 20:39. First reaction, before a walk:

> Daaaaamn! that looks niiice!
> Angle the plug towards the tv, make the tv have a little cable going towards the plug, and
> make the plug into RCA cables or an antenna and the antenna waves being picked up by the tv,
> one or the other ooh yeah, those little pulses being recieved
>
> just concept stuff for now, i like it though!

After the walk, on the upright view:

> Hmm, that settings menu icon in portrait is kinda hard to ignore, but I don't think we'll
> need to
>
> For clicking the song title to open the current music app, that little arrow to the right
> could be made into a sort of button/backdrop for the whole song title, and it looking more
> like a button, or an ever increasing gradient from left to right until it turns into a
> button, and then the settings button could live on the left of the song name. That's if we
> wanted to keep the player controls in the middle with the deadspace as it currently is.
>
> Honestly tho, upon further consideration, I like the idea of turning the plug into a radio
> tower sending off a signal to the right of the TV/SCOPE icon and having the two icons
> interact, with the little signal pulses being recieved by the scope, and then keeping
> controls in the middle, and then that same square of deadspace (which would make it easy to
> swipe up into settings anyway) and then a settings icon on the right.
>
> Or simply controls still on the left and then the 3 buttons (tv, settings gear,
> antenna/plug) to the right of it. Yeah, that might be the one most aligned with the
> landscape view too, but I do kinda want to keep that middle control layout, looks kinda
> nice. Hmm.

On the menu going, and a dev-build item:

> agreed. And the settings menu itself is going to get a bit more organized. Just wanna make
> sure we're not duplicating functionality/making it hard to change the settings people would
> want to easily change. I'm sure there are some *usage statistics* or a simple *counter
> mechanism* for how often i adjust/change different setting items in my dev build, won't have
> that tracking in the app, but honestly while we're still making it/dialing things it, it may
> be useful to see so you can adjust how information is presented in the settings menu, with a
> balance of category/frequency of use, and thinking of what categories/naming schemes would
> fit best with my mind as the project goes along. Would be useful to have if it isn't built
> yet.
>
> devbuild item.

On the sideways split:

> I really do like it <3 just be sure we still can open the currently playing track from a
> tap, and the seek bar could also be responsive to the scope like the gain controls are. And
> don't remove/forget the other information if I have that toggled on, that functionality
> should still work (L and R information, xy45 etc).

On the mock page's calls (N4, a quick row at the top of SETTINGS, he left unanswered):

> N1: I like this, with additional feedback in chat. We're just designing, and collecting new
> built out stuff. we *might* have to implement something for screen recording and
> chromecast, not sure how we want to do that...
>
> N2: See above edits, overall I like it, but I think we could do a little bit more to make it
> look like cut glass and I still want to retain that sliding settings effect. And that
> settings wheel doesn't look quite right where it is.
>
> N3: See above, still in design/concept phase, getting there, but I'd like to see a design
> mockup with the TV/Antenna and something like this for the play/pause and skip/previous,
> really leaning on that glass look/appearance. We made a mockup before, it was based off how
> some gamecube settings looked on the startup screen...

His reference for the glass is a folder of renders in Nexus's workshop
(`obs-deck/phosphor-glass-ref/`): play and pause as solid dark glass with a lit rim and a gold
edge, and a version that bounces like the GameCube's boot cube. Ben, 20:41, on that folder:

> And the gamecube reference images have a different previous and next style, I like the <<
> and >> style though, just thought I would give that dir as a reference to work off off
>
> design stages love, lmk if there's anything to clarify ofc

What follows from his look, none of it built:

- The sideways split stands. It has to keep three things: a tap on the title opens the
  playing track's app, the HUD text (L and R levels, mode and zoom) shows when it is toggled
  on, and the seek bar should answer the signal the way the zoom dial's wire does.
- The plug becomes a radio tower beside the TV. The tower sends, the TV receives the pulses.
- Transport keeps the `<<` and `>>` shapes and takes the glass look from his reference.
- Upright is open between two layouts: controls in the middle (TV and tower left, the dead
  square, the wheel right), or controls left and the three symbols right as in the sideways
  view. The wheel leaves the title row either way. The swipe up into SETTINGS stays.
- The title becomes a visible key for opening the player.
- Dev-build item: a counter of how often each settings item is changed, in dev builds only
  and never in the store build, to guide how SETTINGS is grouped and named. Checked 12-03:
  the app has no such counter.
- Open, his: screen recording and Chromecast.

Next is a second mock page. Still the design stage.

### Mock 2, the glass page, and Ben's calls on it, 2026-12-04

Mock 2 (`~/Nexus/🛠️TheWorkshop/📁Projects/phosphor-mobil3/2026-12-03-glass-mock/glass-mock.html`,
shown 12-03 21:16) answered his look at mock 1: a radio tower right of the TV whose waves are
received on the screen, the transport as glass stones in the `<<` `>>` shapes after his
reference, a cut-glass faceplate, both upright layouts side by side, the title as a key.
It is a page. Nothing of it is in the app.

Ben, 12-04 14:24, in the CLI:

> Wow! I like that a lot!
>
> Let's talk about it a bit more, some things I want to clarify before moving on, but I'm really
> liking it! And don't worry too much about usage, I have a couple of resets ready to go so
> you'll be good.

His calls, saved from the page at 14:23 (`glass-mock.calls-20261204-1423.html`):

- **G1, upright:** A, the controls in the middle.
- **G2, the glass:** bouncy. His note on it:

> Love this, reminds me of Nexus-tv and how bouncy the UI is in the mobile app, let's get the
> prev play/plause next bouncing along with the songs

- **G3, the title key:** the gradient into a button.

His note on the page, whole:

> I really like it!, I think before we proceed there are a couple of things I'd like changed
> 1.  For the prev, play/pause next buttons, (love the animations when they're clicked btw),
> they should reflect a little light from the scope, and notice how they're always leaning to
> the right a bit? Would it be possible to give them a little more varied idle animation? So
> that it can tilt to the left a little aswell?
> 2. I think the settings menu will need it's own dedicated design pass, We may need a dedicated
> icon/symbol sheet that lays on a piece of glass that overlays on top of the whole screen. That
> way we can make the swipe functionality still work and the settings button feel more solid,
> while allowing for quick access to slide toggles and reducing the ammount of
> brainpower/submenus the user would have to go through in order to change something. LMK what
> you want to do in this next pass.
> 3. The backdrop for the player controls and other buttons, there seems to be some fake static
> light lines, would it be possible to make the background of that look more
> alive/reflecting/reflecting scope colors? Like alive glass?
>
> Q: How does the behavior of the buttons work inside the app? Does tapping it or long tapping
> the tv/antenna show a room/menu like it does currently? I think the TV box should show a
> combination room of the scope view and color settings room and the source room should also be
> alive, curious how the user functionality of these buttons would be.

**What the app does today**, read 12-04 at `7572206`, for his Q:

- The MODE key (`ui/Console.kt`, designator V2): one tap sets `sheet = Sheet.MODE`
  (`ui/PhosphorScreen.kt`). The sheet holds the TIME and SPECTRUM faces, AUTOMATIC random,
  new face, BAN FACES.
- The SRC key (J1): one tap opens `Sheet.SOURCE`: MY LIBRARY, OTHER APPS (capture),
  MICROPHONE, LIVE.
- No long-press handler exists anywhere in `ui/`.
- Colour sits behind the handle: SETTINGS, then ROOM & LIGHT, which opens `RoomSheet`
  (room, style, feel, motion, corners, labels) and `LightSheetV2` (beam colour presets, a
  custom cycle).
- In mock 2, a tap on the TV stepping the mode and a tap on the tower cutting the signal were
  stand-ins of the mock, not app behaviour.

**What Nexus proposed back** the same afternoon, not yet answered:

- Mock 3, the living glass: the stones catch the scope's colour, sway both ways on their own
  slow phases and bounce with the song; the faceplate's painted light lines go and the pane
  reflects the trace. With it, the TV room (faces and beam colour in one room, each face a
  small live tube, one tap from the scope) and the source room (the row carrying sound shows
  its own trace). Open: what the app can meter for a source that is not selected.
- The settings sheet gets its own page after that: one sheet of glass over the whole scope,
  symbols wearing their state, slide toggles. SETTINGS holds 25 labelled controls today
  before room, light and export.
- Asked of Ben: whether a hold does anything. Proposal: a tap always opens the room; a hold
  on the TV gives a new face, a hold on the tower turns LIVE on or off; or no holds at all.

### Mock 3, the living glass and the two rooms, 2026-12-04

Ben, 12-04 14:44, on the hold question and the go:

> Probably no holds at all right now, maybe an easter egg or something but good to know it was
> just a stand in for the mockup

> Alrighty, anything else you need for this next design mockup pass?

So there are no holds: a tap opens the room, and the same symbol, the × or a tap outside closes
it. Parked, Nexus's idea and not asked for: an easter egg where holding the TV degausses the
tube.

**The page**, shown to Ben 12-04 15:30:
`~/Nexus/🛠️TheWorkshop/📁Projects/phosphor-mobil3/2026-12-04-living-glass-mock/living-glass-mock.html`,
source in `build/` beside it (`bash build/render.sh [full]`). It is a mock; nothing in it is
in the app.

**What it holds:**

- The bench: the three stones in front of a live trace, with the nine beam colours and CUSTOM
  beside them. Tapping a colour changes the trace, the floor and the glass together.
- The stones: each face holds the scope's picture, flipped and blurred; the top walls take the
  beam's colour; a gold kicker lights a wall turned to the right. They turn both ways, each on
  its own clock (8.3, 7.1 and 9.4 seconds), and hop in turn on every beat, larger on the one.
  The stand-in song is silent, 120 beats a minute.
- The faceplate: the painted light lines of mock 2 are gone. The scope lies mirrored in the
  plate, flattened; the beam's colour washes under the top edge; a ring leaves each stone as it
  lands. The walking glint from the reference stays.
- The TV opens FACE & LIGHT, one tap from the scope: the five faces the app ships (xy, xy45,
  wave, ring, spec, from `ui/ScopeModel.kt`) as small live tubes, the die, BAN FACES, the nine
  `BeamColors` presets by name, and CUSTOM.
- The tower opens SOURCE: MY LIBRARY, OTHER APPS and MICROPHONE hung on a mast, LIVE at the
  foot. Only the source carrying sound draws a wire. Still unread: whether the app could meter
  a source that is not selected.
- Three uprights (at rest, TV room open, source room open) and one sideways, where the rooms
  rise at the right.

**Nexus's choices in the mock, not asked of Ben:**

- The bench has no TV and no tower; the colours took their place.
- The light defaults to a stand-in CUSTOM cycle (Amber, Vaporwave, Ultraviolet), so the colour
  changes without a tap.
- The rooms are drawn as panes of glass: the scope shows through, blurred, and the top edge is
  lit by the beam. Proposed as the material for the settings sheet.
- The HUD reads `src · capture`, `deck`, `mic` or `no source`.
- Considered and not built: dropping a real song onto the mock, so the hop is judged by ear.

**Open calls on the page** (it saves them under
`phosphor-mobil3-living-glass-mock-2026-12-04`):

- M1, the hop on the beat: bigger, as mocked, or calmer. Nexus's pick: as mocked.
- M2, the idle turn: both ways, both ways and smaller, or leaning right and still as in mock 2.
  Nexus's pick: both ways.
- M3, the two rooms: both yes, the TV room yes and the source room another pass, or another
  pass on both. Nexus's pick: both.

Next after Ben's calls: the settings sheet, on its own page.

### Ben's calls on mock 3, and what pass 4 holds, 2026-12-04

Ben saved his calls 12-04 15:55 (`living-glass-mock.calls-20261204-1555.html`): M1, the hop, as
mocked. M2, the idle turn, both ways. M3, the rooms, both yes, with this note:

> Couple of things...
> TV room:
> - Need parity with old options, a random scope and random color button
> - Need to have custom colors/picker available
> - Timer or track color switch option
> - Landscape might need a slight redesign
> - Instead of face and light maybe call it beam?
>
> Source tower room:
> - Tower is a bit skinny, those 3 options could be smaller and the tower more align with the proportions inside the image in the button
> - Maybe those buttons could have symbols to the right of them, for mic, music (spotify), or local files (vlc logo), and cords going towards the base of the tower and climbing up the tower. Could also be in the icon in the bar below.
> - And when it comes to source, there should be an option for screen recording permissions without excess text beside it explaining why, maybe a slight ? icon they could tap to understand why screen recording permissions are needed. A toggle for "record on startup" where the first thing the app does is ask the user for screen recording permissions would be a BIG QOL feature. It could be a toggle.
>
> Other:
> The x in the top right of those windows are a bit redundant

And in the CLI at 15:55:

> Alright, calls are in. We are getting closer, but there are a couple more things not listed in the doc I want to put here:
>
> I feel like our TV, Tower, And settings icon could use a dedicated design lane for each one, I really like the style we've got going on with the player keys and those buttons, but maybe they could be a little more 3d/depth visibility while keeping that vector style graphic? Keep in mind the source tower redesign away from it being skinny while doing so
>
> The settings menu will need work, a lot of it. Think of the full settings menu as a placeholder for now, expect it to be redesigned later on but for now focus on all the other aspects as I think we can dial that in for this pass.
>
> I'll do some work sorting out the settings menu, if you could list out all the options and their suboptions for what would be in the settings menu in a .csv file, I could assign them to icons for a later design pass. Have some ideas brewing on how I want to organize/design the settings menu, what you have now (or just a basic port of what the current full settings menu looks like) would be nice. And one thing we're going to do is make sure settings/options only live in one place, if something is in the tower or TV menu, it's not going to be in the full settings page.

So the order changed. The settings sheet is not the next page: it stays a placeholder, Ben sorts
its options himself, and pass 4 is everything else. Pass 4 holds the three icons (TV, tower,
settings), each studied on its own with more depth in the same vector style and a tower that is
no longer skinny; the TV room with a die for the face and one for the colour, custom colours
with their picker, the timer-or-track switch, a re-laid sideways view, and BEAM tried as its
name; the source room with a tower in the button's proportions, three smaller keys with symbols
and cords that run to the tower's foot and climb it, a capture-permission row with a small ?,
and a RECORD ON STARTUP toggle; and no × on the rooms.

**One home for every option.** His rule, above: what lives in the TV room or the tower room is
not on the settings page.

**The inventory for his sorting:**
`~/Nexus/🛠️TheWorkshop/📁Projects/phosphor-mobil3/2026-12-04-settings-inventory/settings-inventory.csv`,
129 rows read from `ui/Sheets.kt`, `ui/LightSheet.kt`, `ui/ScopeModel.kt`, `ui/RoomStyle.kt` and
`ui/Palette.kt` on 12-04: the SETTINGS sheet top to bottom (32 controls, 26 of them before ROOM
& LIGHT), then ROOM, LIGHT, MODE and SOURCE, then three rows for what he asked for that the app
does not have. Every choice has a row of its own. `home_proposed` is Nexus's reading of his
rule (78 rows settings, 36 tv, 15 tower); `icon` and `ben_notes` are empty and his;
`what_it_does` is Nexus's plain wording, to be corrected.

**What the app holds today that his notes touch:**

- A random face: MODE has the die (`⚄ random`) and BAN FACES.
- No random colour. The app's dice roll the face, BEAM and GLOW; a colour die is new.
- Custom colours: LIGHT's CUSTOM, one to three slots, each with its own picker.
- Timer or track: LIGHT's CYCLE, with LEG (0.1 to 60 seconds) and TIMER / TRACK. Under one
  second on TIMER the app asks the photosensitivity question once.
- BEAM is already a name on the settings page: the beam-brightness slider in SIGNAL, and BEAM
  RATE, BEAM BOOST and HDR BEAM in DISPLAY. A room called BEAM means one of them moves or is
  renamed.
- SOURCE already draws small marks for Spotify, Apple Music, VLC and mpv, as apps known to feed
  the beam, not as buttons.
- Capture consent is a card of two paragraphs today. No record-on-startup setting exists.

### Mock 4, the keys in four takes and the rooms filled in, 2026-12-04

Page: `~/Nexus/🛠️TheWorkshop/📁Projects/phosphor-mobil3/2026-12-04-icons-rooms-mock/icons-rooms-mock.html`
(sources beside it in `build/`: `mock.js`, `make.py`, `render.sh`). Opened in Ben's Thorium on
12-04 at 16:43. It is a mock: nothing here is in the app.

**His steer while it was being built** (CLI, delivered 16:15:23), answering Nexus's question
whether FOCUS, BEAM and GLOW belong in the TV room or on the settings page:

> Great question, honestly I don't know.. dang. Hmm... we'll keep it in settings.
> Alright. Keep the tv room called face and light, and for the settings wheel/gear icon, have
> it be a slider icon. Like you would see on a soundboard, little dots denotating where the
> slider is at. We'll keep sliders and other options of the sort in there. Great question

Then (delivered 16:29:33), to Nexus's "I like that better than a gear; it says what's behind
the door.":

> i agree

So: sliders stay on the settings page. The room keeps the name FACE & LIGHT, and the BEAM
rename from his mock 3 notes is dropped. The settings key is three faders with dots, not a gear.

**What the page holds:**

- Three studies, one per door key (TV, tower, settings). Each key is drawn in four takes, big
  and at key size: A as mocked (mock 3's hairlines; the settings key is the old gear), B raised
  (a stone like the transport keys), C cut in (carved into the plate, light lying in the cut),
  D in the round (the same hairlines as a wireframe that turns). A tap on a take puts it on the
  phones below.
- The tower is wide in every take but A. B and C are a braced lattice, D a four-legged pylon.
  The live source's mark hangs on a cord at its foot.
- FACE & LIGHT: five faces and the face die, BAN FACES, nine presets and a colour die, CUSTOM
  with one to three slots and a picker, CYCLE with TIMER / TRACK and LEG.
- SOURCE: the key's own tower, grown, standing on LIVE. MICROPHONE, OTHER APPS and MY LIBRARY
  are small keys with marks, a cord from each to the tower's foot, the live one lit. SCREEN
  RECORDING shows its state and a ? that opens the reason. RECORD ON STARTUP is a toggle.
- No × on a room: the grab line, the same key, a tap outside or a swipe down closes it.
- When a room opens the scope steps aside whole: to the left sideways, up above the room when
  the phone is upright.
- The fader dots slide while settings is open.

**Nexus's picks:** D for all three keys, so the doors are one family of drawn things beside the
stone transport keys. C is named as the cleanest fader alone.

**Open, each flagged on the page:**

- The scope stepping aside is a change to the scope's viewport in the app. Its cost is unread.
- The colour die is new; the app's dice roll the face, BEAM and GLOW.
- Android shows its consent dialog for every new capture, so the toggle can only mean "ask as
  the app opens".
- The app records nothing. RECORD ON STARTUP is his wording; LISTEN ON STARTUP is offered.
- The cone is VLC's mark and the three arcs in a ring are close to Spotify's. The app's SOURCE
  already draws marks of this kind. Whether a store build may carry them is not settled.
- MY LIBRARY is Phosphor's own player and VLC is one of the OTHER APPS; the cone sits on MY
  LIBRARY as he asked.
- The fader dots could show the real FOCUS, BEAM and GLOW positions.

**Calls waiting on the page:** I1 the TV key, I2 the tower key, I3 the settings key (A, B, C
or D each), R1 the rooms (both, tv, src or neither). They save under
`phosphor-mobil3-icons-rooms-mock-2026-12-04`.

Checked on 12-04: all 8 canvases drew, in the capture run and in his tab; the calls test
passed; no layout shift at 390, 640, 780, 1000 or 1280. The settings page itself is left as a
placeholder by his word, and sorting the inventory CSV is his.

### Ben's calls on mock 4, and mock 5: the keys fixed, settings as a glass of doors, 2026-12-04

Ben saved his calls 12-04 17:22 (`icons-rooms-mock.calls-20261204-1722.html`): I1, the TV key,
B. I2, the tower key, B. I3, the settings key, B. R1, the rooms: SOURCE needs another pass. His
notes on each, and the page note:

I1:

> Really close between B and D, but definitely B! There is a small problem with b
> On the TV the legs seem to have some geometry popping on far left and right rotations, and the
> antenna could be a little thinner. I would also appreciate the scope on the tv being a little
> sharper, but other than that it looks great!

I2:

> Similar issue with the tower for B raised aswell. Some geometry popping when it rotates, but
> other than that it's pretty awesome!

I3:

> No complaints here <3 Just double check for me rq

R1:

> For source, I think the "My library" option should have a new/different icon, and be renamed
> to "local files direct". Using the inbuilt player.
> And for the middle option, including the VLC icon a little smaller, maybe youtube music aswell
> would be good. Keep the spotify icon, but Like, just make sure people recognize some media
> players. And maybe it should go back to the name of "everything playing"

The page:

> I like what you did with the scope and having it move a bit out of the way, good eye <3
>
> One last thing, those bottom phrases at the bottom of the face and light and sources page
> don't need to be there

**His message with them** (CLI, 17:22:07), the design paragraphs:

> Nexus this is getting really good, I'm pretty excited for this redesign!
> Noticing that these symbols need some spacing,
> /home/ben/Pictures/Snips/2026-12-04-spacing.png, and maybe letting them be a bit bigger to
> take up the space that's there.
>
> Calls should be saved in the doc.
>
> Getting closer to usage limits, don't worry about that I have a reset and I'll be watching.
>
>
> Settings:
> I did not attempt to sort all of the various settings, I realized it was just too much of a
> task and you would be able to do it better. However, I did do a sketch. and am requesting a
> rough draft in this next design pass.
>
> I uploaded a picture/sketch of the general idea of what I want settings to look like, I want
> it to be a rough draft for now, don't go all out on the icons, but basically when the settings
> button is pressed there are *big animated icons* for the categories of stuff that are easy to
> press.
>
> We'll do this later, but on the bottom of that settings page is where we could have actual
> quick access items based off the data for what I find most benefitial to have quick access
> to/settings I change the most, or maybe some quick access settings, but please break down all
> the various settings into categories and come up with an easy menu for quick adjustments for
> those particular settings. it will require a dedicated back tap on the icond or the arrow
> under it to go back.
>
> It's the latest in Nexus dropbox for the photo of the sketch.
>
> And for now, I would like for you to include either a camera icon/category or individual
> screen record/cast buttons for now. Those two don't have to be functional, but it's just a
> reminder for later on.

And in the same message: "this *probably* will be our last design pass before going forward with
the next build of the application". The snip is `~/Pictures/Snips/2026-12-04-spacing.png`: the
three door keys on the sideways bar. The sketch is `~/Documents/📮 Nexus Drop/2026-12-04 171416
20261204_171408.jpg`: a phone with rows of four icons and one tapped, six squares at its foot
labelled "Actual Quick settings"; beside it the opened page with "Glow" as a slider and
"options....", and on its left edge a half-moon holding the tapped icon with an arrow under it,
labelled "Back arrow + Radiant glow effect".

Nexus poured a reading of the sketch at 17:26 (twelve doors, the half-moon as the way back,
CAMERA as a door). Ben, 17:30:14:

> Nope, you're pretty much spot on! thank you <3

While the page was being built Ben wrote (17:54:44):

> Small thing, the tower in landscape looks like it could move a lil bit to the right, but yeah
> this is probably it!

Page:
`~/Nexus/🛠️TheWorkshop/📁Projects/phosphor-mobil3/2026-12-04-settings-grid-mock/settings-grid-mock.html`
(sources beside it in `build/`: `mock.js`, `settings-glass.js`, `make.py`, `render.sh`). Opened
in Ben's Thorium on 12-04 at 17:55. It is a mock: nothing here is in the app.

**What the page holds:**

- The three keys wear take B, raised. The popping had one cause: a key is several raised parts,
   and mock 4 drew them back to front by each part's depth, measured again every frame; at the
   far ends of a turn two parts traded places. Each key is now drawn in one fixed order, every
   side wall and then every face (`stone()` with `solid`). The TV's antennas are thinner and its
   trace is a thin halo around a bright core. The faders are on the same fixed order. `#turn=1`
   and `#turn=-1` hold every door key at an end of its turn.
- The bar: the door keys are drawn 1.27 times their mock 4 size sideways and 1.2 times upright,
   with a gap between each. Sideways the tower stands 8 dp further right than first drawn, from
   his 17:54 note.
- SOURCE: the keys read MICROPHONE, EVERYTHING PLAYING, LOCAL FILES DIRECT. LOCAL FILES DIRECT
   wears a folder with a play head. EVERYTHING PLAYING carries a smaller VLC cone, a YouTube
   Music ring and the Spotify arcs. The phrase at the foot of SOURCE and of FACE & LIGHT is gone.
- Settings is one sheet of glass over the scope, raised by the faders key or a swipe up. On it
   stand twelve doors, three rows of four upright and two rows of six sideways, each a line
   drawing with one moving part in the beam's colour. A tap opens that door's controls, full
   width from the top, nothing nested. The tapped icon waits in a half-moon on the left edge with
   a glow in the beam's colour and an arrow under it; a tap on the moon or the arrow goes back.
   Six empty QUICK slots sat at the foot of the doors until 2026-12-08, when Ben had them
   removed ("everything is pretty intuitive/easy to get to on it's own I feel").
- CAMERA is a door holding RECORD A CLIP and CAST TO A SCREEN, dashed, not wired.
- Nexus's own addition: while a finger holds a slider the glass clears and the scope shows
   through. In the mock FOCUS, BEAM, GLOW, GAIN, GRID and HUD act on the scope; every other
   control only holds its value.

**The sort.** The inventory has 129 rows: 35 are controls on the settings page, 33 are the
values of choices, 10 are headings the grid replaces, 36 live in the TV room and 15 in the tower
room. With the 2 new CAMERA keys that is 37 controls behind 12 doors (inventory row numbers in
brackets):

- TRACE: FOCUS [3], BEAM [7] with its die [8], GLOW [9] with its die [10].
- ZOOM: GAIN [4], AUTO-GAIN [5], VIEW LOCK [6].
- BRIGHT: FIXED BRIGHTNESS [12], BRIGHTNESS [13], HDR BEAM [14], BEAM BOOST [15].
- READOUT: GRID [21], GRID DATA [22] (on · auto · off since 2026-12-08, by its own setting), FPS [36] (named HUD until 2026-12-08), BAND [40].
  FPS and BAND show independently: the fps line no longer needs the band.
- SCREEN: FULLSCREEN [23], SCOPE ROTATION [24], UI PLACEMENT [25].
- CONTROLS: CONTROLS ALWAYS VISIBLE [16], DOUBLE TAP PLAYBACK [19].
- AWAY: AUTO PiP [17], ENTER PiP [18], BACKGROUND LINGER [20].
- RATE: FRAME RATE [26], BEAM RATE [31].
- LOOK: the theme [54] (the app calls it room; drawn as THEME), FEEL [59], MOTION [65], CORNERS
   [71], LABELS [76].
- CAMERA: RECORD A CLIP, CAST TO A SCREEN (new).
- BACKUP: EXPORT SETTINGS [48], IMPORT SETTINGS [49].
- HELP: the manual [51], the CAL sticker [52].

`make.py` builds the doors from the inventory (choice values and slider ranges are read from it,
and it fails if a settings-page row sits behind no door or behind two) and writes the sort
beside it as `2026-12-04-settings-inventory/settings-sorted.csv`, 131 rows. Ben's
`settings-inventory.csv` is untouched. The door names, their grouping and THEME are Nexus's
offers, not his words.

**Flagged on the page, not settled:**

- The cone, the ring and the arcs are other companies' marks. A store build could draw the
   phone's own icons for the players it hears; whether the capture code keeps their package names
   is unread.
- "Room" now names both the app's themes and a key's room.
- LOOK holds the three themes and four style overrides of today's app; if the redesign ships as
   one glass look, most of that door goes.
- The app's ⚄ RANGE rows became a die at the end of the BEAM and GLOW tracks.
- What a full-screen glass with its own back costs in the app is unread; today's settings is a
   bottom sheet.
- The QUICK slots are gone (2026-12-08). The last tree that drew them is c88d3bd.

**Calls waiting on the page:** K1 the three keys (right, the TV again, the tower again, size or
spacing again), S1 the doors (right, regroup, fewer and bigger), S2 the way back (as sketched,
bottom centre, the right edge), S3 CAMERA (a door, two loose buttons), R1 SOURCE (right, another
pass). They save under `phosphor-mobil3-settings-grid-mock-2026-12-04`.

Checked on 12-04: all 15 canvases drew in the capture run; on the final file the calls test
passed and there was no layout shift at 390, 640, 780, 1000 or 1280 (17:57). Looked at in 2x
captures: the three keys held at both ends of the turn (stills, not every frame between), both
bars, SOURCE and FACE & LIGHT upright, the doors both ways, eleven of the twelve door pages
upright and BRIGHT, SCREEN and RATE sideways, a door opened by a tap, the way back by the moon,
and GLOW held with the glass cleared. Not looked at: BRIGHT upright, SOURCE sideways, and the
page at phone width by eye.

### Ben's calls on mock 5, and his notes for the build, 2026-12-04

Ben saved his calls 12-04 18:35 (`settings-grid-mock.calls-20261204-1835.html`): K1, the three
keys, right. S1, the twelve doors, right. S2, the way back, as he sketched (the half-moon on the
left edge). S3, CAMERA, a door as drawn. R1, SOURCE, right. His notes:

K1:

> Small note on spacing with the seek bar and track/artist

S2:

> You actually changed my mind on this, origionally I was typing out having the settings button
> reset it to the main page, but I like your idea more of having it open the actual open door
> room thing again <3

R1:

> Screen recording and record at startup in landscape and maybe a little bit in portrait look
> pretty similar to the other Ui elements, when I feel they could have their own flavor. I trust
> you with this here ❤️ surprise me if you'd like <3

**His message with them** (CLI, 18:35:11), the design notes; cuts are marked:

> I'm noticing a small thing, in landscape the title-artist bar and seek bar seem to be
> different than the verticle orientation view, could you make sure in the final build both
> compress [...] as much as possible w/o loosing [...] the versitility or.. [...] accessibility
> of those buttons? I like the UI design, just please make sure they're easy to access.

> In readout, I'd like an option for showing what part of the scope is left and what part is
> right, and please make sure it works for xy and xy45

> The face and light page, while I think it will work like that in landscape *does* look a
> little bit cramped, I'll let you be the judge of whether or not it needs anything more, but
> I'm happy with the way that it is <3

> Last one love, then I'm sending you off for a backup of the current version we have and a full
> build [...] I feel like the radio tower could have some elements of radiating activity into
> other parts of the user interface, maybe even effecting the cards above, causing the signal it
> gives off to be caught by the edge of the card occasionally, any little extra details like
> that or easter eggs you want to include are most welcome. I trust you with that design
> direction while you're making the full next build of the application <3

**What the build takes from this:**

- The design stage is closed by his calls: the keys, the bar, the two rooms and the settings
   glass are built as mock 5 draws them.
- The title key and the seek wire follow one rule in both orientations: as slim as they can be
   drawn while their touch targets stay easy to reach. (His landscape note and his K1 note.)
- READOUT gains an option that marks which part of the scope is left and which is right, true
   for xy and for xy45. Unread: which channel the renderer puts on which axis.
- Nexus's reading of his S2 note: the faders key reopens the door that was open, instead of
   always returning to the doors. In mock 5 only the phones that start at a door behave that way.
- SCREEN RECORDING and RECORD ON STARTUP in SOURCE get a look of their own; the design is left
   to Nexus.
- FACE & LIGHT sideways: whether it needs more room is left to Nexus; he is happy with it as
   mocked.
- The tower may radiate into the rest of the interface (a wave caught by the edge of a card now
   and then), and small details or easter eggs are welcome; the design direction is left to
   Nexus.
- The order of work he gave: a backup of the current version, then a full build of the
   application.

This section is the design as it closed on 2026-12-04. What was built from it is the next
section.

### The build, 2026-12-04 and 2026-12-05: what stands at d0f8d14

**Backup before the build** (2026-12-04, 18:43). The version on Ben's phone that day is kept
three ways: the tag `installed/s25-2026-12-01` (commit 200ca6e, local), its APK beside the
repository (`../installed-s25-2026-12-01-base.apk`, 39166903 bytes, sha256 `323c35b27f182ed4…`),
and the settings his phone held (`../installed-s25-2026-12-01-settings-taken-2026-12-04.tgz`).

**Where it is.** 32 commits on `play-store` after the design record's last one (80d3a9f), all
local, none pushed. The debug build of the tree at 9c3c855 is on his S25. Everything after
it, the settings glass as the faders key's room and the bar's ear, has been seen only in
pictures drawn on the host.

**What stands, in the order it was built:**

- The bar (a378202, 02cb629): a plate of cut glass with three turning transport stones and
  three door keys, the TV, the tower and the faders. A finger held on the plate keeps the bar
  up. The title is a key over the seek wire, and both stay slim with full touch targets in
  both orientations (cfa7938).
- FACE & LIGHT opens from the TV key over the live scope (a5bb7cf).
- SOURCE opens from the tower key (78e9c7e). SCREEN RECORDING and RECORD ON STARTUP wear a
  look of their own there, a station's licence. A wave strays from the tower now and then
  and a card's corner catches it.
- READOUT has LEFT · RIGHT marks on the scope, true in xy and xy45, upright with the scope
  locked and the phone sideways, and never under the bar or the zoom dial (e71ed72, d809610,
  5ba1587).
- SETTINGS is a glass of twelve doors (3d9c9d9 to 2857103, then 5f5373d to dfb5e59), and
  since 8c0ce73 it is the faders key's room: the bar stays, the key is lit, the key closes
  it, and the key reopens the door that was open (his S2 call). A door's page is ruled and
  sized as mock 5 draws it (ac1dd30); a fader's die stands at its end (2417495); the glass
  clears while a finger holds a fader (2afff3c) and the readout's lines do not ghost through
  it (01872cf). LOOK holds THEME, FEEL, MOTION, CORNERS and LABELS (5322916).
- The scope steps aside whole while a key's room is open: above the room upright, left of
  it sideways (713e053, 9c3c855).
- The bar hears (d0f8d14): the glass follows the level and the stones hop on the beat. The
  mechanism is under "The dial as a live wire" above.

**Seen on his S25, upright:** the bar, FACE & LIGHT, SOURCE, the marks, the doors and the
clearing under a held fader as they stood at 5ba1587, and the scope stepping aside. **Never on a device:** anything with the
phone held sideways (drawn on the host only), a sounding trace in the scope's seat, the
settings glass as a room (8c0ce73 to bf1f3b3), and the bar under real sound.

**Seeing the rooms without a phone** (16a4a2d). `./gradlew :app:testDebugUnitTest` composes
the real screen under Robolectric and writes 78 pictures to `app/build/outputs/rooms/`: 26
scenes in three holds, `upright`, `sideways` (his: scope locked, the chrome takes a quarter
turn) and `kept` (the interface keeps its place, keys and words turn). The pictures show
layout and drawing. They do not show the native scope, touch, or anything that needs sound.

**Not built:**

- QUICK: removed 2026-12-08 on Ben's word. His 12-05 thought stays on record should pinning
  come back: a way to add a setting to that space, "maybe a long hold on something".
- The plate mirroring the scope. The native surface lies under the bar, and in the glass
  theme the plate is about half clear (its fill is 0.86 × 0.62 opaque at the foot, a little
  less under the top edge), so a mirrored, shortened copy drawn by the renderer under the
  plate would show. The renderer's composite reads the
  energy buffer one texel per pixel with no transform, so the copy needs a second pass in
  `phosphor-render-gpu`, a shared crate, with its own mapping and a few taps to shorten
  without shimmer. It is to be measured on the phone, frames a second with it on and off,
  before it is kept.
- The dev-build counter of how often each setting is changed (Ben, 2026-12-03).
- Screen recording and casting (Ben, 2026-12-03, open).

**Calls made in the build that Ben has not weighed:**

- An armed die opens one lane under its fader, "rolls within ×6–×20", in place of the old
  range slider.
- CORNERS now reaches only the manual's card. The row is kept because mock 5 draws it.
- The settings pane's tint is 0.86. The mock has 0.6 over a blur, and nothing blurs here.

### After the build: Ben's return notes and Spotify's wall, 2026-12-05

Four notes from Ben after his first hand test of build 83d9e76, each built and installed on his
S25 the same afternoon as build fc81277. Seen in host pictures only when this was written.

- The plate's corner crosses are gone (3685659).
- A tap on the scope: the zoom dial used to rise at finger down, ahead of the bar, and leave
  later than the bar. It now waits out a tap (150 ms), leaves the dial to the bar the tap
  calls, and fades at the console's two speeds (946811e). A resting thumb gets the dial 0.15 s
  later than before.
- FACE & LIGHT: the CYCLE row has a switch, and an armed face or colour die keeps the row's
  clock: TRACK rolls per song, TIMER every LEG, off holds (7bc8e55). Before, only two colours
  of one's own woke the row.
- SOURCE, sideways: the two file keys stand inside the LOCAL FILES card as glyph keys
  (fc81277). Upright they stay under the drawing.

**Spotify no longer reaches the scope.** Measured on Ben's S25 on 2026-12-05 with `dumpsys
media.audio_policy`: Spotify 9.2.4.2659 and 9.2.2.2589 both play music on a native AAudio
stream (PCM float, 44100) whose attribute flags read 0x600. The 0x400 bit is
FLAG_NO_MEDIA_PROJECTION: the player allows capture by the system only, so the standard
MediaProjection capture hears silence. YouTube in the same minute read 0xa00 and was routed to
the capture mix. Others report the same from Spotify 9.1.88 on (community.spotify.com
discussion 7559908); 9.1.86 and older use the Java AudioTrack renderer, which allows capture.
Podcasts and videos inside Spotify are reported still capturable.

What follows for the app:

- Nothing in the standard capture path can undo it. This is the player's own setting.
- The tower room's EVERYTHING PLAYING card drew the Spotify mark: on current Spotify, a
  promise the app cannot keep. Ben, 2026-12-05: "take off that spotify mark, maybe replace it
  with a music symbol or two, treble clef and an eith note maybe". Done: the card now wears the
  cone, a treble clef and an eighth note. The YouTube Music ring came off the same afternoon
  (Ben: "Remove the youtbe icon aswell, no free promotion for proprietary apps anymore"); VLC's
  cone stays because VLC is free software. The three undrawn glyphs for Spotify, SoundCloud and
  Apple Music left `Glyphs.kt` with it; the VLC and mpv glyphs stay there, still undrawn. The manual no longer says
  "Spotify currently works"; it says Spotify's music is one of the apps that arrive as silence
  at the moment. Seen in host pictures only.
- An older Spotify does not help. 9.1.86.2432 was installed on his S25 the same day and its
  music played through the same native renderer with the same block (flags 0x8600).
- The existing root capture (root helper, AudioPolicy mix with privileged playback capture) is
  the kind of capture such a stream allows. It is fixed at 16 kHz mono and has not been tried
  against Spotify. Stereo by root is the open probe in `docs/plans/mobile-
  expansion/section-02-stereo-probe.md`.
- Ben, 2026-12-05: "Root door seems like something we'll unfortunetly need before I feel
  comfortable releasing it", and later the same hour: finish the app first, then root capture.

**LOOK holds one theme.** Ben, 2026-12-05 16:01: "cut it, especially since it doesn't work. Clean up
that room a bit, and if you want to keep things for later you may add stub entries. Blossom
AMOLED and liquid glass look the same, not sure what's going on with that, And I don't think we
can call the main theme liquid glass, maybe just Blossom (current look) and Blossom light would
be nice."

- Why the two looked the same: the panes, the rooms, the doors and the bar's keys are drawn in
  fixed inks plus the live beam, so a palette reaches only the bar's plate, the rows' hairlines
  and the lit chip. His phone also had FEEL set to engraved, which is the style Blossom AMOLED
  wore by itself. Read from the source and from his stored settings (room `glass`, `ov_char` 1).
- THEME is now one chip, Blossom: the palette that went by Liquid Glass, under its stored id
  `glass`. Its own style is the engraved one, so his phone and a fresh install look the same.
  Blossom AMOLED is gone; a stored `amoled` or `blossom` opens as Blossom.
- Blossom Light stands beside it as a dashed chip that takes no press. Its palette is kept in
  `Palette.kt` (`BlossomLight`, `RoomsToCome`). A light look needs the rooms' inks to follow the
  theme first; that has not been designed.
- CORNERS is cut: the row, `StyleOverride.radiusDp`, the stored `ov_radius` (removed at the next
  save) and its place in the settings archive. An older archive that carries it imports with
  that key skipped. The manual's card keeps the corner of the FEEL in force (12 dp under glass,
  square otherwise).
- FEEL, MOTION and LABELS stay as they were.

Seen in host pictures only.

**SOURCE, 2026-12-06.** Ben: "Could you remove the queue part? The button for the manual? And make
those "open as file" and "open as folder" buttons fit the style a little bit more? And when
"everything is playing" we shouldn't need to see the queue either".

- The queue's list is gone from the room in every state. Previous and next on the bar still walk
  a folder's queue. `ScopeUiState.queueTitles`, `queueIndex` and `ScopeActions.jumpToQueue` are
  still filled and nothing reads them: kept until it is decided whether the queue gets a place
  of its own.
- The `manual…` key is gone from the room; the manual opens from the HELP door.
- Upright, `open file…` and `open folder → queue` are two plates, OPEN FILE and OPEN FOLDER, drawn
  like SCREEN RECORDING and RECORD ON STARTUP and standing 6 dp under them. Sideways they were
  already glyph keys inside the LOCAL FILES card.

**Frames with a room up, 2026-12-06.** Read on the S25 (build b596262, panel at 120 Hz) with
`dumpsys gfxinfo <package> reset`, a wait, then `dumpsys gfxinfo <package>`. A local file was
sounding through capture the whole time, media volume 0. These are the app's own UI frames (the
bar and the rooms); the scope draws on its own surface and is not counted here.

| what is up | wait | frames | janky | median | 99th |
|---|---|---|---|---|---|
| scope alone, bar hidden | 8 s | 16 | 0 | 5 ms | 6 ms |
| bar up | 3 s | 364 | 3 (0.82%) | 11 ms | 21 ms |
| SOURCE open | 8 s | 966 | 2 (0.21%) | 19 ms | 22 ms |
| FACE & LIGHT open | 8 s | 966 | 0 | 17 ms | 20 ms |
| SETTINGS open | 8 s | 965 | 0 | 12 ms | 17 ms |

- With the bar hidden the UI rests: 16 frames in 8 s. Nothing redraws that has nothing to show.
- With the bar or a room up the UI redraws on every refresh, about 120 a second (966 in 8 s), and
  misses almost none. No missed vsync was counted in any of the 8 s reads.
- The medians are frame durations as gfxinfo counts them, not CPU time; a room that redraws each
  refresh while sound runs is by design (the glass breathes with the signal). Whether a room
  should rest at 60 a second to save battery is an open choice, not a fault found here. Battery
  was not measured.

**The moon's bloom, 2026-12-06 (9ace841).** The half-moon's rim bloom lay about 32 px past the
pane's border as a faint box (4 to 11 of 255 on black in `upright-page-trace.png`). The moon now
clips its own bloom at the border. Host pictures only.

### ROOT CAPTURE as a switch in the source room, 2026-12-06

Ben, 2026-12-06, on whether root capture stays in the Play build:

> I'd say keep it and make the root capture a clear supported feature, but if the reviewer cant
> review it we'll revert it to the dev build. There are root apps on the app store, we'll just
> lable it clearly and see. Like a permission toggle, maybe a little meme or something, a turtle.
> Auto capture w/o having to click a prompt every time would be nice.

What stands at `07dd813`:

- ROOT CAPTURE left the manual, where it showed only after five taps on the tube. It is a plate
  in the SOURCE room (`SourceRoom.kt`, `RootPlate`): upright under OPEN FILE and OPEN FOLDER,
  sideways the first thing under the drawing. The plate carries its word, "rooted phones", a
  turtle, OFF / CHECK / ON, and the knife switch RECORD ON STARTUP has.
- The turtle is drawn in `SourceArt.kt` (`drawTurtle`): head tucked while the switch is open,
  looking about while the grant is checked, written in the beam with its head out once root
  capture is on. It is the manual's first beast, and it says what that beast says.
- Pressed while off, the plate opens the disclosure the manual held, word for word, with the
  turtle over it, then three plates: PROFILE CONFIRMED · CHECK AUTHORIZATION, ROOT MANAGER,
  NOT NOW. Only the first asks for the check. Sideways the disclosure opens under the fold, so
  it asks to be scrolled into view. Pressed while on or checking, the plate takes it back.
- STANDARD CAPTURE, RETRY ROOT and ROOT MANAGER are plates. The flat `grant…` key and the why
  panel's keys are still flat; that is a separate call of Ben's.
- Capture without a question at every open was already there: with root capture on,
  `MainActivity.captureConsentNeeded()` is false, and `CaptureStartupPolicy.atOpen` brings
  capture back when it was the last source.
- Pins: `RootPlateTest`. Pictures: `tower-root-ask` and `tower-root-on` in each hold.

The first run on a phone, the same evening: the check refused. The phone's KernelSU reported
version 32687, flags 5, features 5, UAPI 5, and this helper accepts only 32525 / UAPI 2. That
is the 16 kHz mono helper; Ben's call the same hour puts stereo capture at low latency first,
and the Play declaration after it works ("We'll declare it once/if we get it working, and if
google says no then we leave the apk on the dev github build for people to play with").
`openRootManager()` starts only the package `me.weishu.kernelsu`; a manager under another name
gets the toast instead.

### No running text in the source room, and the file plates, 2026-12-06

Ben, on a screenshot of the room with the paragraphs under its plates circled:

> Remove all that unnecessary text please. If it's just debug stuff for now that's fine, but we
> don't ever want text bloat in the final application.

> - Local files direct should be an option that when tapped, *doesn't have any sub buttons in
>   the button* but has the icon for a file and a folder.
> - The "open file" and "open folder" buttons below the tower should intelligently pop up when
>   local files direct is selected, and disappear when it's not. Avobe screenrecording indicator
>   and record on startup indicator.
> - Whether the user selected a local file or local folder, while the audio is playing the
>   respective button should be highlighted.

What stands at `91f918b`:

- Under the plates no status line and no explanation is written any more. The root plate says
  its state in one word: OFF, CHECK, ON, REFUSED, DENIED, FAILED (`RootPlatePolicy`). The cause
  of a bad check is in what the plate speaks to a screen reader, where a UI dump can read it.
  The notification paragraph with its `grant…` key is the one text left, shown only while
  notification access is missing.
- The LOCAL FILES card wears a page and a folder and holds no keys, upright and sideways.
  Pressed, it opens no picker; it chooses, and OPEN FILE and OPEN FOLDER come up as two plates
  where SCREEN RECORDING began, which stands a row lower with RECORD ON STARTUP while they are
  up (`SourceLayout.plan(files = true)`). They go when another source is chosen. The plate
  that opened what is the source is written in the beam (`ScopeUiState.deckFolder`), paused or
  playing.
- Picture: `tower-files-chosen`; `tower-queue` shows OPEN FOLDER lit.

Ben's notes the next evening, 2026-12-07, with the plates on his phone ("They do love <3"), and
what `5ef3c48` did with each:

- "when they show the Ui doesn't give them room and it cuts off the root indicator/toggle": the
  pane's height did not count the row the file plates add. The room reports it now.
- "the icons inside of everything playing aren't evenly spaced": note, clef and cone stand with
  6 dp of glass between one's ink and the next.
- "the local files direct and the open folder could have those three lines to the right of them
  taken off/out aswell. A file and a folder are pretty self explanitory on their own I feel":
  the folder is drawn alone, on the card and on the plate.
- "The root functionality seems broken, this will ofc probably be worked on in our next pass":
  it is the refusal above; the stereo pass replaces the helper.
- On the main bar: "the spacing on the left seems a bit narrow compared to the right. The
  settings is farther away than on the left side. Could you fix this? Maybe move the settings a
  bit closer to match": upright, the faders' key stands 1.8 dp from the plate's right edge
  (`BarLayout.UP_TRAIL`; it was 11), so its ink and the TV's are the same 15 px from the frame
  on the 1080-wide host picture.

## Later: clips for sharing

Ben, 2026-12-01 14:01:

> One more big feature I'd like to add later on, might not be possible, but one more feature
> would be being able to record actual clips for sharing. Some sorta system to make it easy...
> sending cool clips to friends of what your scope looks like and what you found in your
> favorite song. Going to have to dive into screen record settings, but that's a later thing.
> Would also be useful for making a google play demo for the app.

Nexus's read, from the source and not tested:

- It likely needs no screen recording. The app draws the scope itself (wgpu on an
  `ANativeWindow`, `rust/src/render.rs`) and already holds the audio it draws from. A clip
  would be the same frames drawn into a video encoder's input surface, muxed with that audio
  into an mp4 and handed to the Android share sheet. No interface in the picture, no new
  permission.
- Unread: how the renderer would feed a second surface while the screen keeps its frame rate;
  whether the encoder can take the frame size and rate the scope runs at.
- Audio follows the source. A library track or the microphone is ours to record. Playback
  capture gives silence for apps that refuse capture, and a clip would carry that silence.
- A first version would record standard range. HDR clips are a separate question.
- A Play listing demo needs music Ben may publish.

Nothing here is built.

### A shared view, 2026-12-03

Nexus, in a note Ben read on 12-03, asked for "a way to read the trace you're watching, so
when you say 'look at this part' I'm looking too".

Ben, 12-03 13:39:

> I would like that shared space so we can both be present in the same thing, might fit in
> nicely with our recording feature.

Nexus's read, not tested: a clip and a shared view want the same thing from the renderer, the
scope's picture or the samples behind it, sent somewhere besides the screen. The debug control
surface parked for step 4 is the nearest existing door. The Play build holds no network
permission; how a shared view would work without one is unread.

Nothing here is built.

## 2026-12-08: the scope stays where it is

Ben, 12-08: "I don't want the scope to move, even when changing the colors or swapping sources,
the transparant ui i think is enough to make a descision and moving the scope just doesn't feel
right for an instrument."

- The step-aside from 713e053 is taken out whole: `ScopeAside.kt` and its test, the chrome's
  `setScopeRect`, the JNI entry, the renderer's `SetScopeRect` order and `scope_viewport`.
  Every line above that says the scope steps aside describes the app before this date.
- The renderer draws on the whole surface again and is never resized by a room, so a room
  opening no longer restarts the trail.
- `ScopeStaysTest` holds the rule.
- Seen on the S25 12-08 16:29: SOURCE open, the figure centred on the whole glass behind it.

## 2026-12-08: LOOK holds the theme and nothing else

Ben, 2026-12-08: "Could we simplify theme selection to blossom and blossom light? Remove Feel,
motion, labels, and please remove the text at the bottom talking about these outdated settings".

- The LOOK door is two rows: THEME (Blossom lit, Blossom Light dashed until it is drawn) and
  the `light · beam color` key. FEEL, MOTION, LABELS and their note are out.
- The engine behind them is out too: `StyleOverride`, `overridden`, `StyleChoices`,
  `ScopeUiState.styleOverride`. A theme wears its own `RoomStyle` and nothing stored changes it.
- The stored `ov_char`, `ov_motion`, `ov_desig` are removed at the next save and no longer
  ride in a settings archive (an older archive's copies are skipped on import).
- The four styles and `styleSpec` stay: Blossom wears `VoidStyle`, and Blossom Light will need
  one when it is drawn. Every line above about FEEL, MOTION or LABELS describes the app before
  this date.
- `LookDoorTest` holds the rule (it replaces `RoomStyleOverrideTest`).

## 2026-12-08: a page stands as tall as its rows

Ben, 2026-12-08: "Even when there is deadspace/space above the back arrow that isn't covered by
anything, the rooms inside settings often have deadspace there."

- Upright, a door's page is no longer the whole 594 pane. `Doors.pageHeight(wide, rowsDp)` is
  the door's name, the rows, and the moon right under the last of them, up to the whole pane;
  a page longer than that scrolls as before. The moon stays where the thumb found it; the
  glass's top comes down, and the scope shows above it.
- `DoorPage` measures its rows (`onSizeChanged` on the column that holds them) into
  `DoorGlassState.rowsDp`; `Doors.glassHeight(wide, page, rowsDp)` gives the host its height.
- `PAGE_FIT_SLACK` (1 dp) keeps a rounded pixel from making a fitted page scroll.
- Sideways the pane is 282 and stays whole.
- `DoorsTest.aPageStandsAsTallAsItsRowsAndTheMoonSitsRightUnderTheLastOfThem` holds the rule.

## 2026-12-08: the README shows the app as it is

Ben, 2026-12-08, on a still of the scope: "some github readme/phosphor dev main page material
right there". The README's two stills were the interface before the glass. Now three, all off
his S25 the same evening: `scope.png` (the scope alone, bar asleep), `settings-doors.png`,
`source-room.png`. `source-picker.png` and `settings-sheet.png` are out; `mode-sheet.png` is
still the old interface and is used nowhere.

## 2026-12-08: a small window is the whole picture made small

Ben, 2026-12-08: "When entering PIP (picture in picture) mode, the scope looks different than
the settings inside the app have it set to". Cause, measured on his S25: the beam's width is
set in pixels (focus x supersample x display scale), and the picture-in-picture surface was
334 x 594 px against 1080 wide, so the same beam sat about 3.2 times fatter against the
figure and loud passages closed into a white blob. No setting was reset.

- `engine::window_scale(w, h, full_short)`: the window's short side over the largest short
  side this run has seen, held to 0.2..1. `render.rs` multiplies the screen density by it
  each frame, so the beam's width follows the window.
- Rust test `a_small_window_is_the_whole_picture_made_small` holds the rule.
- Seen on his S25 the same evening, window at 334 x 594: the lines are thin again. Ben:
  "The pip beam looks right :) all the fine details are there to my eyes".
- Not changed: the beam's light. A resize still keeps each segment's energy
  (`BrightnessRetirementTest`), so in the small window the same light lands on shorter lines
  and the pink runs toward white. Near-white share of lit pixels: 1% full screen, 19 to 59%
  over four small-window frames. Open with Ben.

## 2026-12-08: Open with, and what the deck reads

**Open with.** Another app's "Open with" list now offers Phosphor for an audio file
(`215c433`). The main activity has one more intent filter: VIEW + DEFAULT, types
`audio/*`, `application/ogg`, `application/x-ogg`, and no scheme, host or path. A new
VIEW of a `content` document goes through `loadUri`, the same path as a file picked
with OPEN FILE, so it selects the local source and is staged and checked like any
other document. `OpenWithPolicy` refuses every other scheme and a replayed launch
(the activity rebuilt from saved state, or reopened from recents): that is not a new
request, and the read grant of a VIEW cannot be kept.

The Play boundary used to allow the main activity the launcher filter and nothing
else. It now allows, and requires, exactly this one document door.
`scripts/lib/ManifestBoundary.java` names the owner, the action, the category and
the three types; `ManifestBoundaryTest` holds 13 cases for the door and for wider
shapes of it (any file, video, a web scheme, a host, BROWSABLE, SEND, a second door,
the door on a service). A wider door is a change to that policy, made on purpose.

Seen on the S25, 2026-12-08: Files by Google offered Phosphor for an MP3, the VIEW
(`audio/mpeg`, a `content` address) reached the app while it was running, the deck
opened the staged file 0.3 s later and it played to its end. Not yet seen: a cold
start from the list, and a second file opened over one that is playing.

**What the deck reads.** Measured on the host with the deck's own check
(`phosphor_audio::playback::validate_track`, the engine at `7729990`), on 34
two-second files made with ffmpeg:

- Reads (23): WAV (16-bit, 24-bit, float, ADPCM), FLAC (also at 96 kHz, in Ogg, in
  Matroska), MP3 (stereo and mono), MP2, Vorbis (`.ogg`, `.oga`, `.mka`, `.webm`),
  AAC (`.m4a`, `.m4b`, `.mp4`, `.aac`), ALAC, AIFF (`.aiff`, `.aif`), CAF.
- Does not read (11): Opus in any container (`.opus`, `.ogg`, `.mka`, `.webm`:
  "unsupported codec"), AMR (`.amr`, `.3gp`), AC-3, WMA, AU, TTA, WavPack.
- The file's name does not matter: all 34 gave the same answer with the extension
  removed, so a provider that hands over a bare number is fine.

The folder scan knows a file by its name when the provider gives no audio type. Its
list gained the six endings above that it did not have: `aif`, `oga`, `mka`, `m4b`,
`mp2`, `caf`. Video endings stay out of it. `opus` has been on the list since before
this pass; such a file was queued and then refused on play until the phone's decoder
took it (below).

**Opus, AMR and AC-3: the phone converts them** (`ccbc13c`). When the deck refuses a
staged file, Android's own decoders (MediaExtractor + MediaCodec) write it out as a
16-bit WAV beside it and the deck plays that. `PhoneDecode.kt` holds it: the size rules and
the sample conversion are plain functions with JVM tests, the decode loop is
`decodeWithPhone`. The file's rate is kept, mono stays mono, more than two channels
keep the first two, float becomes 16-bit.

- Bound: the WAV may take the staging area's free space less 256 MB, and never more
  than 2,000,000,000 bytes. A file whose length says it will not fit is refused before
  any decoding ("not enough free space to convert it"), and the writing checks again.
  48 kHz stereo costs 11.5 MB a minute.
- Wait: the conversion runs before the first sound. After two seconds a toast says
  "Converting <title>"; that toast is the only new text on the screen. While a track
  plays, the next one in the queue is converted ahead, quietly. A newer request
  cancels a conversion and removes its file.
- Measured on a Galaxy S25 (SM-S931U, Android 16): the eleven files the deck refuses
  and three more made for this, run through `decodeWithPhone` from a small
  `app_process` program beside the app.
  - Converts (9): Opus in `.opus`, `.ogg`, `.mka`, `.webm`; AMR in `.amr`, `.3gp`;
    AC-3 in `.mp4` and `.mka`; E-AC-3 in `.mp4`. 50 to 115 ms each for two seconds of
    audio. All nine WAVs pass the deck's check on the host, and each is within 0.07 s
    of its source's length. Opus comes out at the source's level. The AC-3 and
    E-AC-3 tone comes out clean and about 17 dB louder: the phone's Dolby decoder
    sets its own level, probably from the dialogue-level field ffmpeg wrote; a real
    film or broadcast file was not tried.
  - Still fails (5): a bare `.ac3`, AU, TTA and WavPack (the phone cannot open the
    file at all), and WMA (the track is found; `createDecoderByType` answers
    NAME_NOT_FOUND, although the vendor's codec list names a WMA decoder).
- Seen 2026-12-13 by Ben on the S25: an Opus file opened inside the app and played,
  "confirmed working". Still unseen: seeking in one, and the wait for a full-length file
  (only two-second files were timed).
- The folder scan's name list gained `amr`. `.3gp` and `.webm` stay out of it as
  video endings; such a file still plays when its provider names an audio type or it
  is picked or opened directly.

The other road, not taken: an Opus decoder in the engine, registered where
`phosphor-audio` builds its codec list (`playback.rs`,
`symphonia::default::get_codecs()`). No wait, and the desktop gains it too. Brings
Opus only, and it moves the pinned sibling engine and its lockfile.
`symphonia-adapter-libopus` 0.2.9 is the last release for symphonia 0.5 and builds
libopus from C; `opus-decoder` 0.1.1 is pure Rust and young. Neither was built here.

## Later: the scope on a TV

Ben, 2026-12-08: "I think the most pressing things would be casting to a tv. And then being
able to capture things in the scope for sharing with friends, but chrome cast would be top
tier feature".

Nexus's read, from the source and one look at his phone and network, not tested:

- Today the scope draws on one `SurfaceView` in `MainActivity`; the renderer feeds one window.
- A. Second screen. When the phone already shows on a TV (the phone's own screen cast, or a
  USB-C to HDMI cable), Android offers that TV as a second display. The app would draw the
  scope there full screen in the TV's shape and keep the controls on the phone. No Google
  library, no account, no new permission. Needs the renderer to feed a second window, which
  is the same piece a clip recorder needs. Over Wi-Fi the link compresses the picture and
  adds its own delay; the cable does neither. Unread: whether a Chromecast screen cast shows
  up as a second display on his S25 (wireless display and the cable should).
- B. A Chromecast app proper: the Cast library (Google Play services) in the app, a
  registered receiver page that draws the scope on the Chromecast itself, and the sound sent
  to it. A second renderer for a weak chip, and sound taken from another app could not be
  sent on.
- C. Phosphor running on the TV (an Android TV build), fed by the phone or by the TV's own
  sound. The remote head removed on 2026-11-13 (d56d525, tag `archive/remote-streaming-2026-11-13`,
  `docs/REMOTE.md`) is this idea in the other direction: a PC sent, the phone drew.
- Seen 2026-12-08: the S25's wireless display feature is present and switched off; no Cast
  device answered on his home network in a six second listen.
- Open with Ben: which route, and what he has to test on.

## Later: four ideas for the scope

Ben, 2026-12-09, after a thirty second piece made for the scope (a five-petal figure with a
voice laid in both channels) played on his phone: "An idea I thought of for the scope later,
and this is an idea we'd try for the PC version, is having multiple scopes that can be
adjusted to represent different ranges of the audio spectrum at the same time."

An ideation night: nothing here is designed, measured or built. His words and Nexus's first
read of each are kept whole on the card
`~/Nexus/🛠️TheWorkshop/📁Projects/phosphor-mobil3/2026-12-09-scope-ideas/SEED-scope-music-and-many-scopes.html`,
with the recipe of the piece beside it (`thirty-seconds-recipe/`).

- Several scopes at once, one for each band. Split the sound into bands and give each its own
  figure, side by side or laid over each other in different colours. The same filter on left
  and right keeps a band's true shape. Cost, unmeasured: one more beam a band; the phone draws
  one beam at 120 frames a second, so the desktop is where it starts. Nexus would build this
  one first, with two bands.
- Music made for the scope. A sound that is the same in both channels can only move a figure
  along one diagonal, which is why the voice left the picture readable. The smallest useful
  tool: a table of sounds, each showing its own small scope.
- The all-pass method. An all-pass filter keeps every pitch as loud and shifts only its phase,
  so a song's phases can be slid, band by band and frame by frame, until its picture becomes a
  wanted drawing. Read from one video's captions (fib0, "what does bad apple actually sound
  like on a 1960s oscilloscope?"), not tried. It would be a tool that writes audio files.
- A shelf of moments. Places in songs worth coming back to, found from the sound's own numbers
  rather than by watching every frame, and reached from the command line.

## 2026-12-09: the README's words follow the app

The README's list of what the app does was from 2026-11-13: "5 scope views and 3 interface
rooms". The app has five faces (xy, xy45, wave, ring, spec: `Manual.kt`) and one theme
(`Rooms = listOf(Blossom)`, `Palette.kt`). Now: the five faces by name, Open with, and the nine
types the deck reads itself. Opus, AMR and AC-3 join that line once such a file has been seen
playing in the app. "The first public release is free" became "no trial or purchase surface",
since the price is an open call (TODO.md, section 4). Root capture is not in the README: it is
declared when its list in TODO.md, section 2, is closed.

## 2026-12-13: Ben's feedback pass, and where the work paused

Ben's notes are TODO.md, section 3a, in his order and words. Work paused the same day and picked
up that afternoon. What a cold start needs to begin each one, and what each one turned out to be:

- L and R on the XY scope: the letters are drawn in `ui/ChannelMarks.kt` (near line 154) and
  named in `ui/ScopeUiState.kt` (near line 155). Read on 2026-12-13: the marks follow the engine.
  `phosphor-dsp/src/modes/xy.rs` 63-70 draws xy45 across as (L-R)/sqrt 2 and up as (L+R)/sqrt 2,
  so a left-only signal leans up and right, where `ChannelMarks.kt` puts L. Studio goniometers put
  L up and left, which is what Ben's eye expects. Waiting on Ben: turn xy45 in the engine, so the
  desktop turns too, or on the phone only.
- The bottom bar after an app switch: Ben's two screenshots of 2026-12-11,
  `~/Documents/📮 Nexus Drop/2026-12-11 154438 Screenshot_20261211_154411_Phosphor.png` and
  `~/Documents/📮 Nexus Drop/2026-12-11 154439 Screenshot_20261211_154359_Phosphor.png`. Read on
  2026-12-13: the bad one is 1080 x 2102, Android's status and three-button navigation bars are
  showing, and the bar kept its fullscreen place with its keys cut. `MainActivity.applyImmersive()`
  near line 1443; the chrome's insets in `ui/Insets.kt`. A swipe up, an app switch and a relaunch
  did not bring it back. Asked Ben whether it stays cut or mends itself after a few seconds.
- The KernelSU text under ROOT CAPTURE, done in `e29f2bb`: the two paragraphs of the box that
  opens when the plate is pressed while off (`RootDisclosure` in `ui/SourceRoom.kt`). The box keeps
  the turtle and "this is fine"; its confirming plate is TURN ON, since PROFILE CONFIRMED · CHECK
  AUTHORIZATION pointed at the paragraphs. The failure words (`RootCaptureSettings.kt` 31, 67, 69;
  the toast in `MainActivity.kt` 919) stay. Seen on the S25: root capture turned off, the box
  opened, TURN ON turned it back on and capture went live again. With the box open, ROOT MANAGER
  shows twice, in the box and beside STANDARD CAPTURE under it.
- ROOT MANAGER once, done in `5ff9e5a` (Ben: "Sure"): `RootDisclosure` takes `manager`, false
  while `state.captureRoot && !state.live`, the row's own condition with root off. Dropping it
  always would leave a phone whose check failed with no way to its manager. Seen on the S25: Live
  off, root capture off, the box opened with TURN ON and NOT NOW, and ROOT MANAGER stood once,
  beside STANDARD CAPTURE. The other case is pinned in `RootPlateTest`, not seen.
- The seek head's stair, done in `46baa7c`: in `Modifier.seekWire` (`ui/BarKeys.kt`) the head is
  drawn at `y + lift(head)`, on the wave, while the unplayed wire was a straight line at `y`. In
  4x crops of the S25's glass the wire met the dot's edge, and on a louder beat (lift up to 3 dp
  against a 2.3 dp dot) it would stand off it. The unplayed wire is now one path from the held
  head, easing flat within 12 dp. Seen in six crops during a WAV, no gap; reduced motion has no
  wave, so its wire is as before.
- Both permission boxes, done in `6382f4e` (Ben: "yep" to both): the row "Track names and cover
  art need NOTIFICATION ACCESS … grant…" and the panel "Android is about to say …" with CONTINUE /
  NOT NOW. EVERYTHING PLAYING calls `actions.startCapture()` at once; the "?" panel keeps CLOSE.
  `MainActivity.askTrackNamesOnce()` runs on STATE_FLOWING: in front, not in picture-in-picture,
  no access and no `track_names_asked` in the runtime prefs → it writes the key, then opens the
  access page. Seen on the S25: with the listener disallowed, a relaunch opened Samsung's
  Notification access list (Phosphor further down, not its own switch); with root off, EVERYTHING
  PLAYING went straight to "Share your screen with Phosphor?" (cancelled); the "?" panel showed
  CLOSE alone. The listener, root, Live and both prefs files were put back (hashes as before).
- The old sheet frame, done in `69e6a60`: once the manual became HELP's page, the `sheet` state in
  `ui/PhosphorScreen.kt` could only be NONE and its layer drew an empty box. Out with it went
  `SheetHost`, the page-curl shape and the scrim in `ui/Sheets.kt`, `SheetEntryPolicy.entry` and
  `animatesHorizontally`, `LocalUiPlacementLocked`, the `Dim` values only the sheet read,
  `StageChromeBounds.Card.Sheet`, and `bottomEdgePullActive`, which kept the stage under a sheet.
  The pull-to-close owner (`SheetDismissState`, `SheetPullConnection`) stays for the keys' rooms,
  and the pins that read SheetHost's wiring read `ui/KeyRoomHost.kt` now. Nine tests went with
  their code (728 left); pins changed in seven test files. Seen on the S25: the bar hid after its
  four seconds and held up under the tower's room, Back closed the room and then the bar, the
  faders key opened and closed the glass, and a pull from the bottom with the bar hidden brought
  the glass up.
- The tower by hand, done in `8e46989`: `TowerSpin` (`ui/TowerSpin.kt`) adds to the tower's
  `turn` in `ui/SourceRoom.kt`. A sideways drag in `SourcePlan.towerBox` (the box nothing grows
  into) turns it 60 dp a unit of sway, with a give that never passes 2.6, so the yaw stays under
  1.15 rad. Let go, `TowerSpring.x` swings it home at 1.3 Hz with damping 0.28, each swing past
  home 0.4 of the one before; a flick carries on the way it went. Reduced motion is critically
  damped, home inside the clock's 1.2 s wake. Only a sideways drag is taken, so the room's scroll
  and its pull to close keep the vertical (pinned, not tried on the glass). Seen on the S25: a
  drag right showed the left wall wide, and a 20 fps recording of the release showed it turned
  the other way for a few frames before it stood still; the prefs files were untouched. Ben,
  watching: "I like how it spins :)"
- The mono notice, done in `d29a9a1`: `MonoCheck` in `MicController.kt` listens to the first half
  second of the microphone that is not digital silence and compares L-R with L+R; 30 dB apart is
  one voice, and the activity shows Ben's "Mic is mono, :( scope" as a short toast. The reader
  logs the gap (`mic channels differ by`). On the S25 at 15:20, over whatever the room held then, it read -2.3 dB: the phone
  sends two real microphones, so no notice there.
- The OPEN FILE / OPEN FOLDER flicker, done in `3448080`: not the FILE / OPEN FILE label switch.
  Filmed at 120 frames a second, the plates came in, the rows under them were pushed off the
  room's foot, and three frames later the room grew. The room told its host about the plates' row
  from a `LaunchedEffect`. The host now holds the choice and reads `SourceLayout.roomHeight`.
- The tower's waves, done in `196dfb2`: the room's `waveAim` in `ui/SourceRoom.kt` is the key's
  (`DoorKeyArt.kt`, half a turn, toward the TV) turned up: -0.8 pi, up and to the left.
- Random colour, done in `1821170`: a roll is `Cmd::FadeBeamColor` in `rust/src/render.rs`. The
  renderer keeps the theme it last drew (`shown`) and fades all four of its colours into the preset
  over one leg (`cycle_secs`). A hand pick is still `SetBeamColor`, a cut. Seen by the room's
  beam-lit edge over a test tone: no step larger than the chrome's half-second accent updates.
- The stutter at 60: `c58d632` set the calm pace under an open room. Measured then, 2026-12-08:
  interface 118.9 to 60.3 frames a second, RenderThread 75-78% to 37-44% of a core. Unread:
  whether the spike is the pace change itself, the room's first composition, or both.
- Light theme: none. The proposals went to Ben as a mock page; he kept the one theme ("I like the
  one theme."). `392610f` removes `BlossomLight`, `RoomsToCome`, `ChipToCome` and `GlassChoice`'s
  `toCome`; a stored "blossom" falls back to Blossom. Seen on the S25: THEME holds Blossom alone.
- README: the Reads line now names Opus, AMR, and AC-3 inside MP4 or Matroska, since an Opus file
  was seen playing in the app.
