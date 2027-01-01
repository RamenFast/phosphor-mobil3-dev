# Play Console answers, drafted

Drafted 2026-12-06 on branch `play-store` at `05321ed`, from the manifest and the source, not from
a release binary. Nothing here has been submitted. Every answer is Ben's to read, change and
submit. `PLAY-STORE-TODO.md` section 4 asks for the Data safety form "from the exact release
binary": read these again against the signed bundle before they go into the Console.

Each answer names where it comes from. Where a judgement stands in for a read, it says
"judgement".

## 1. The privacy policy against the manifest

Box: TODO section 4, "check `PRIVACY.md` against this branch's manifest".

| In the manifest | Line | In `PRIVACY.md` | Verdict |
|---|---|---|---|
| `RECORD_AUDIO` | 11 | Microphone audio; playback capture | covered |
| `CaptureService`, `mediaProjection` | 41-44 | Playback-capture audio | covered |
| `RootCaptureService`, `specialUse` | 46-52 | Root capture (rooted devices only) | was missing, added in `05321ed` |
| `CaptureNotificationListenerService` | 53-61 | Media metadata | covered |
| `PlaybackService`, `mediaPlayback` | 69-76 | Local files and folders | covered |
| `WAKE_LOCK` | 12 | not named | no user data in it; nothing to add |
| no `INTERNET`, `ACCESS_NETWORK_STATE` removed | 6 | Network use | covered |
| backup rules (`res/xml/`) | 25-26 | Storage, backup, and deletion | one sentence added in `05321ed` |

Two edits were made to `PRIVACY.md` in `05321ed`, both unpushed:

