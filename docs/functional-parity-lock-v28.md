# For You — functional reliability lock (V28)
 
Base: V27 signed-source commit `0d9d1e6d213076e7d84027a2ce27bc54078b7d19`. Continue the existing Android application; do not create a replacement app. Preserve the package, permanent signing identity, existing accounts, Firestore data, chats, bot behavior and voice-only calls. Free-tier services only. No production deployments, APK publication or billing changes in this source branch. Use a recognizable original For You visual identity.

A control counts as complete only when its navigation, loading/error state, persisted behavior, authorization and real-device UX have been verified. A successful source build is not proof of phone functionality.

## Current change
- Post photo editing supports rotated/mirrored local JPEG rendering, crop aspect presets including 9:16, pinch-to-zoom and drag/slider crop positioning bounded to the source, temperature adjustment and an original/edited comparison. Preview and Apply share the same output; no online media/API. Source and pixel-level export tests added; real-phone gesture and export testing remains required. This applies to the existing single-photo editor, not video/carousel editing.
- Camera viewfinder supports lens-bounded two-finger zoom, tap-to-focus if the device supports metering, and a real rebind Retry for camera initialization failures. Single-axis swipe navigation is preserved; pinch does not navigate. Physical camera testing remains required.
- Story creation opens a 9:16 studio canvas first instead of a vertically scrolling form. Contextual tool sections and persistent sharing actions keep editing in the creation flow.
- Selected video plays the same bounded trim window as export; explicit play/pause, sound preview, color effects and a visible retry/poster fallback. Pause on leaving the foreground or publishing. Playback doesn't alter exported sound.
- Text layers, gestures, drawing, sticker configuration, media picker, audience, close friends, share settings, and private archive use existing creation/publishing integrations.
- Reel draft video now plays the trimmed source at selected speed and color tone. Original sound and volume can be auditioned; replacement audio is intentionally silent until the exact MP4 is rendered. Story video Sound tool supports original/mute or a user-selected local, authorized audio file, bounded start time and volume. Invalid/short replacement audio prevents publishing; no online music service or fetching. Replacement audio is heard in the saved/exported story, not the live draft. No production schema/rules changes. Source unit checks verify panel availability and clip window bounds.

## Audited coverage and unfinished acceptance gates

| Area | Source evidence / next acceptance gate |
|---|---|
| Feed | Existing media cards, carousel, likes/comments/shares/bookmarks and header/refresh routes. Recheck all affordances using followed and unfollowed accounts, counters, link resolution, pinch zoom, offline and permission errors; confirm no permanent loading. |
| Story viewer | Existing viewer and active-story routing. Verify real-time playback, pause/hold/tap/swipe, seen state, reply, reaction, share, privacy and expiry against two accounts. |
| Story camera | Existing CameraX, tools, gallery and mode dispatch. Verify real-device hardware permissions, hold-to-record, pinch zoom/reset, tap focus, gallery and close gestures, and unavailable-camera recovery. Real simultaneous dual capture, device-specific AR face effects and music catalog not implemented; existing dual capture is sequential and color effects are not AR. |
| Story studio | V28 replaces scroll-first editor and adds video preview. Phone validation pending: text placement, drawing, effects, 15-second trim, keyboard/safe zones, gallery save, media export/upload, close-friends access and DM card. Video audio replacement is implemented; music on photo/text stories, multi-sticker state, synchronized in-editor soundtrack audition and online licensed catalog remain incomplete. |
| Post/Reel editor | Existing crop/tone editing and reel trim/speed/local audio, rendered preview. V28 adds playable draft trim/speed/color preview before rendering. Multi-clip timeline, live replacement-audio mixing, captions and richer effects need implementation and tests. |
| Live | Existing mode explicitly unavailable without a broadcast backend; do not fake a working Live screen. Investigate secure, genuinely free architecture, quotas and actual two-device test before claiming support. |
| Profile | Existing full route family. Verify accurate zero/follower counts, private follow requests, edit validation, tabs, DP and story routes, and every settings action. |
| Inbox, Notes, Map | Existing feature routes. Verify unread state, folder transitions, expiry, search and map navigation; actual opted-in friend locations need separate privacy-safe implementation/verification, not default location exposure. |
| Notifications & search | Verify persistent activity and push from two real accounts, privacy and errors, search and discover navigation. |
| Voice | Existing voice-only calling; real two-device bidirectional audio remains an explicit acceptance gate. No video calling. |
| AI bots | Do not change Jordan or Sanvi or production schedules as part of this branch. Their own authentication/reply issues remain separate. |

## Verification
First two source commits passed Kotlin compilation/unit tests, Firestore emulator and media relay checks in [52102876341](https://github.com/sharmabalkishan/for-you-app/actions/runs/52102876341). Story sound commit also passed all jobs after rerun of [52103234250](https://github.com/sharmabalkishan/for-you-app/actions/runs/52103234250); first attempt had a Robolectric MavenArtifactFetcher HTTP I/O failure in existing StorySpecTest, not a Kotlin compilation failure. Camera gesture commit passed all three checks in [52103981349](https://github.com/sharmabalkishan/for-you-app/actions/runs/52103981349). Photo editor upgrade requires its own checks and physical QA.
Run Android Kotlin compilation/unit tests, Firestore emulator tests, and relay type/test checks using the source-only workflow. Then perform phone QA, including existing Auth, Feed and Chat regression. Record exact results instead of an arbitrary completion percentage; unresolved services, hardware-dependent features and real-user writes must remain clearly marked pending.
