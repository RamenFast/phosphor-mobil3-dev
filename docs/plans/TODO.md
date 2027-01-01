# phosphor mobil3: what is left

Written 2026-12-08 on branch `play-store`, from the milestone list Ben asked for that day and
his answer to it. In the order he set. Tick a box with its commit or its evidence.

The dev build is a stable checkpoint as of this date: tag `checkpoint/dev-2026-12-08`.

To pick this up cold: this page is the order, [../dev/STEP-3-ESSENTIALS.md](../dev/STEP-3-ESSENTIALS.md)
is the record (one dated block a change, newest last), and the calls only Ben can make are
gathered under "Open with Ben" at the foot.

Paused 2026-12-13. The next work is section 3a, Ben's feedback pass of that day.

## 1. Now: the manual

Ben, 12-08:

> I'll let you completely rewrite it however you'd like, but getting the theme working is #1
> priority with that, and keep it pretty (maybe include a couple symbols here and there) as
> examples and things like that.

- [x] The manual wears the app's theme. `1eee16e`: it is HELP's own page on the settings glass,
      and the old sheet is gone.
- [x] Short sections, a few of the app's own marks drawn beside what they explain. `1eee16e`;
      held sideways it folds at TOUCHING THE SCOPE, `6d97d0f`.
- [x] Its links answer. `1eee16e`: the privacy link points at `PRIVACY.md` on this repo's
      `play-store` branch. All five answered on 2026-12-08. Ben to confirm that choice of page.
- [x] Seen on Ben's phone: installed 12-08 14:27, and he read it there himself (his 15:08 note on the back arrow came from inside it).

## 2. Next: stereo root capture

Ben, 12-08: "Deepwork, but important work". Real stereo at low latency from any app, on a
rooted phone. Spec: [mobile-expansion/section-02-root-product.md](mobile-expansion/section-02-root-product.md).

- [x] Feasibility on the S25: the root path gives two channels at 48 kHz. Android's 16 kHz
      mono cap sits in AudioService; the helper registers its mix below that.
      Seen 12-08 with Spotify playing.
- [x] The helper accepts the phone's KernelSU (version 32687, UAPI 5) beside 32525, UAPI 2.
- [x] Left and right reach the scope as X and Y.
- [x] A killed helper recovers: `Retry root capture` starts a new one, which clears the
      old one's mix. Kill test passed 12-08.
- [x] Root capture coming back by itself after a phone reboot. The app process born
      before KernelSU has a closed root door, so the launcher reports `root_door_blocked`
      and the app restarts once per boot. Measured 2026-12-08 on the S25: reboot, one open,
      one restart, helper up, no crash report, and no second restart on the next open.
- [ ] Debug receipts (system, none, tone) run on the stereo build. They refuse while a
      player is active, so they have not run yet.
- [x] Latency measured, not guessed. Root capture reaches the scope about 13 ms after
      standard capture does. Measured 2026-12-08 on the S25 with the debug action
      `CAPTURE_LATENCY`: 40 clicks a run, 12 root runs and 7 standard runs. A single run
      moves about 10 ms either way on both paths. The same evening the app's pipe reader
      went from one byte a call to whole blocks: six root runs then read 315 ms after the
      write, against 325 before and 312 for standard, so most of the 13 ms was that reader.
- [ ] Smoke test: SoundCloud playing, the scope following in stereo.
- [x] The two KernelSU paragraphs on the ROOT CAPTURE bar go. The helper has landed, and Ben
      said yes on 2026-12-13. `e29f2bb`: the box keeps the turtle, its first plate reads TURN
      ON, seen on the S25.
- [x] ROOT MANAGER shows once. Ben's "Sure", 2026-12-13. `5ff9e5a`: the box keeps its own only
      while the row under it has none, so a phone whose check failed still has one. Seen on the
      S25 with Live off; the failed-check case is pinned in a test, not seen.
- [ ] Declared to Play only once it works. If Google says no, it stays in the dev build.

## 3. Finish the interface

