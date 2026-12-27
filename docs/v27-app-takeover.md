# For You native app takeover — V27 stability and functional parity

Base: V26 owner-only test branch `test/for-you-v26-signed`, `ab207dd3237722621846629fe237ebf3c56fdf1e`. Its signed build run https://github.com/sharmabalkishan/for-you-app/actions/runs/52046388485 succeeded. The app package and permanent signing identity remain locked. No website changes, no voice call code/testing, no app-data migration, no billing.

## Permission denial evidence

The last successful production social backend deployment was GitHub run https://github.com/sharmabalkishan/for-you-app/actions/runs/51805076156 (Dec 25, V6 commit `a9d4deb24786e3344f84d13b74d91712c56518fe`). That commit's public Firestore rules omit `profileHandles` and `users/{uid}/inboxPreferences`, and old profile allowlists omit new links/category/banners/WhatsApp fields. The V26 source contains rules for all of them, but V26's own QA instructions explicitly confirm the newer Firestore rules/indexes and media relay were not deployed. This is a concrete version mismatch, not proof that Android's gallery permission was denied. The live rules have not been independently downloaded from the Firebase console, and the old CI success cannot prove no out-of-band changes occurred.

### Stability priority
- Profile photo/basic edits: avoid unnecessary claims/optional writes against older rules, never loosen unique-handle checks.
- Inbox refresh: prevent optional preference denial from making valid chat reads look broken, keep message reads separate and surface real permission errors correctly.
- Ordinary post editor: stable edits, correct file output, prevent publication while a local edit is in progress.
- Privacy: sanitize diagnostic logs, without changing account or voice logic.

## Functional reference (not copied UI/assets)

Use the For You brand and its own visual assets. Meta's official feature references include [DM editing and chat themes](https://about.fb.com/news/2024/03/instagram-dm-updates/), [DM pins/translation/scheduling](https://about.fb.com/news/2025/02/new-instagram-dm-features-stay-connected/), [DM location and nicknames](https://about.fb.com/news/2024/11/new-ways-to-connect-through-dms), and [map, reposts, Reels Friends](https://about.fb.com/news/2025/08/new-instagram-features-help-you-connect/). Location must be user-initiated, recipient-scoped, with a clear active indicator, expiry no longer than an hour for live DM sharing, and instant stop; do not send background location by default. A static one-time map pin is not live sharing. No protected music assets or unauthorized music catalog.

## Next release gates
1. Verify exact client source changes and test the staged rules on a local emulator (do not use production data). Inspect [Firebase rules test guidance](https://firebase.google.com/docs/firestore/security/test-rules-emulator).
2. Compare actual production rules before any release, include legacy and new authorization tests and explicit rollback. Do not trigger `deploy-social-v6.yml`: it also deploys Hosting, forbidden by the owner. If backend rollout is needed, separately approve the scope of app-only rules/indices/relay and confirm that websites are unaffected. Do not use permissive test rules in production.
3. Test Android install/launch and UI with isolated accounts/device or emulator. Standard public GitHub Linux runners support hardware acceleration ([GitHub runner reference](https://docs.github.com/en/actions/reference/runners/github-hosted-runners)); no billing or new release signing key. Real voice calling explicitly deferred by owner. Do not claim emulator testing proves real hardware/network behavior. Do not distribute a new APK or change signing until build/hash/cert verification, and app-specific release approval.

## First implementation batch
- Basic photo edit avoids handle claims and unrelated optional fields, including legacy V6; photo picker, bounded preparation, preview/undo/remove, settings search and working blocked-account manager.
- Chat refresh separates optional settings failures from actual inbox access; mark-read now separates the owner's unread reset from optional thread read receipt, protects against newer-message races, and survives navigation. Location is explicitly **one-time approximate** and foreground-only; live sharing/map is pending. Private Hide replaces an erroneous shared-chat deletion path.
- Notes: own tile opens composer; text, audience selection, 24-hour expiry, edit/delete, owner server verification and retry feedback; peer notes only use server-confirmed snapshots. Production V6 does not yet authorize Notes, so deployment and two-user QA are pending.
- Standard post photo edits (rotation/filter/reset) render actual JPEG; publication blocked while edit is in progress. No music catalog or voice edits.
- Local Firestore emulator ran 60/60 checks, including verified last-deployment V6 and staged V26 compatibility. Local pure Kotlin tests ran 12/12 (profile edit patch, photo policy, approximate location). Android compile, full targeted tests and signed offline emulator launch remain CI gates. The CI workflow is exact-branch only, no release/upload or backend/hosting deployment; no new permanent key.
