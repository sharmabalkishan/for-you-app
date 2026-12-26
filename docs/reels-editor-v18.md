# For You clip editing (V18)

Adds a local, bounded editing pipeline to the existing video post composer, preserving the original story publisher and managed upload lifecycle.

- Trim start and length, playback speed (0.5, 1, 1.5, 2×), six color treatments, fit/fill, one text overlay (position, font, color and background).
- Original audio, mute, or replacement with a local audio file the user has rights to share; choose start and volume. No online music catalog, scraping or paid API.
- The actual edited MP4 is exported locally, playable before publishing, and can be saved to the device. Changed edits invalidate the cached preview. The published file is the same edited MP4.
- Existing portrait video targets and 15-second/15-MB export limit remain. An exact rendered frame can be selected as a bounded JPEG cover, stored only on managed-video posts. Server rules validate the format/size and paired upload state, not image bytes. No production rule deployment.
- No package, signing, billing, bot, Auth, direct chat or existing account/data changes.

## Device QA (not replaced by source CI)
1. Pick portrait and landscape clips; check 0.5×, 1×, 1.5× and 2×, start/length, fill and fit. Export and check actual MP4 duration/dimensions and A/V sync.
2. Review all six colors, each text position, text readability, and volume.
3. Pick a local authorized audio file, select an offset, try insufficient audio and verify usable error; verify original/mute/replacement and volume in the exported MP4.
4. Select a later frame for the cover, post with the existing uploader, and inspect the grid/DM preview. Verify retry does not duplicate post/upload.
5. Save locally, cancel/edit/re-export, background/resume rendered playback, and run the unchanged photo post and story upload paths.
6. Test on multiple Android versions and hardware codecs. Source CI does not prove physical camera, codec, or playback behavior.