- [x] The "grant…" box goes, and so does the box before Android's recording question. Ben,
      2026-12-13: "yep" to both. `6382f4e`: EVERYTHING PLAYING asks Android at once, and the
      notification-access page opens once, the first time capture flows without it. The "?"
      panel keeps CLOSE. All three seen on the S25; Samsung opens its access list there, with
      Phosphor further down, not the app's own switch.
- [x] LOOK holds the theme and the beam colour, nothing else. `5053ac5`.
- [x] A settings page stands as tall as its rows. `39dd3db`.
- [x] "Open with" offers Phosphor for an audio file, and the file plays like a picked one.
      `215c433`. Seen on the S25 from Files by Google, into the running app; a cold start
      from the list is not yet seen.
- [x] More file types: Opus, AMR, and AC-3 inside MP4 or Matroska. The deck reads WAV, FLAC,
      MP3, MP2, Vorbis, AAC, ALAC, AIFF and CAF itself (measured, 23 of 34 test files); the
      phone's own decoder converts the others to WAV first. `ccbc13c`. The converter ran on
      the S25 on nine sample files, and Ben opened an Opus file in the app on 2026-12-13:
      "confirmed working". A bare `.ac3`, WMA, AU, TTA and WavPack still do not play.
      STEP-3-ESSENTIALS, "2026-12-08: Open with, and what the deck reads".
- [x] Share offers Phosphor for an audio file too. Ben, 2026-12-19, and again 2027-01-01: "a lot
      of files i've found don't actually show the "open with" but instead the "share with" option
      pops up, I would like local file playback to work that way aswell". One file at a time
      (`SEND`); a share of several files is not offered. In the dev build, not in 2.1.0.
- [x] In picture-in-picture the beam's width follows the window. `f0ec478`, seen on the S25.
- [x] In picture-in-picture the beam's light stays as it is. Ben, 2026-12-13: "That looks good
      how it is.. and it follows the color that's set it settings."
- [x] One theme, Blossom. The light stub and its dashed chip in LOOK are gone: `392610f`, seen on
      the S25 (THEME holds Blossom alone). Ben, 2026-12-13: "Not really feeling the light theme at
      all, I think we just remove it and keep the one."
- [x] Sideways, the bar's three stones go grey as they do upright: seen by Ben, 2026-12-13.
      The page fit sideways is in section 3a.
- [x] A 2 px stair in the seek head. On the S25 it was there: the head rode the wave and the
      grey wire stayed flat, so they came apart on a loud beat. `46baa7c`: the grey wire leaves
      the head where the wave holds it and settles flat within 12 dp. Seen on the S25 in 4x
      crops while a WAV played.
- [ ] The scope mirrored on a bar. An idea, not designed.
- [x] The old sheet's frame holds nothing since `1eee16e`: the `sheet` state and its layer in
      `PhosphorScreen.kt`, and `SheetHost()` in `Sheets.kt`. `69e6a60`: out, with what only it
      used; pins in seven test files, not three. Seen on the S25: the bar, the tower's and the
      faders' rooms, Back and the pull from the bottom work as before.

Ben, 12-11, for the cleanup pass that follows the bug fixes: "Yes, the honest meter, maybe not
popping up halfway though a song, or something like the grid you can turn on, auto, or off,
data on the scope. Especially when picking microphone as an audio source."

- [ ] A reading on the scope of how far left and right agree, with the three levels GRID DATA
      has (on, auto, off). Not designed. Unread: what the engine measures between the channels.
- [x] A brief Android notice when the source is mono. Ben's draft: "Mic is mono, :( scope".
      `d29a9a1`: said once per microphone start, when half a second of the two channels
      measures as one voice (L-R 30 dB under L+R). On the S25 on 2026-12-13 the channels
      differed by -2.3 dB, two microphones, so the notice stays quiet there; not yet seen.
- [ ] A colour box beside each piece of information the scope can show, to choose the colour
      of its text. Ben: "Rather than it just being white on black."
- [ ] A face for one voice: the desktop's "3D · attractor", which draws a signal against its
      own past (`phosphor-dsp/src/modes/takens.rs`), so a lone voice makes loops and not a
      diagonal line. The phone ships five faces and not this one. Unread: why it was left out.

