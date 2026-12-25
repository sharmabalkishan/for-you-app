# For You Stories — implementation audit

Base: Version 7, commit a9d4deb24786e3344f84d13b74d91712c56518fe. Feature branch: feat/instagram-stories-full. Original Android application ID, Firebase project, signing key, voice call flow, feeds and chat history remain unchanged.

## Existing architecture
- Firebase Auth accounts: `users/{uid}` private; discovery in `directory/{uid}`.
- Mutual relationships: `friendships/{sortedUidPair}` with `participantUids`. Map "Followers" UI to accepted friends (no unilateral follow relationship currently exists).
- Chat: `chats/{chatId}/messages/{messageId}` uses `participantUids`, not `participants`; normal messages, calls, rich shared posts already exist.
- Old `stories/{id}` are Firestore data-URI photos, `expiresAtMillis`, client-side visibility. Preserve old clients/readers and do not widen their access.
- New `storiesV2/{id}` isolate strict audience/privacy rules and media metadata. Public/friends/close friends use scoped listeners; no bearer media URL or private story preview is persisted in chat.
- Firebase Storage requires Blaze billing. Use existing Supabase free project private bucket, Firebase ID-token authenticated Edge relay; never enable billing. Server authorizes each download against Firestore; URLs short-lived. Bounded media runtime, quotas apply.
- Firebase hosting already has post deep links; add story links without changing post links.

## Modular files
Stories V2 model/repository, tray, composer/media processor, private relay, viewer, DM card + share, insights/expiry, rules/indexes, test checklist.
New rules and hosting changes must pass emulator tests before deployment; no production merge or release until device QA. Legacy Stories remain supported during migration.

## Security review follow-up
The previous friendship rule allowed a client to create a relationship without a matching accepted request. New V2 restricted audience access requires both a canonical friendship document and its canonical accepted friend request. Creation of new friendships is restricted to the recipient accepting that request. Old actual clients already use that canonical pair ID. Before deployment, audit prior legitimate legacy pair documents and accepted requests; reconcile any noncanonical records with explicit user approval, never auto-create unaccepted friends. Existing profiles, chats, stories and friendship records are not deleted by this branch.
