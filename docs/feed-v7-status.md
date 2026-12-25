# For You Feed V7 — continuation audit

Base: `fix/restore-social-features-dec-2026` at `a9d4deb24786e3344f84d13b74d91712c56518fe`. The earlier `feat/instagram-parity-feed` is unchanged at main and does not contain the newer native Version 7 fixes. This is a feature branch in the same existing application, NOT a new app.

## Recovered work
- Native Compose HomeScreen already has a story tray, like transaction, long-press reactions, comments/replies, save, hide, share, post link, and pull-to-refresh. Their real-device behavior still needs testing.
- CreatePostScreen previously allowed caption-only sharing and a selected video could fall through to a text post. Video hosting is not implemented there.
- SocialRepository uses existing photo/video and mediaUrls schema; multi-photo is represented as photo with up to three URLs.
- Story PR #24 is open/draft on feat/instagram-stories-full, based on the same native restoration branch. Its observed head f2d44f5eeee123dc376ee8b1db3a7ac2f6ef8ec8 had a successful Verify Stories V2 run (51809923941). Do not duplicate that implementation.

## This increment
- Filter invalid/legacy text records from feed and media post card; keep database records.
- Require a valid media reference at ordinary composer and repository create boundary. Reject unsupported video-upload flow visibly rather than silently turning it into text.
- Add distinct username/profile and avatar/active-story navigation with expiry recheck.
- Add explicit refresh affordance; retain pull-to-refresh; show hide failure instead of false success.
- Display natural photo aspect ratios within 0.5–2.4 bounds with Fit to avoid distortion; preserve existing For You styling.
- Candidate Firestore create-only rule rejects text/missing/bad entries while legacy data remains readable. Provides a scoped regression test.
- Add unit tests and non-deploying CI.

## Not ready for merge/deployment
- Existing AI-generated daily and on-demand Shayari currently create text-only documents directly. The candidate rule would reject those writes. Migrate these feed writers or intentionally retire their feed publishing (not AI chat) before rule deployment. Old clients attempting text-only writes will be rejected by design.
- Remove or redirect remaining camera text-only entry points, and test profile/saved/liked legacy rendering policy.
- Complete hosted video upload and in-view muted playback/pause; reuse the authenticated media infrastructure from draft Stories PR after security review; mixed photo/video carousel migration is not implemented.
- Media reference validation is structural, not MIME or content verification. Restrict allowed media hosts, verify actual upload and access control in media storage in later work.
- Existing counters, friendship creation and friends-only read rules require stronger transaction/authorization logic; do not claim secure parity yet.
- Refresh listeners, profile errors/retry/reporting, mute user, comments/share/reactions and friend lifecycle need QA and gap fixes.
- Merge/integrate with Stories only after Feed changes tested; keep PR #24 and historical documents intact.
- No production deploy, release build, signing key change, billing change, or app uninstall authorized by this branch.
- CI verification and two-device Android QA are mandatory before signed release. Package com.aistudio.foryou.app; preserve permanent signing cert.