## 3b. Ben's feedback, 2027-01-01

- [x] "When swapping apps, it pushes the bar upwards and then there is dead space below it."
      `docs/dev/bar-after-app-switch.md`.
- [x] "The player icons lagging when skipping songs." Each of a player's reports started its own
      thread to compress the same cover; `CaptureArtDesk` makes it once. Skipping with SETTINGS
      open on the S25: frame time at the 99th percentile 38 ms before, 17 ms after, in a build
      Android compiles ahead (`-Pphosphor.debuggable=false`).
- [x] "I want the text to remember it's scroll position." `TitleScroll`.
- [ ] The release has no Baseline Profile of its own, so the first minutes after an install draw
      uncompiled. Measure a fresh release install before the store build.

## 3a. Next: Ben's feedback pass, 2026-12-13

Ben's notes from his S25, in his order. Work paused the same day and picked up that afternoon.
A box closes with its commit and a look on the phone. Where each one starts in the code:
STEP-3-ESSENTIALS, "2026-12-13: Ben's feedback pass, and where the work paused".

Fixes:

- [ ] The L and R marks on the XY scope look swapped to Ben. Verify first, with a left-only and
      a right-only signal: "it could just be that I'm trippin". Read 2026-12-13: xy45 leans a
      left-only sound up and right; the common vectorscope puts it up and left (RTW, Sound On
      Sound). Ben: "if we're different then let's talk about implementation."
- [x] The bottom bar loses its place after an app switch. Ben: "it's a [bug] that sometimes pops
      up when switching apps, like the swiping up to get the multitask, back, and home android
      controls. it like resets the position of the bottom". Two screenshots of 2026-12-11.
      Caught on demand and fixed 2027-01-01: Compose stopped listening mid-slide and kept a stale
      height. `docs/dev/bar-after-app-switch.md`.
- [x] A flicker when OPEN FILE and OPEN FOLDER appear after LOCAL FILES DIRECT is picked in
      SOURCE. `3448080`, filmed on the S25 at 120 frames a second.
- [ ] Sideways, the keys on the right sit too close to the right edge, and the media keys on the
      left could move a little to the right. Upright they look fine.
- [ ] Sideways, SOURCE feels off. Ben: "The open file and open folder buttons are below the
      tower in portrait so" (the note ends there). Propose a sideways layout before building.
- [x] The tower's waves run the wrong way. The waves off the top of the tower in SOURCE should
      travel the way the waves on the tower's icon in the bottom bar do: the icon's go left, the
      tower's go right. `196dfb2`: both go left now, seen on the S25.
- [x] Random colour jumps from one colour to the next. Ben: "the transitions are abrupt rather
      than smooth like with custom colors. Please make them smooth transitions." `1821170`: each
      roll fades in over one leg, seen on the S25.
- [x] A phosphor dot at the centre of the scope. Ben, on the scope standing still while SOURCE
      is open over music: "yes it feels right, we do need a phosphor dot in the center though."
      Dropped, 2026-12-13: "forget it".

Ben said yes on 2026-12-13 to four boxes already listed: the KernelSU paragraphs (section 2),
the mono notice, the 2 px stair in the seek head, and the old sheet's frame (section 3).

New asks:

- [x] The "grant…" box goes (`6382f4e`, section 3). Ben: "when an event like that is
      triggered and a permission is needed just pop up the android screen record prompt." The "?" panel stays unless a
      redesign looks better: "the ? looks fine, but yes redesign it if you think it would make it
      look better."
- [x] The tower turns by hand. Ben: "I would like to be able to spin the tower around a little
      bit, let it have some sort of gravity or movement/jiggle/how it is now position it likes
      to go back to." `8e46989`: a sideways drag in the tower's box turns it, and let go it
      swings past its place and back into its sway. Seen on the S25; Ben: "I like how it spins :)"
- [ ] Opening a room inside SETTINGS stutters at the switch to 60 frames a second, and the
      interface should hold 120 without the cost that made 60 the pace (`c58d632`). Ben: "there
      is a massive lag spike to the UI every time I open a room inside setting which it switches
      to 60fps, and why can't the UI run at 120 w/o tanking cpu?" Deep work, its own session.
