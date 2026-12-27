# V26 owner-only physical-device test build

Parent: d4c73d72c0cbdf6719125ba42055741af4a8989e (V25 all three source checks green). Package and permanent signing cert unchanged. Version code 26, version name 1.4.6-test. No additional feature changes, release, main merge, deployment, data migration, bot changes, or paid services. The existing approved signing secret is verified before assembly; no alternate Android signing key. The temporary public delivery certificate is for encrypting only the test artifact in the public repo, and is not used to sign the app.

## Test order
1. Install update over the existing app without uninstalling/clearing data. If Android rejects the update, stop; never remove the current installation to bypass it. Check signed-in account, existing conversations and profile.
2. Feed: open, tap Home to refresh, display media and captions; avatar opens active story first; name opens profile. Check scrolling, cards and playback.
3. Stories: view existing stories, tap/hold/back/swipe controls; camera permission, gallery, local edit and cancel.
4. Profile: full-page routes, tabs, followers/following/search; existing chat opens. No real-user unsolicited messages.
5. **Backend dependency:** V14–V25 Firestore rules/index changes and relay code remain staged, not deployed by this test build. A new write, carousel slot, story tools, or link may fail against existing production. Limit initial checks to existing read flows, local camera/editor preview, and normal chat with a consenting test account. Do not retry repeatedly or treat permission errors as fixed; coordinate backward-compatible server rollout separately before full write tests.
6. Two-phone voice: outgoing/incoming UI, accept/ringtone stop and duration, both directions of audio on Wi-Fi/mobile data, mute and end. Only voice. Real-device result remains unverified until both phones are tested.
