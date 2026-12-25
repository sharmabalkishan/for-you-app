# Stories V2 — validation and release gate

## Branch isolation
This feature branch descends from the approved version 7 social-fix base. No package ID, signing configuration, authentication, voice call, existing feed or legacy story collection is replaced. Do not deploy rules or publish the application until the branch checks and device tests pass.

## Automated checks (GitHub Actions, Verify Stories V2)
- Android debug assemble + existing unit tests.
- Firebase Emulator: existing tests plus V2 public/friends/close-friends access, expiry, atomic view deduplication, media dimensions, exact publish expiry, recipient DM access.
- Deno type-check for private media service.
- No signing key changes; the debug artifact is not suitable for updating a signed production install.

## Backend prerequisite (free tier, existing project)
1. Inspect the existing Supabase storage policies for any generic policy granting authenticated or anon access. Provision private bucket via `supabase/story-media-v2-setup.sql` only once; verify that no existing policy grants direct access to it.
2. Deploy `story-media-v2` with Supabase gateway JWT verification disabled (the function verifies Firebase ID tokens itself against Google's JWKS). Retain existing send-chat-push untouched.
3. Optionally enable the authenticated hourly cleanup job with the supplied SQL and a scheduler-only secret (after QA). Verify unauthorized cleanup fails. Deploy Firestore rules and indexes only after the emulator and Android checks pass; deploy existing Firebase Hosting plus story fallback page. No Firebase Storage or Blaze activation.
4. Smoke-test unauthorized media requests (401), expired and blocked requests (403/410), and authorized upload and playback from a test account.
5. Build using the established release keystore, verify certificate equality against the current APK, then roll out through existing updater only after device test approval.

## Two-device QA
- Two previously registered accounts and mutual friendship: post public, friends and close-friends photos; view on the other device without refresh; verify outsider cannot open restricted story or DM card.
- Legacy stories and feed remain visible; auth and old chats retain existing state. Call both directions after opening/closing stories.
- Tall, landscape, square, rotated camera JPEG; photo contain vs fill, pinch/pan, text draggable and scale/rotation within safe area, gradient text-only, 720×1280 and 1080×1920 files.
- MP4 landscape/square with audio and without audio; trim to 15 seconds, output H.264/AAC where source has audio, thumbnail, no stretched media; test codec limitations on older phone.
- Photo duration 5s after image ready, real video position, pause/hold, left/right taps, group swipe, swipe down, app background pause, audio mute.
- Send to two friends: ensure one authorized and one unauthorized recipient has clear status. Open card, back to same chat scroll, reply and check notification; delete story while viewing then reopen card; expired/deep link and links before sign-in.
- Retry upload via slow network/flight mode; clear temp media; verify no duplicate active draft, counts or chat message from normal single-send tap.
- View repeatedly/rotate and verify count stays one; author viewer list and emoji reactions; delete and save owner story; save a highlight, confirm profile visibility and audience rules after original story expiry, remove highlight independently.
- Test blocked user and removed friendship; close friend removal must invalidate media GET; signed URLs expire within 60 seconds and never later than story expiry.

## Explicit scope and remaining limitations
- Friends maps to the existing mutual friendship graph, not a new follower network.
- Photo/text overlay is baked into image, and video uses a Media3 static bitmap overlay; current editor supports up to 12 movable text/emoji layers with color, pill, font and alignment, not a full sticker library or brush. Video contain uses a media-colored gradient in the letterbox (not a live blurred video backdrop), and the composer previews the video first frame instead of full playback. Long videos trim to 15s rather than split. HD export on codecs/devices that support it.
- Viewer discovery queries carry metadata only; actual media is checked server-side. Expired metadata may remain in Firestore until administrative cleanup; relay opportunistically removes old objects on uploads. Optional hourly media-only cleanup is supplied in `supabase/story-media-v2-cleanup.sql` and requires a random scheduler-only secret provisioned in Vault and the Edge relay. It is not enabled in production. Explicitly saved owner highlights retain a separate authorized media copy until the owner removes it; the original story still expires after 24 hours. Expired content never receives a new signed media URL.
- Share counts represent distinct sharers, not every sent DM. Repost is a restricted live reference to the original, not a permanent copy. No private story media or author-name preview is embedded in DM documents.
- Physical-device acceptance and production deployment are mandatory before calling the update complete.
