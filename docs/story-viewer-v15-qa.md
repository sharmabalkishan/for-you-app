# For You story viewer upgrade

Built on the verified V14 feed branch, no production deployment, APK build, signing, bot or live data changes.

- Current V2 Stories: full-height media preserving the selected contain/cover mode, current-author progress, timestamp, close/menu, sound, tap left/right, swipe across authors/down, hold-to-pause. Playback stops while typing, opening comments/share/insights, or backgrounding the app.
- Private heart-like uses the existing one-viewer document; likes and emoji reactions are independent. No public liker list. Owner insights show liked viewers.
- New audience-visible story comments are distinct from private chat replies. Existing allowReplies flag also disables comments; comment composer clearly explains visibility, rules check expiry, audience, blocks, identity and owner moderation. No comment/media migration required. Existing mutual-friend/close-friend story access is unchanged.
- Share uses existing rich story DM cards (eligible follows, friends, recent chats); recipient access is still enforced on the server. External link only for share-enabled public stories. Existing Highlights, save, report, mute, and reshare retained.
- Legacy photo/text stories use the new controls, heart/reaction, and verified private reply. Audience-visible comments and canonical rich story shares are V2-only to avoid exposing older legacy media. No older data changed.

## Device QA
1. Open another person's story from tray/avatar. Confirm current author's progress segments, username and time. Tap author to profile; tap close or swipe down; tap left/right changes segment and swipe horizontal changes author. Hold for >0.3s then release, verify no unwanted navigation.
2. Photo and video: confirm no stretching, correct fit/cover, playback clock and video end, mute/sound. Press/hold, type (including empty focused input), open menu or sheets, background app; progress and playback pause. Resume without jump. Expired/missing/loading failures show retry/report/profile fallback.
3. Single heart toggle persists on reopen, repeated taps do not create extra views. Long-press heart shows emoji reactions; author sees liked/reaction viewers. Failure rollbacks tested offline.
4. Send private reply: confirm recipient gets rich story card and note. Comment icon opens real audience-visible comments, create/read/delete own; owner can moderate; disabled replies/expired/unauthorized viewers cannot read/write.
5. Send story to eligible account via DM, open card, verify restricted recipient rejection and public copy/share link. Owner menu functions still work. Repeat in legacy viewer for photo/reply/reaction.
6. Manual real-phone check required before release. Coordinate new rule deployment with an upgraded test build; current production rules do not yet permit new likes/comments.
