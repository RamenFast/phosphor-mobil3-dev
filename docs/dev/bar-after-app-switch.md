# The bottom bar after an app switch

Status, 2027-01-01: caught, made to happen on demand, and fixed. What follows the next section is
the record of the hunt as it stood on 2026-12-13; its three hypotheses were all beside the cause.

## The cause

Compose listens to the system's insets only while something on screen reads them
(`WindowInsetsHolder`, foundation-layout 1.11.4). In this app nothing does while the bar is hidden
or picture-in-picture shows only the scope. When the last reader leaves while Android is sliding
its bars, the listener is taken away before the slide's end is reported, `runningAnimation` stays
true, and every later report is ignored. The bar comes back standing on whatever height the slide
had reached: dead space under it, up to the navigation bar's 135 px.

Every return to the app starts such a slide, and the bar hides 4 s after the last touch. The bug
needed the two to land within the same third of a second, which is why it looked random. The trial
of 2026-12-13 (`settleImmersive`) started a second slide half a second later and made it likelier.

Measured on the S25, 2027-01-01, with the holder's fields logged every 16 ms: tap, Home, back by
the icon 3.6 s later. At 10:30:11.322 the last reader left at 111 px; at 10:30:13.542 the bar was
up again on 111 px while the platform reported 0. Returns timed between 3.33 s and 3.6 s after Home
left the listener stuck nearly every time.

## The fix

- `KeepHearingInsets` reads the insets for as long as the screen exists, so the listener stays.
- In fullscreen the chrome keeps clear of the camera only (`panelSafeInsets`), so it no longer
  steps up and down with Android's bars on each return. In split screen it follows them as before.
- `settleImmersive` is gone.

`BarKeepsItsSeatTest` holds the cut slide with and without the fix. On the S25, the same eight
timed returns put the bar on its seat eight times. Debug builds carry `BarTripwire`: one line in
`files/bar-tripwire.txt` whenever the bar rests off its seat, or rests in fullscreen with Android's
bars over it. An empty file after weeks of use is the last proof.

## What Ben sees

After coming back from another app, the keys of the bottom bar sit under Android's 3-button
navigation bar. The same steps don't bring it back every time. Ben, 2026-12-13 17:16:

> okay I made #2 happen first try, but when i repeate the steps it's not consistent. That's the
> tricky part about it. Eventually it will happen, it's a bug with task switching into another app.

His first report and the 2026-12-11 screenshots are in `docs/plans/TODO.md` (Fixes).

## Measured

- The 2026-12-11 screenshots: the good one is 1080x2340, the bad one 1080x2102. 2340 - 2102 = 238
  = 103 + 135, the status and navigation bar heights in this phone's InsetsState (frames
  `[0,0][1080,103]` and `[0,2205][1080,2340]`). Inferred, not checked: One UI leaves visible system
  bars out of a screenshot, so both bars were showing in the bad one and hidden in the good one.
- The app runs fullscreen with `BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE`
  (`MainActivity.applyImmersive`). On the 3-button bar, every trip to Recents starts with that
  swipe. While bars show transiently, AOSP gives their control to SystemUI and tells the focused
  app the visibility it requested, hidden (`InsetsPolicy.adjustVisibilityForFakeControllingSources`,
  read on AOSP master, not on this One UI build). So under transient bars the bar keeps its place
  at the bottom edge by design.
