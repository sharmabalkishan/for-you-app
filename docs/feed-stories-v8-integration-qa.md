# V8 integration QA and release gates

This branch joins Feed PR #26 and Stories PR #24 with both histories intact. Version code 8 / 1.4.0 uses the original application ID and verified permanent signing certificate. The QA workflow signs only after Android, Firestore and Deno verification. No production deployment or public release.

- Media-only creation/filter; duplicate cards are removed. Legacy data remains in Firestore. Automatic/on-demand standalone AI text-feed publishing is disabled; AI chat untouched. Add an actual photo in the composer to share Shayari.
- Both legacy and V2 active stories contribute to avatar rings; tapping an avatar opens its active V2 story first, then legacy story or profile. Name still opens profile. V2 errors offer retry, report, close, and profile when the author is known.
- One sufficiently visible video can autoplay muted; pause/unmute controls, double-tap like and release on scrolling/background/overlays. Test actual device gesture routing, decoding and lifecycle before release.
- Explicit and pull refresh reattach feed/story/saved/hidden/friend listeners, saved/hidden server reads included.
- Emulator tests intentionally do not deploy the rules; new rules are stricter for posts and friendship creation.

## Remaining release gates
- Hosted feed video/mixed carousel upload and storage authorization, max-media migration, mention navigation, mute-user handling, counter/comment authorization and profile fallback QA.
- V2 story media relay bucket/permissions and endpoint deployment, production Firestore rules/index rollout compatibility audit for older clients, actual Android 2-device and offline QA. No live data has been modified.
- Verify artifact package and certificate, update on V7 without uninstall, test Login, Stories, Feed, Chat and existing data.
