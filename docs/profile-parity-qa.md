# For You Profile upgrade (staged, no app upload)

Base: V12 verified Story Camera (37e6d351525130a803c67ed81c959996c3cf7659). Original For You palette, not pixel-identical Instagram; reference filename was not supplied as an accessible image. No main merge, app APK assembly, publishing, hosting/rules deployment or signing change.

## Routes
Native AppOverlay navigation, saved by stable IDs: Profile tab; EditProfile (/profile/edit); ProfileShare (/profile/share and canonical /profile/:uid); ProfileConnections (/profile/:uid/followers, following, followRequests); ProfileDashboard (/profile/dashboard); ProfileBanners (/profile/banners); Settings (/settings); ProfileAvatar (/profile/:uid/avatar). Profile + and DP + open existing Story Camera modes. Existing Settings Saved, Liked, Help, About and Logout confirmation now dedicated pages. Android OS chooser is used for native share.

- Home tab including re-tap calls refreshHome (existing duplicate guard), scrolls to top; separate refresh row removed, pull-to-refresh remains.
- DP: active author-specific Story V2 query, legacy fallback; expiry checked at click; no story -> avatar page. Ring sync error -> retry or avatar fallback.
- Followers and following are transactional edge counts from existing graph; no client-mutable count fields. Existing friendship/chat schema intact. Follow requests full page; remove follower is atomic pair delete.
- Edit profile saves user + directory in one transaction; only owner document has WhatsApp phone; validate HTTPS links and normalized wa.me digits. Banners are editable text labels. Legacy usernames checked by directory lookup and new claims serialized; existing legacy duplicates must be audited/resolved before enforcing universal uniqueness (old clients can still create unclaimed names). Rules require handle claim for renames; rollout needs updated rules first; old clients cannot rename under tightened rules.
- Reposts reference public posts, no media duplicate; removed/private source filtered. Marker contains only originally public post ID, may remain visible until removed. Tagged users explicitly selected in composer (max 5), loaded via tagged arrays and existing access checks. Existing videos shown with a play tile when no thumbnail; do not fabricate thumbnail. Dashboard reports unique opens per public post (explicit detail open, one per viewer) on posts published last 30 days, plus existing likes/comments/shares; no historical view or cross-post reach fabrication.
- QR generated locally with ZXing; HTTPS profile URL preserves target via auth; staged Firebase Hosting profile landing page must be deployed to make browser fallback work. WhatsApp launches existing app with web fallback and no auto message.
- Firestore optional fields remain absent on legacy documents. Owner-only WhatsApp, paired profile edit, claim and unique-open markers, public repost and tags validation, required indexes in firestore.indexes.json. Before app release, deploy reviewed rules and indexes + hosting in separately approved rollout. No live data changed.

## Manual QA
- Home repeated tap refreshes only once during sync, scrolls to top; pull-down still works, no extra Refresh button.
- Current account, other account, private profile, blocked/deleted profile, back from all full-page flows, keyboard/small device.
- Active story DP opens author's stories; expired/no story opens avatar; + opens camera; support legacy story. Story viewer returns to profile.
- WhatsApp installed/not installed/no number/invalid number; no automatic outgoing message; numbers never written to directory.
- Edit valid name, duplicate handle, malformed link, offline save rollback, photo, categories, banners; same existing user data. New signup after rules rollout; prior installed clients still sign in.
- Followers/following search/follow/unfollow/request/accept/decline/remove; counts change without drift; private list access denied.
- Profiles have only own posts in Posts, video in Clips, public repost references, opted-in explicit tags; settings saved/liked grids independent.
- QR/copy/native share and signed-out link routing; deleted profile fallback.
- Dashboard validates real distinct open counts and no self/private view increments. No production data writes from CI.
- Auth/Feed/Stories/Chat smoke test and physical device before releasing. No actual screenshot or app/device test yet.
