# V24 — managed photo/video carousels

Source-only feature branch based on verified V23. No production deployment or
APK/signing change. Existing legacy photo, single-video and bot records keep
their existing schema and media paths. Older clients safely skip the new
carousel type (upgrade required to see it).

## Contract
- 2–10 ordered image/video items. The composer can reorder or remove items
  before first upload; after an attempt, reset the incomplete draft before
  changing selection. Each clip uses its first 15 seconds, original aspect
  ratio (standard quality), H.264/AAC; photos are compressed JPEGs.
- Private Supabase media relay uses the existing free bucket, under a separate
  post-carousel prefix. Per-slot bounds: JPG ≤2 MiB, MP4 ≤15 MiB, whole carousel
  ≤45 MiB, advisory ≤20 carousel objects per owner. No public bucket/URL or
  additional paid service. The capacity limit is deliberately conservative.
- Firestore posts retain mediaUrls; new carousel docs also include ordered
  mediaKinds. Each reference must match the exact post ID and slot. The upload
  marker in postVideoUploads includes immutable mediaKinds; creation + activation
  and deletion + deleting state are atomic. Existing media management settings
  can retry cleanup of unfinished/deleted carousels.
- The relay verifies Firebase identity and Firestore audience for each read;
  signed URLs last 60 seconds and aren't persisted in post/DM data or cached
  as carousel photos. Upload validates MIME, size and file header; verify
  requires all expected stored objects and aggregate size before client publish.
  Firestore rules cannot inspect remote Storage bytes; an abusive custom client
  could create exact references without calling verify, but missing files fail
  safely in resolution. No production credentials or migration added.
- Feed, detail, profile/discovery previews, saved/reposted content, DM cards and
  followed-post activity use the same record policy. Carousel video plays only
  on the active visible settled page and pauses/releases on swipe/background/
  obscured state. Direct detail opens at the tapped page. Mixed albums appear in
  Posts/Feed, not the standalone Reels/Clips stream.
- External share and DM use canonical post links/live references, not signed
  media URLs. Native share counts the chooser launch (existing per-user
  deduplication), not confirmation that an external recipient received it.

## Verification and release gate
1. Source CI: Kotlin compile/unit tests, emulator tests for draft pairing,
   10-item validation, private/read/delete rules, likes/saves/DM, Deno relay
   typecheck and pure slot/byte/inventory tests.
2. Physical-phone QA: select/reorder 2, 3 and 10 mixed items; test image followed
   by video and reverse order, 15-second trim, upload progress, network failure,
   retry/reset, off-screen pause, mute/unmute, double tap, swipe and dots,
   Profile/Saved/DM/deep links; check private/block/delete from a second account.
3. Production dependency order (not performed by source checks): after
   approval, deploy compatible Firestore rules and relay, then same-package/
   same-signature app update. Review capacity and test with existing accounts.
   Older installed app versions cannot display new carousel records.
4. No production data is reset; no changes to Auth, Stories, bot schedules,
   voice calling, permanent signing, billing or deployment.
