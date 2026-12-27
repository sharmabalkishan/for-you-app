# V27 phone-reported regressions

Real-device report from signed V26: Follow loading, missing profile counts, retry banners, wrong map navigation, limited post editing and zoom, redundant profile toolbar.

## Verified production blocker (read only)
GitHub Actions audit [52061183345](https://github.com/sharmabalkishan/for-you-app/actions/runs/52061183345) read the real Firestore rules release and composite index metadata with HTTP 200. Live rules source matches the previously deployed fix/restore-social-features-dec-2026 revision, last updated 2026-12-25. Its SHA256 differs from V26 staged rules. Follow requests/edges, inbox notes/preferences, profile pins and managed media markers are missing in live rules. There are zero composite indexes reported ready; the staged six indexes are required by stories and posts. These are confirmed backend incompatibilities, not evidence of a phone network failure. Do not fake zero counts or pretend denied requests succeeded.

## Client changes
- Failed follow relationship reads become actionable Retry instead of indefinite Loading; only server-confirmed relationship state enables mutation. Existing data retained; no fake success.
- Profile pull refresh restarts profile-owned listeners; empty confirmed counts display 0, unavailable counts stay unknown. Own profile drops the duplicate main header; Settings only in profile corner. Activity has a Follow Requests row. Post create routes to camera in POST mode; story entrance remains STORY.
- Inbox Map opens an actual dedicated map screen using a low-volume OpenStreetMap public embed, explicit browser fallback, and no GPS/recipient location collection. Friend locations are not implemented and location sharing remains off. No paid provider.
- Single-photo composer automatically opens a local editor with rotate, center crop, tones, brightness, contrast, saturation and final rendered JPEG. Mixed managed carousel remains a separate existing editor; no new media or music sources.
- Two-finger temporary photo zoom with bounded panning; regular tap/double-tap and carousel gesture are preserved by design, device tests remain essential.
- Optional refresh query failure no longer aborts all primary queries; handle story close-friend listener failures without crashing.

## Safe rollout gate
Before any broad shared production rules/index/relay release, verify legacy chat/calling/auth compatibility in emulator, compare and retain exact live source for rollback, add indexes and wait READY, inspect relay deployment, verify free-plan quotas and stage rollout. Never delete accounts, chats, media or rotate app key. No public APK or live deployment in this source-check commit.

Physical tests: zero and nonzero counters on two accounts, follow/unfollow/private request approval; refresh when online/offline; map open/back/pan; camera capture/gallery, edit and publish single photo; photo pinch with pager/double tap; full profile/nav and existing chat. Verify real phone and actual backend separately.
