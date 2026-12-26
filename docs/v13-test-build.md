# V13 signed test build only

Staged integration of tested feature commit 8007d71fdd5ec0619409331e29cf5e601617d6a5 with main 3049fc0ec524926b1c986f699d85c974adffff1d (workflow-only updates). Preserves the stricter native signing and Metered verification from the feature branch; no old source ZIP/debug build. Package com.aistudio.foryou.app, versionCode 13, versionName 1.4.5, permanent certificate SHA-256 84c1f15953e00a3bb785bfdd0b9454664820f309ff4ef89024b83de16be66e84.

Private test artifact only. No release, main merge, Firebase deploy, billing change, key rotation, or bot operation. New Firestore rules/indexes are staged; old production rules may reject new profile/analytics/counter fields until separately coordinated. Test existing app update install **without uninstalling**, account data continuity, feed, story, profile, chat, and two-way voice. Mark device validation pending until actual test. Review legacy installed-client compatibility and deploy plan before publishing.
