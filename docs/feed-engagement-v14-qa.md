# For You feed engagement

Source-only feature branch based on the isolated V13 signed-test build. No APK, live Firestore deployment, auth, bot or signing changes.

## What changed
- Home and Post Detail reuse the compact full-width media card; inline live Like, Comment, Repost, Send counts, Save; existing story-first avatar, caption expansion, link/DM, reactions and report/delete flows remain.
- Follow/Following/Requested uses the existing follow repository and private-account handling. No new per-post follow collection.
- Video uses its actual aspect ratio (bounded for extreme media) and mute/pause controls. Optional audio attribution uses existing/authorized post metadata; no new music library or external track retrieval.
- Repost is a public-post reference to the existing Profile Reposts tab, not a duplicated media upload. New counted markers are paired with post counters in a transaction/rules. Old uncounted markers remain removable without decrementing another user's count. Historical repost totals have not been backfilled; existing documents default to zero. Share count continues to count unique sharers, not each send.
- Firestore changes must be rolled out together with compatible app clients. Do not deploy these rules before validating upgrade compatibility; older clients that create uncounted reposts will not be able to write them after rules change.

## Manual device checks
- Scroll a mixed photo/video feed: photo proportions, carousel swipe/dots, no decorative blank card, video plays muted only in-view and stops off-screen; mute and pause independently.
- Avatar opens an active story first; author opens profile. Follow public author, unfollow, request private author, cancel, verify counts/reload.
- Single and double tap like, long-press reactions, count opens Likes, comment/reply and comment-like, save and remove bookmark. Offline/error rollback.
- Repost public post: count +1, Profile Reposts tab shows it, repeat tap removes, count -1; confirm duplicate and standalone count mutations rejected. No repost for private/friends posts.
- Send post via DM, copy canonical link, native share; open resulting link and deleted-post fallback. Save still works on eligible posts.
- Check small viewport count labels, captions/mentions, bottom nav and existing Home tap refresh. Test with two real accounts and original package/signing before releasing.