- A bullet for root capture. Its words follow the in-app disclosure (`SourceRoom.kt`, `RootDisclosure`)
  (48 kHz stereo, the user's existing root-manager authorization) and `RootCaptureSession.kt`
  (fixed pipes, one session).
- A sentence that the remaining preferences can be in Android's own backup.
  `data_extraction_rules.xml` includes the shared preferences and leaves out
  `phosphor.runtime.xml` (which holds `consent_seen`, `MainActivity.kt:1210-1212`) and four
  retired files.

The policy's "consent state and media access state" was read against the source: the excluded
`phosphor.runtime.xml` holds `consent_seen`, `epilepsy_ack`, `last_source`, `cal_date`,
`random_track_title` and the root capture switch (`MainActivity.kt` `runtimePrefs()`,
`RootCaptureSettings.kt:17`). Folder grants are Android's own persisted permissions
(`MainActivity.kt:191`, `:662`), which Android does not carry to another device.

The effective date in the file is 2026-12-06. Set it to the day the policy goes public. The
file is no longer byte-identical to the copy on the dev repo, so the note in TODO section 4
about the identical blob describes the older text.

## 2. Data safety form

Google's definitions, read 2026-12-06 at
https://support.google.com/googleplay/android-developer/answer/10787469 :

- "Collect" means transmitting data from your app off a user's device.
- "User data accessed by your app that is only processed locally on the user's device and not
  sent off device does not need to be disclosed."
- "Even developers with apps that do not collect any user data must complete this form and
  provide a link to their privacy policy."

| Question | Draft answer | Why |
|---|---|---|
| Does your app collect or share any of the required user data types? | No | The app holds no network permission (no `INTERNET`; manifest line 6 removes `ACCESS_NETWORK_STATE`, which a library would add). Audio, titles, artwork and settings are processed on the device. |
| Is all of the user data collected by your app encrypted in transit? | not asked when the first answer is No | |
| Do you provide a way for users to request that their data is deleted? | not asked when the first answer is No | |
| Privacy policy link | waits on the address (TODO section 4, first box) | |

Three things to weigh before answering No, all judgement:

- The settings export writes a file where the user chooses, through Android's picker. Google
  lists a transfer "based on a specific user-initiated action, where the user reasonably
  expects the data to be shared" as not being sharing. The export holds settings, not audio.
- `PlaybackService` publishes a media session, as every player does, so the system's media
  controls can show the title of the local file that is playing. This is the platform's own
  channel, not a transfer the app makes to a company.
- Links (source, releases, license, policy) open the user's browser with a fixed address and
  carry nothing about the user.

If Google's form shows the questions differently on the day, the fact underneath is the same:
nothing leaves the device.

## 3. Foreground-service declarations

Google asks, for each type (read 2026-12-06 at
https://support.google.com/googleplay/android-developer/answer/13392821): the feature, the user
impact if the task is deferred or interrupted, a link to a video of the user starting it, and a
use case from a list (or one typed in).

The three videos are Ben's to record. Each line "the video shows" below is what Google's table
asks the video to show for that type.

### `mediaProjection` · `CaptureService`

- Feature: EVERYTHING PLAYING. The user opens the source room, presses the screen-recording
  plate and answers Android's own capture question. The app then draws the sound other apps are
  playing as a scope trace, live.
- Use case: Media or Content Projection and streaming or recording with MediaProjection API.
  (The app records nothing; it reads the audio of the projection and draws it. If the list has
  no closer entry, type: "Live visualization of playback audio; nothing is recorded or
  streamed.")
- If deferred: the trace does not start when the user asked for it, and the screen stays empty
  while their music plays.
- If interrupted: the trace freezes or goes flat in the middle of the music. Android also
  requires this service type for as long as a MediaProjection is held.
- The video shows: the source room, the press on the plate, Android's question, and the trace
  moving to music from another app.

### `mediaPlayback` · `PlaybackService`

- Feature: playing the user's own audio files and folders, chosen through Android's picker,
  with the scope drawing what is played. Playback goes on when the app is in the background or
  in picture-in-picture, with the system's media controls.
- Use case: Media Playback.
- If deferred: the file the user pressed does not start.
- If interrupted: the music stops in the middle of a track.
- The video shows: OPEN FILE, the picker, the track starting, then the app sent to the
  background with the music still playing and the media notification up.

### `specialUse` · `RootCaptureService`

Subtype text in the manifest (line 51): "User-enabled root playback audio visualization through
a private session-scoped helper".

- Feature: on a rooted phone, a user who has already authorized the app in their root manager
  can turn ROOT CAPTURE on. A helper that lives for one session reads the device's playback
  audio at 48 kHz stereo and the app draws it. The app itself stays unprivileged.
- Why no other type fits: no MediaProjection is held, so `mediaProjection` does not apply; the
  app is not the player, so `mediaPlayback` does not apply; the microphone is not the source.
- If deferred or interrupted: the trace does not start or goes flat, and the helper must be
  retired cleanly, which the service owns.
- The video shows: the switch, the disclosure, the confirmation, the trace. It needs a rooted
  phone with KernelSU.

This one will be read most closely. Ben answered section 7's question 1 on 2026-12-06: keep it
and declare it. How the three facts stand since `07dd813`:

- The switch is visible in every install. It was shown only after the manual's tube had been
  tapped five times; it is now a ROOT CAPTURE plate in the SOURCE room, marked "rooted phones",
  and pressing it opens a box with TURN ON before anything is checked. A reviewer following the
  listing can reach it; since `e29f2bb` the app no longer says in words what it does.
- A reviewer's device is not rooted, so the service still cannot be started there. Pressing
  TURN ON on such a phone runs the authorization check, which
  fails closed; since `91f918b` the plate then reads DENIED, REFUSED or FAILED in place of OFF
  (`RootPlatePolicy`). Read in the code, not yet seen on an unrooted phone.
- Reviewer note to send with the declaration: "ROOT CAPTURE is in the SOURCE room (the tower
  key), under OPEN FILE. It needs a rooted phone with KernelSU and does nothing on any other
  phone. The video shows it on a rooted phone."
- Ben's order of 2026-12-05 puts root capture in stereo after the app is done. The door in
  this build is the older 16 kHz mono one.

## 4. Ads, app access, audience, content rating

| Console item | Draft answer | From |
|---|---|---|
| Ads | No | no ad library, no network permission |
| App access | All functionality is available without special access (no login) | no account in the app |
| Target audience | 13 and older, not directed at children (Ben's call) | `PRIVACY.md`, Children |
| Content rating questionnaire | category Utility, Productivity or Other (named from memory of the questionnaire; read it on the day); no violence, sexual content, language, drugs, gambling; no user-to-user communication; no sharing of location; no purchases | the app draws sound and shows no content of its own |
| News app, health, financial, government | No to each | |

Instructions for the reviewer (App access has a free-text field; the same words serve the
foreground-service review):

1. Open the app. Tap the screen to show the bar.
2. Press the tower key. The source room opens.
3. LOCAL FILES: press OPEN FILE and pick any audio file. It plays, and the trace moves.
4. EVERYTHING PLAYING: press the screen-recording plate and accept Android's question. Start
   music in any other app that allows capture. The trace moves. Some apps forbid capture and
   arrive as silence; the app says so.
5. MICROPHONE: press the microphone key and allow the microphone. The trace follows the room.

## 5. Disclosure before access

Box: TODO section 4, last line.

- Microphone: pressing the microphone source leads straight to Android's permission question
  (`MainActivity.kt:823-841`). No screen of the app's own stands in between. The key the user
  pressed is the microphone key, so the access is what they asked for (judgement).
- Playback capture: on the way to Android's capture question the app may first ask for the
  microphone permission, because `AudioRecord` needs `RECORD_AUDIO` for playback capture too
  (`README.md:108`). Here a user who pressed "everything playing" meets a microphone question
  they did not ask for, and nothing in the app says why. This is the one place a line of
  explanation before the question would be worth adding (judgement; Google's User Data policy
  asks for a prominent disclosure where an access may not be what the user expects, said here
  from memory: the policy was not read tonight).
- Notification access: since `6382f4e` the app explains nothing in words. Its access page opens
  once, the first time capture flows without it (`MainActivity.askTrackNamesOnce`); the grant row
  went by Ben's call of 2026-12-13. If the declaration needs a disclosure first, it is written
  then, as with root capture. (The plan's line 486 asked for one.)
- Root capture: the ROOT CAPTURE plate opens its own box, and only the plate TURN ON in it asks
  for the check (`SourceRoom.kt`, `RootDisclosure`). Since `e29f2bb` the box holds no paragraphs,
  only the turtle, TURN ON, NOT NOW and, when nothing under it offers one, ROOT MANAGER: words a
  declaration may need are written once root capture works and is declared (Ben, 2026-12-06).

## 6. Listing text

App name: Phosphor (`strings.xml`, `app_name`).

Short description (79 of 80 characters):

> A CRT oscilloscope for the sound on your phone. No ads, no account, no network.

Full description (draft; under the 4000-character limit):

> Phosphor turns sound into a glowing trace, the way an oscilloscope's tube does.
>
> Give it sound three ways:
> • your own audio files and folders
> • everything playing on the phone, after you say yes to Android's capture question
> • the microphone
>
> Then watch. Draw left against right as an XY figure, turn it 45 degrees, or run it as a
> waveform. Set the beam and its focus, the zoom, and the look. It follows your panel up to
> 120 Hz, and it runs in picture-in-picture.
>
> What it does not do:
> • no ads, no account, no tracking
> • no network permission at all: nothing you play, say or set leaves your phone
> • nothing is recorded; sound becomes light and is gone
>
> Good to know: some apps forbid other apps from capturing their sound. Phosphor shows silence
> for those and tells you so.
>
> Phosphor is free software under the GNU GPL version 3. The source is public.

Not claimed above because it was not checked tonight: HDR, the faces beyond xy, xy45 and
waveform, and what the colour settings offer. Read the doors before adding any of it. By Ben's rule of 2026-12-05 the listing names no proprietary app.

Still to make (TODO section 5): the 512 px icon, the 1024 by 500 feature graphic, at least two
screenshots from the release build, a support email.

## 7. Questions only Ben can answer

1. Root capture in the Play build: keep it and declare `specialUse` (a reviewer cannot reach or
   run it; expect questions), or leave the root door out of the Play bundle and keep it in the
   direct APK (one less declaration, one less paragraph in the policy; `DISTRIBUTION-
   PERMISSIONS-AND-SIGNING.md` section 1 says one product and one pipeline, so this would be a
   change to that spec).

   **Answered, Ben, 2026-12-06 20:05:** "I'd say keep it and make the root capture a clear
   supported feature, but if the reviewer cant review it we'll revert it to the dev build.
   There are root apps on the app store, we'll just lable it clearly and see. Like a permission
   toggle, maybe a little meme or something, a turtle. Auto capture w/o having to click a prompt
   every time would be nice."

   What follows from it: the switch leaves its hiding place behind the manual's tube and stands
   in the source room, labelled for what it is, with its disclosure in front of it; the
   `specialUse` declaration in section 3 is submitted as written, with the reviewer note saying
   plainly that the feature needs a rooted phone; if review refuses it, root capture goes back
   to the direct build only. With root capture on, capture already starts by itself as the app
   opens and Android asks nothing (`CaptureStartupPolicy`, `MainActivity.captureConsentNeeded`).
   Built in `07dd813`: the plate, its turtle, the disclosure. On Ben's phone the check
   refused the same evening (KernelSU 32687 / UAPI 5; the helper accepts 32525 / UAPI 2).
   **Ben, 2026-12-06 20:58, on what comes next:** "Before we can make paperwork or fill the app
   with multiple paragraphs of text that wont make sense to anybody, we should probably get this
   *stereo* capture (at a low latency) working first. Yeah, it's a root feature. Ok. We'll
   declare it once/if we get it working, and if google says no then we leave the apk on the dev
   github build for people to play with." So nothing in section 3's `specialUse` text is
   submitted until stereo root capture runs.
2. The privacy policy's public address (three ways, TODO section 4).
3. The support email shown on the listing.
4. Target audience: 13 and older, or 18 and older.
5. Whether a line of explanation should stand before the microphone question on the way to
   playback capture (section 5).
