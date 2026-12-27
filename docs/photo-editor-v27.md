# V27 ordinary photo editing and safe rotation

This change works inside the existing ordinary photo post composer (camera or selected photos, up to 3). It is independent of the existing 2–10 mixed photo/video carousel, Reel export and Story publishing logic. Existing account data, application ID, voice and signing are untouched.

- The original compressed JPEG is retained in the current draft; each edit is rendered from that baseline, never from a prior filtered copy.
- Select a photo (when multiple selected), choose Original/Warm/Cool/Mono/Fade, rotate 90° or reset edits. Preview and createPost both use the edited data URI, not a visual-only filter.
- Renderer runs off the main thread, keeps 720px bound and 140KB JPEG upload budget, never sends original photo elsewhere.
- Rotation/filter/remove/media-picker/publish races are blocked; async results apply only if the exact captured item is still present. Failures keep previous image and offer an error.
- Existing camera permission flow and Android media picker are unchanged. Published posts and gallery files are never overwritten.

## Test plan
- Pure policy tests: rotation/reset, tone channel transformation, alpha preservation and clamp.
- Robolectric native graphics test: encode a colored 48×24 JPEG, rotate/filter it, verify actual 24×48 output and monochrome pixels, bounded encoded output and reset.
- Physical device: choose 3 distinct photos; apply a different tone on each, rotate/reset one, attempt rapid edit/remove/share while rendering, verify preview matches uploaded photos and no unrelated photo changes. Repeat with camera and gallery, low-memory hardware, backgrounding/rotation. Existing draft selection loss on process death is not addressed.
- Source CI/physical device verification remains necessary. No backend deployment required for the photo editor itself. Existing V26 staged production rule/relay compatibility remains a separate root task.
