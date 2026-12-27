# V27 owner-only physical-device test build

Source: 6aafa210d33b9bdf3b0785425399421effad1d98. Version code 27; version name 1.4.7-test. Original package com.aistudio.foryou.app and approved permanent Android signing certificate unchanged. Test APK is encrypted for private delivery; no public APK release, source merge, hosting upload, cloud configuration, new signing key, new users, or Firebase change in this build.

Production backend has independently verified 6/6 reviewed composite indexes READY and V27 rules fingerprint bec14adefdc25e2c59ee0169e5dc0b70331808f79c646c6109dd878a062014ec (GitHub Actions 52099154716 and 52099411023). Private media relay is deployed; authenticated physical-device uploads still need QA.

## Acceptance checks
- Install over the existing app without uninstall or clearing data. If the signature/version is rejected, stop.
- Home refresh, media cards, double-tap like, pinching photos, avatar/story versus name/profile routing.
- Follow/unfollow, zero followers/following, list updates, requests and error behavior.
- Create photo: camera/gallery, crop, rotate, tone, brightness, contrast, saturation; story capture and editing controls, video/carousel and upload error handling.
- Profile header/settings placement and dedicated map destination (location sharing remains off).
- Share/save/comments, notifications and normal chat with consenting test accounts.
- Two phones: voice-only bidirectional audio, accept/ringtone stop, timer, mute/end; not marked fixed until device proof.
- No claim of complete feature parity; this is a verified build for the next real-device test.