- [x] Light theme proposals. Ben: "We will need a light theme, we'll do this later, for now a
      stub. Want to see some proposals as to what this could look like." Shown as a mock page on
      2026-12-13; he chose none and kept the one theme (section 3, `392610f`).
- [ ] Later, not now: a reduced motion option. Ben, 2026-12-13: "We might add a reduced motion
      option later, not a concern right now."

Seen by Ben on 2026-12-13 and closed above: an Opus file in the app, the sideways stones grey,
the small window's light kept as it is.

Ben, 2027-01-01, for the next design session:

- [ ] The play key sits off the middle of the screen. Ben: "Was noticing that the play button
      isn't lined up in the middle of the screen." On the emulator, 1080 wide at 420 dpi, its
      box is centred on 510 px, not 540.
- [ ] Look at every design change on more than one size. Ben: the emulator's other screen size
      "might be good for testing", "I have a zenphone 9 you can also test on when doing design
      stuff", "it might be the way we test out tablets for UI stuff".
- [ ] Retake the readme pictures once the play key has moved.

## 4. The money call: undecided

Ben, 12-08: "I don't expect to make much from this at all, tempted to make it free but we'll
see. Source+built apk always available ofc regardless of price on the official play store."

- [ ] Ben decides: free, or a price.
- [ ] Whatever he decides, the source and a built APK stay on GitHub.

## 5. The store: pushed back

Ben, 12-08: "Can't afford the developer account rn, not in budget."
The full list is [PLAY-STORE-TODO.md](PLAY-STORE-TODO.md): 43 of its 44 boxes are open.

- [ ] Developer account, US$25. Waits on budget.
- [ ] Device check needs a non-rooted phone. Ben has several, or root off on the S25:
      "We'll double check."
- [ ] Privacy page. Ben's text: "We don't collect anything. It's free as in freedom software.
      Thank you." On the GitHub repo first, github.io later.

## 6. Release build and tests

- [x] A release APK on GitHub, signed with the key 1.0.7 used: 2.1.0, 2027-01-01. The number skips
      2.0.0 because that tag sits on the archived line.
- [ ] The Play upload key. The signing, provenance and bundle gates want it beside the release key.
- [ ] Internal test.
- [ ] Closed test: 12 testers for 14 days.

## Later, parked

Ben, 12-08, on what comes after the interface: "the most pressing things would be casting to
a tv. And then being able to capture things in the scope for sharing with friends".

- [ ] The scope on a TV. Three routes are read and none is built: STEP-3-ESSENTIALS,
      "Later: the scope on a TV". The second-screen route and clips share one piece, the
      renderer feeding a second window.
- [ ] Clips for sharing. Also the store's demo video. STEP-3-ESSENTIALS, "Later: clips for
      sharing".
- [ ] A shared view of the trace.
- [ ] Spotify: its app refuses capture. Their move.

Ben, 12-09: "having multiple scopes that can be adjusted to represent different ranges of the
audio spectrum at the same time." Four ideas from that night, none designed, none built:
STEP-3-ESSENTIALS, "Later: four ideas for the scope".

- [ ] Several scopes at once, one for each band of the sound. Desktop first; two bands is
      the smallest try.
- [ ] Music made for the scope: a table of sounds, each with its own small scope, so a
      combination is judged by eye and by ear before it is mixed.
- [ ] A picture that survives real music (the all-pass method). A tool that writes audio
      files, not a change to the scope.
- [ ] A shelf of moments worth coming back to, found from the sound's own numbers and
      reached from the command line.

Ben, 12-11: "I would like this as a screensaver. Or a lockscreen widget. Some low power scope."

- [ ] A scope clock: with nothing playing, the beam draws the time. A screensaver or a
      lock-screen widget, and a piece of LOOK. Ben: "Maybe showing the last 3 played tracks
      under it when the scope is idle/waiting."
- [ ] A tuning room: the note from the microphone against a reference note, shown as its
      shape, so a string is tuned by eye until the figure stands still.

## Open with Ben

- The scope on a TV: which route, and what there is to test on.
- Free, or a price.