- Logcat 2026-12-13 17:00-17:16, captured on the phone as `/data/local/tmp/nxlr/bar/logcat.txt`
  (215,296 lines). Extracts: `st.txt` (the app's InsetsState lines), `tr.txt`
  (`requestTransientBars`), `fc.txt` (focus changes), copied to `build/tmp-nexus/bar/`.
  - Phosphor came back from Spotify five times (17:12:00, 17:13:01, 17:13:06, 17:13:10, 17:13:23)
    and was opened from the launcher three times (17:11:54, 17:12:54, 17:13:17).
  - Every return has the same app-side pattern: the state arrives with both bars visible, then the
    app's hide lands within 30 ms (17:12:00.061 visible, 17:12:00.080 hidden). The app never left
    its bars requested visible.
  - The window kept the whole screen: 1,294 relayouts of Phosphor's window 17:01:34-17:13:26,
    every one asking for `1080x2340`; the 636 up to 17:06:52 also show the frame granted,
    `0,0,1080,2340` each time.
  - One long stay: after the first Spotify round trip Phosphor held focus 17:12:00.060 to
    17:12:48.493, where every other stay was under 5 s. "First try" points here; unconfirmed.
    At 17:12:40.12 a swipe asked for transient bars, and at 17:12:42.37 the system handed the
    bars back to Phosphor marked `initiallyVisible`; Phosphor hid them at 17:12:42.391.

## Hypotheses, none proven

1. Stuck transient bars, the likeliest. After the return the bars stay drawn over Phosphor in the
   transient state while Android keeps telling Phosphor they are hidden, so nothing moves the bar
   up. Fits the screenshot heights, the "hidden" the app held after each return, and the long stay
   ending right after a fresh swipe gave the bars back to the app.
   Decides it: `nav: WINDOW_STATE_SHOWING` under `InsetsPolicy` in `dumpsys window` with Phosphor
   focused.
2. Compose's insets went stale. The platform reports the bars visible but the values read in
   `ui/Insets.kt` (`chromeSafeDrawingInsets`, from `WindowInsets.safeDrawing`) missed it, for
   instance an insets animation cut off by the switch, so Compose's listener waits for an end that
   never comes. Decides it: `InsetsPolicy` HIDDEN, the app's last state shows the nav bar
   `mVisible=true`, and the bar still sits at the bottom edge.
3. The app's hide never reached the system. `hide()` does nothing when the bars are already
   requested hidden. Decides it: the nav bar's `mControlTarget` is Phosphor and its source is
   `visible=true`, while the app's last state shows `mVisible=false`.

## The catch

Run it from a root shell the moment the bar is cut, before the screen is touched:
`sh /data/local/tmp/nxlr/bar/catch.sh`. It saves the window dump, a screenshot and the logcat into
a new `catch-HHMMSS/` beside it, then prints the focus, `InsetsPolicy`, the nav bar's source and
owner, the last transient swipes and the app's last three nav bar states.

```sh
#!/system/bin/sh
D=/data/local/tmp/nxlr/bar/catch-$(date +%H%M%S); mkdir -p $D
dumpsys window > $D/window.txt
[ "$1" = noshot ] || screencap -p $D/screen.png
logcat -d -v threadtime > $D/logcat.txt
echo "== $D"
grep -m1 'mCurrentFocus=' $D/window.txt
grep -A2 '^  InsetsPolicy' $D/window.txt
grep -A9 'mSource=InsetsSource id=4a400001' $D/window.txt | grep -E 'mSource=|mControlTarget=' | cut -c1-140
grep -F 'requestTransientBars' $D/logcat.txt | tail -2 | cut -c7-18
grep -F 'InsetsController: onStateChanged: host=dev.phosphor' $D/logcat.txt | tail -3 | while read l; do
  echo "$l" | cut -c7-18; echo "$l" | grep -oE 'mType=navigationBars mFrame=[^ ]+ mAttachedInsets=[^ ]+ mVisible=[a-z]+'
done
true
```

Tried 2026-12-13 17:25 with `noshot` while another app was in front: `InsetsPolicy` read
`status: WINDOW_STATE_HIDDEN`, `nav: WINDOW_STATE_HIDDEN`, and the app's last three states printed.
The nav bar id `4a400001` is this phone's; check it in `window.txt` on another device.

## Ways to fix, by hypothesis

1. After focus returns, end a leftover transient state: `show()` then `hide()` once (one visible
   flash of the bars), or move to `BEHAVIOR_DEFAULT` so a swipe shows the bars for real and the
   bar steps up above them until the app hides them again. Both change how the bars feel, so Ben
   chooses.
2. Read the bar's bottom inset from the platform (`ViewCompat.getRootWindowInsets`, or an
   `OnApplyWindowInsetsListener` on the decor view) instead of Compose's holder, or update Compose.
3. Re-assert by changing the requested visibility, since a second `hide()` is a no-op.

Each fix lands with a source-pin test, and is called unproven until Ben has switched apps with it
for a while.

A loop that drives the switch by `input` (swipe up from the bottom edge, Recents, another app,
back) and runs the catch after each return could reproduce it on demand. It drives Ben's phone,
so it waits until he is holding it and says yes.
