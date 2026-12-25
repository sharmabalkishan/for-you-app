# Follow / activity / bot migration — audit and safety gates

## Verified source findings
- Sanvi/Jordan use Firebase AI Logic client calls under users/{uid}/aiChats/{botId}/messages, not bot-owned Firebase Auth DMs. The only observed functions/index.js Firestore chat trigger is push notification delivery, not reply generation.
- Existing AiChat UI launched generation in a screen coroutine; exiting could cancel after user message persisted and before model reply was written. This patch moves generation to the authenticated ViewModel lifetime, adds listener error and retry. It is not an always-on server responder and does not guarantee 2–3 seconds. Production logcat/App Check and device QA required.
- Historical diagnostic run 51804336958 failed at Google Cloud OAuth token generation; succeeding run 51804824976 passed both diagnostics. That historical failure does not prove current runtime root cause. Model identifiers remain unchanged because published Firebase AI Logic documentation identifies them as supported.
- Current AI private history remains owner-only. Do not masquerade as a human or grant client access to another user's DM.

## Hourly media
- Admin-only botRuns/{UTC hour} and botMediaQueue. Dedicated pre-existing Firebase Auth bot UID with users/{uid}.isBot=true provisioned only by trusted admin.
- Queue media must be provided by the owner, licensed/approved for distribution, 0<durationSec<=15, verified HTTPS allowlisted host. No scraping, no downloaded movie/music clips; rights approval is an operator gate, and queue metadata should be verified against actual media before ingestion.
- Transaction atomically creates media-only post using existing native fields, creates lock, marks queue used. Retry and concurrency cannot duplicate per hour; empty queue skips without publishing fake text.
- Scheduled workflow is disabled by default, only runs after it reaches the default branch and BOT_POSTING_ENABLED=true; manual dry run requires BOT_UID, BOT_ALLOWED_MEDIA_HOSTS and existing FIREBASE_SERVICE_ACCOUNT. No billing or production changes. GitHub cron may be delayed/skipped; cannot guarantee exact minute.
- Do not deploy a Cloud Functions schedule on Spark. Real always-on bot DM/comment mentions need an authenticated responder backend; confirm free limits and approval before adding. Do not log chat texts or tokens.

## Follow migration (new requirement supersedes Add Friend presentation)
- Preserve friendRequests/friendships and old chat IDs/data, do not delete relationships. Follow graph must be separate directional edges, private accounts must approve requests, existing friends-only access and DM request semantics should remain until a deliberate tested migration to follower audiences. Existing accepted relationships may be migrated to mutual follow only after audit.
- Activity feed needs deduped typed event IDs, recipient-only reads and authorized actor writes; comment likes and nested replies need one-user document dedupe, transaction counters, parent checks, pagination, notifications.
- This preliminary branch does not yet implement full follow/profile migration, nested replies/comment likes, realtime Activity or server bot DMs. Keep this draft out of production.
