# For You V12 Story camera — QA and boundaries

Base: verified V10 feed/story source 8317168391847d5729262c7f4777fc6785feb357. Bot chat remains out of scope. Existing app ID and private story upload relay preserved, no new service or billing.

## Modules
- StoryCameraContainer / StoryViewfinder / StoryToolTray: native CameraX camera, original For You design, mode strip, gallery, flash, capture, timer and settings.
- MediaCaptureService: scoped camera lifecycle/permissions, photo/video recording, capped clip, fallback to photo/gallery when camera use-case combination is unsupported.
- StoryCameraPolicy / StoryCameraGestures: axis classification, edge swipe, mode changes.
- StoryCameraMedia: sequential collage, silent forward/reverse loop encoder, MediaStore export.
- StoryEditorCanvas / StickerSheet: normalized drawing + undo/erase, decorative labels, mentions; existing StoryComposerScreen handles editable layers, export, privacy, progress.
- StoryMediaProcessor: JPEG or H264/AAC 30fps MP4 target, 1080×1920 default and 720p fallback, max photo 2 MB / video 15 MB, first 15 seconds, raster overlays. Video tones and drawing added before upload.
- StoryV2 upload and Firestore existing 24h expiry preserved. Default allowReplies is true for legacy documents. Optional false field validated in local rules and DM create check. Deploy reviewed rule update before testing reply opt-out on production; default true is backward compatible. No Firebase Storage rules are needed for the existing private Supabase story media relay; never make that bucket public. No deployment from CI.

## On-device acceptance (not yet performed)
- [ ] Same package and permanent cert; update over V10 without uninstall; preserve login and chat history.
- [ ] Home left-edge swipe right opens only Story camera; vertical feed scroll/carousel remains usable; swipe left/X/Back returns.
- [ ] Camera permission denied -> gallery/text fallback; microphone permission denied -> silent clip.
- [ ] Swipe up gallery, pick valid photo/video; cancel/rotate; tap shutter photo; hold then release video; preview flip/flash; 15s stop.
- [ ] Layout 1×2, 2×2, 1×3; front/rear sequential pair; timer 3s/10s; hands-free, loop plays forward then reverse (device codec support required).
- [ ] Text story, text layer fonts, alignment, move/pinch, safe zone, mention, label, drawing, highlight/neon/eraser/undo, tones.
- [ ] Gallery save Android 10+; valid output 9:16 1080p or fallback 720p, clip <=15s/15MB; upload progress and retry.
- [ ] Your Story, Close Friends (non-member denied), Send after publish opens existing recipient sheet with audience restrictions. 24h expiration and previous Story viewer still work.
- [ ] When revised rules deployed, allowReplies false blocks replies including direct writes; old stories default true; allowShare still enforced.
- [ ] POST and REELS route to existing post detail composer; LIVE is explicitly unavailable. No real LIVE or paid dependencies.
- [ ] Auth, Feed, Chat, Stories, app restart, private story access regression smoke test.
- [ ] Physical two-phone voice test is separate, no change or fix claimed.

## Not full parity
No proprietary pixel-perfect clone; reference image was not provided. No concurrent front/back stream, real face AR, licensed music search, lyrics, interactive poll/quiz/countdown/link, or 60-second multi-segment capture. Text location/hashtag labels are decorative. Live mode explains unavailability; do not ship it as real streaming. The gallery control displays the last selected item, not an unconsented scan of the camera roll. DM send publishes a story first after confirmation, then opens the controlled viewer share picker. Camera hardware and codec support require real-device QA.
