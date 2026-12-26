# Private story archive and Highlight albums (V17)

Additive changes to V16. No production deployment or signing changes. Stories still expire at 24 hours. New private archive is opt-in through the composer, or manually save before expiry from the story menu. The archive media copy is retained for 30 days from the original story creation; a per-account advisory capacity check (~20 copies) and cleanup protect the existing free storage pool. No recovery for media already cleaned up. An archive-only document lives in storyArchiveV2 and is readable by the owner; the media service authenticates the same identity and signs private paths for at most 60 seconds. Drafts are retryable while the original is active. Removing an archive does not delete a Highlight; deleting an active story does not implicitly remove explicit saved copies.

Highlights retain each story's original audience, with no public conversion or audience promotion. Group by editable album name; previous highlights remain under Highlights. A valid saved archive can create a Highlight even after the live story expires. Archive retention is bounded; not unlimited storage. Interactive sticker responses remain tied to the original story, not replayed in saved media. Existing signed URL limitations continue (short-lived access after permission changes).

## Verification and rollout
- Firestore tests for authorization, cap on exact retention, expiry, audience preservation, album rename.
- Android compile and unit tests workflow.
- Media function source change needs coordinated deployment to the existing Supabase project and QA using two signed-in test accounts, first verify actual available storage quota. No billing change. Never grant public bucket access. Existing cleanup token job also removes archive objects older than 30 days after deployment; expired metadata remains owner-deletable.
- Device: publish with archive off/on; retry failed copy; reopen Settings archive after restart and story expiry; share no archive URLs; verify another signed-in user cannot access; move items between named albums; check public/follower/friend/close-friend access; remove archive, keep highlight; retry exhausted storage without failing story publication.
- Still pending: advanced Reels editor/discovery, more advanced feed/profile/inbox features, true AR/dual camera, licensed music catalog and live streaming infrastructure. No fake features or paid dependencies.

## Clips
The Clips tab now uses viewport-height cards and snapping vertical scrolling, sharing the tested Feed action handlers. A single eligible visible video plays, including pause on app background and when an in-card menu, likes or reaction picker is open. Captions are bounded on clip pages; photo feed remains unchanged. This is a viewer improvement, not an advanced video editor or recommendation engine.

## Inbox integration
Inbox avatars now include accepted followers-only stories, start at the first unseen story and update V2 rings only after server-confirmed views. Notes can explicitly target mutually accepted follow relationships (both directions), without changing visibility of legacy Friends notes. The server checks pair membership, expiry and block status; the client filters outdated listener data when a relationship changes. Duplicate note reply taps are guarded while a send is pending.

Highlight playback now advances through photos and completed videos, supports tap zones/hold pause on photos, and pauses saved-story audio on background. The first archive/Clips commit passed all three source CI jobs (51977862470); subsequent changes require a fresh green check.
