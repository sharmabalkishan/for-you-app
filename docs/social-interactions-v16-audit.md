# For You Android — A-to-Z functional audit, V16 increment

This is an additive source branch based on V15. The original package, Firebase project, user data, permanent signing identity, voice-only calling, bot behavior and existing website remain unchanged. No production rules, service, APK, billing or deployment changes.

## Verified baseline and this increment
- Feed: media-only cards, photo carousel, video viewport playback, double-tap like, reactions, comments/replies, share links/rich DM, save, counts, follow/request, refresh (V14 source checks).
- Story viewer: author-group progress, next/previous/hold/swipe, playback, sound, private reaction/like, audience-visible comments, rich story share, report/mute, owner insights, highlight and save (V15 source checks).
- Story composer/camera: camera/gallery, photo/video, 15-second segments, text/ink/tones, decorative layers, selected audience, close friends; layout and loop capture. Existing dual mode uses successive shots, not simultaneous hardware.
- Profile: own grid, clips, reposts, tagged, edit/share routes, QR, connections, follow, message, dashboard, settings, highlights, saved/liked pages.
- V16: selectable Poll, Quiz, Questions, Emoji Slider, Countdown and HTTPS Link stickers. One interactive sticker per story plus existing decorative layers. Responses are immutable and deduped by UID; counters update atomically with the response. Written questions and voter identity visible only to author (viewer can read own response). Poll results and slider aggregate are read from Firestore, not fabricated. Countdown is active until target time; no reminder notification is promised. Link opens only after confirmation. Current stickers remain on active V2 stories, not baked into local saved media or copied to Highlights.
- V16: new Followers audience requires the actual reciprocal **documents for one accepted directional follow**, not mutual follow. Older stored 'followers' audience remains mutual friends to avoid exposing previous private stories. Close Friends legacy access unchanged. Author/profile highlight routing fixed, profile and tray seen rings sync after view commit, tapping starts at first unseen eligible story. Discovery retains bounded listeners (50 followed authors).
- V16: Pin/Unpin up to three owned public posts via post menu; real persisted order and badge in profile. Private or other-author post cannot be pinned; stale private source makes pin list unavailable to others, owner can clear it without deleting posts.

## Remaining / limits
Full Instagram parity is a multi-stage scope. Still requires real device QA, coordinated rule rollout and a signed test APK. Missing or incomplete: licensed music catalog/rights, true simultaneous dual camera/AR effects, live streaming infrastructure, video editing/segmentation beyond existing limits, animated/GIF sticker catalog, multi-interactive-sticker positioning, clickable mention/hashtag/location maps and sticker notifications, story archive and highlight album editing, feed repost resurfacing/advanced recommendation, advanced Reels editing and discovery, advanced profile privacy and verified account management, inbox advanced folders/notes/requests and real two-phone voice-call acceptance. No paid backend or protected music retrieval introduced. Do not deploy these rules until matching clients and actual user access tests are ready.

## Device checklist
1. Create each interactive sticker on photo/video/text. Publish to public, new followers, existing friends, Close Friends. Author/viewer test from two accounts, open correct sticker, vote once, reopen, verify results, reply privately, block/unfollow and verify media/DM/comment/sticker access fails. Check expired story.
2. Validate disabled sharing/replies, video pause while sticker sheet open and resume, progress/rings, open correct author's highlights.
3. Pin/unpin own public posts, max 3, reorder grid, reopen other profile, remove expired/deleted/private post pin; private and forged pins rejected.
4. Recheck old Feed/profile/Chat/Auth and media-only restrictions. Build/publish only after approval.
