# V25 — media publish regression and privacy safeguards

Source changes only; no deployment, APK distribution, production-data migration or signing changes.

- Stable composer upload IDs and immutable prepared files during same-screen retries; after state restoration a published marker recovers success without a second publication. A pending draft with lost prepared files requires explicit reset rather than substituting new bytes.
- Draft reset first atomically transitions to cancelling; active media is preserved. Cleanup is available in Settings after a three-minute grace period. The relay rechecks the marker after new uploads and removes late writes if cancellation or deletion won. Unknown marker reads fail closed without deleting bytes. Existing single-video clients retain their legacy draft cleanup protocol to avoid breaking older builds.
- Carousel retries validate size and media headers; same-size acknowledgment is not cryptographic content equality. Original prepared bytes are reused by the upgraded client. Storage inventory limits are advisory under concurrent writers.
- New post DM cards carry references rather than permanent media/caption copies. The client resolves authorized live posts. Existing messages are not rewritten. Previously issued signed URLs may remain valid for their short TTL.
- Direct link routing avoids duplicate adjacent details of the same post. Managed preview failures no longer persist in the global thumbnail miss cache.

## Regression checks
Kotlin unit tests, Firestore emulator rules (including cancellation and publication races), Deno policy and actual carousel-handler tests with mocked storage. No production storage/network or physical-device behavior is established by these tests.

## Physical-device checklist (pending)
1. Compose 2–10 mixed photos/videos; interrupt publish, retry, and verify exactly one post. Repeat with process recreation and a lost success response.
2. Cancel an incomplete upload, confirm it cannot publish, and clean up after three minutes. Confirm published media survives Reset.
3. Open public shared post in a second account; change audience/delete, then verify feed, detail, saved, profile and DM no longer reveal media without access.
4. Verify carousel swipe, video autoplay/pause/mute, story avatar vs handle routing, deep-link auth return, and home reselect refresh.
5. Confirm Auth, existing story and chat flows work; test real Android camera/media and voice separately on physical phones.

Keep the existing package, permanent signing key, Firebase project and free-tier relay. Stage rules and relay compatibly before an authorized client rollout.
