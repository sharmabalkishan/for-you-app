# For You V10 feed QA
Base: signed V9 Inbox commit 60dd40194df85d8d02b8faa2c8563174d14c89cb; Android applicationId remains com.aistudio.foryou.app.
No data reset, new Firebase project, signing key, billing, or production deployment. The existing For You brand/type/style is retained rather than copying another proprietary interface pixel-for-pixel.

## Changed and compatibility
- HomeScreen: a single merged legacy/V2 story tray, media-only flat cards, image dimensions, video viewport playback, author/story route, feed refresh, actual follow badges, rich captions, likes list, comment/share sheets.
- PostLinks, MainActivity, AndroidManifest, Firebase hosting and PostDetailScreen: canonical /p/:id, old /post/:id and foryou://post/:id; direct single-document resolver; auth handoff stays in app shell; generic share landing page does not expose private post assets.
- FollowRepository and profiles: symmetric **directional** following/follower edges, private pending requests, approval/decline, live counts derived from edge collections, existing legacy friendship-based chat/story/old-post permissions preserved. No friendship migration or private-access expansion.
- SocialRepository: deduped share markers (one counted sharer per post), nested comment traversal, atomic comment-like markers/counters and delete action. Android OS share chooser does not prove completed native sharing, so opening it does not increment the count.
- New rules are additive, preserve existing photo/video mediaUrls and likesCount/commentsCount names. No mass schema rewrite. Existing media-only create rules remain in place. New follow and comment-like/share writes need reviewed rules deployment; older app versions tolerate optional fields.
- Audit finding: existing friends-audience Firestore list/get and post likes/comments counter rules have broad legacy access. Fixing them needs a safe query/security migration and older-client regression tests; this change intentionally does not widen those rules. Do not consider private-audience hardening or all activity notifications complete.
- Cloudflare account had no configured zone and R2 was not enabled; no R2/billing changes. Default SHARE_BASE_URL is the existing for-you-f6027.web.app. Hosting rewrite/app-link availability requires deployment and real-device verification.
- Video upload and true mixed media carousel still require a verified licensed-media/storage delivery path; current posted video and photo carousel playback preserved. No automated bot/calling/inbox redesign work in this PR.

## Manual checks (not yet device-verified)
- Install the signed V10 candidate over the same-certificate V9 without uninstalling. Verify all existing accounts, chats, stories.
- Check header bell → DM → create; bottom Home/Search/Create/Clips/Profile avatar; exactly one story tray and real unseen/seen rings. Verify active avatar opens author story first, expired/missing story opens profile, author handle always opens profile. Verify no extra card borders/blank gaps on tall/wide images.
- Reject text-only composer and malformed records; swipe a photo carousel; double tap twice (one like); video auto-pause outside viewport and mute/play controls.
- Open likes list, expand caption, tap mention, filter/clear hashtag. Save/unsave and like with offline/permission rejection; inspect rollback.
- Verify Follow/Following on public profile; Requested/cancel on private; accept/decline from private own profile; counts update, existing friendship and message history survive.
- Copy generated /p link, send to existing chats/follows via DM rich card, Android native share; old /post link and app scheme work. Verify login preserves deep link, missing/deleted or restricted post fallback and Retry. Verify deployment before asserting external link works.
- Open comments, reply to a reply, like/unlike same comment with two devices, delete own or moderate as post owner; verify no drift. Verify legacy notification badge.
- Refresh repeatedly and pull-to-refresh, offline and recovery. Check Android back handling and audio-only calling is not regressed (two real devices required).
