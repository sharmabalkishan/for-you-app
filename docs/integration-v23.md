# V23 — cross-screen integration and regression checks

Base: the verified V22 branch. This is a source-only change; no production
deployment, APK distribution, signing change, new Firebase project, billing,
voice-call redesign, or bot changes.

## Shared contracts
- Feed, Explore, Clips, Profile, direct post details, DM previews and followed-feed
  activity use one media/audience policy. Malformed individual post records no
  longer stop the entire feed. Verified accepted friendships gate friends-only
  content; hidden posts stay hidden in recommendations but intentional direct
  links can still resolve. Private posts never render as shared previews.
- Home, Inbox and Post Detail share an account-scoped V2 story tray and seen
  cache. Legacy story viewer observes the live record rather than playing its
  captured stale media after deletion. Both viewers reject expired/inaccessible
  content and provide retry/navigation fallbacks.
- HTTPS and app-scheme post/story/profile links share strict parsing and
  configured share domain. Auth/profile setup retains a pending target, and
  matching top routes are not duplicated. A chat route is validated against
  the loaded two-person conversation before enabling ordinary messaging.
  Existing incoming call behavior is preserved.
- Profile listener, conversation loading and message history have retry paths.

## Automated checks
Run the existing source-only workflow: Kotlin compile/unit tests, Firestore
emulator tests, and media relay typecheck. SocialIntegrationV23Test checks
cross-screen eligibility, link resolution, notification targets and chat
membership. The emulator integration scenario creates an actual media post,
saves it, shares it, restricts/deletes it, and checks access without deleting
the old saved reference or message.

## Manual two-account QA (physical devices still required)
1. Create a photo/video post; no standalone text post. Check Home, Profile,
   Search/Explore and Clips. Double tap, save, comment, follow and share.
2. Open an eligible post via DM and external link both signed in and signed
   out. Return from login to the original target. Switch to private/delete;
   old cards and links must show unavailable, not old media.
3. Home and Inbox rings should agree; tap avatar for active story, name for
   Profile. View, expire/delete an open story, retry failed asset, then exit.
4. Test follower/close-friend visibility, unfollow, block and unfriend; verify
   no inaccessible story/post preview appears. Test the original user's own
   posts and private saved tab.
5. Test a real DM request, accept/decline, opening through Profile and Inbox,
   offline/reconnect, invalid route, and existing message history.
6. Verify Android App Links on a configured live domain and notifications
   after sign-in; live domain association is not deployed by this change.
7. Verify the existing two-way voice flow separately on two phones; this
   change does not claim to fix calling.

## Limits
The existing schema supports up to three photos or one video per post; mixed
image/video carousel migration is not part of this change. Legacy story
server-side audience rules are not migrated; client eligibility is tightened.
Existing V22 in-app followed-post activity is not background push.
No physical-device tests or production data migration are implied.
