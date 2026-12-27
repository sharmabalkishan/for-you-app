# For You native Android V28 (staging, not released)

V28 extends the V27 native app on its own source branch. It retains the package, existing permanent signing certificate, user accounts, all voice code, and free-tier-only architecture. There is no website, Hosting, production data, Firebase or relay deployment.

## Functional improvements
- A photo or video in the Reel picker opens the Reel editor; still photos render an actual portrait MP4 of the selected duration. Existing edits, render preview, cover and managed upload are reused. No external music catalog or protected music is included. See [photo reel](photo-reel-v28.md).
- Story preview now renders the real local story JPEG/MP4, with playback, sound toggle and gain for the video's existing audio. Interactive stickers show as a preview only; they remain native interactive metadata after publication. Closing preview releases player and clears generated files. A real device codec test is still required.
- Profile appearance now has three readable device-local per-account palettes (Rose, Ocean, Lavender). Hidden Posts lists actual owner markers and restores a post by removing only its hidden marker.
- Note publishing stages edits in an owner-only draft and atomically replaces the active note while consuming the draft. Old clients' existing staged-rule Note flow remains supported. Notes expire after 24 hours; private draft publication opportunity lasts ten minutes. Expired drafts do not become public. No new accounts or note history.
- Foreground, explicitly consented approximate live location in accepted one-to-one chats, with stop, expiry, block enforcement and no global location broadcast. See [live location](live-location-staging.md).

## App-only privacy disclosure draft (review before a release)
The optional live location feature requests foreground location only after explicit consent. An accepted recipient sees the current approximate point (rounded to 0.001 degrees), updated roughly every 30 seconds while the sender keeps the chat open, for up to one hour. A single current point is stored, not a location history. Stop and leaving the chat/app attempt to revoke the session. Offline or abruptly killed clients may leave the last point at rest until replacement or revocation; recipient reads expire within 90 seconds of the last update. The owner can revoke it, and the recipient may save a point already seen. Location is never shared automatically or broadcast on a public map. The site privacy pages have not been edited.

## Verification gates and remaining parity
- Test new rules only in the local demo emulator. The last verified production V6 rules do not authorize new notes/preferences/live sharing. Before deployment, compare production rules and confirm the exact backend-only scope and effect on shared website functions. Do not deploy Hosting or relaxed global rules.
- Build and verify permanent signer lint/unit tests; then install and launch on an isolated emulator. Real device encoder, permissions, real two-user Note, live location, seen/unread, upload/play and theme tests remain necessary.
- Full Instagram feature parity is not verified or guaranteed. Remaining work includes multi-clip timeline and advanced photo/video effects, voiceover/captions, full map UI, remaining profile/settings/chat actions, and systematic UI/regression/real-device acceptance testing. Commercial music library needs rights; video calling/voice changes and website changes are excluded by owner.
