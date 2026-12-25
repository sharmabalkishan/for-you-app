# Jordan and Sanvi — schedule only
Based on signed V10 (`8317168391847d5729262c7f4777fc6785feb357`). No new APK required: existing Feed renders `photo`/`video` posts and the existing AI chat reads `users/{uid}/aiChats/{botId}/messages`. Bot personalities, AI replies, comments, profiles, voice/calling, Feed/Story/DM UI, signing, and Firebase rules remain unchanged. The old text-only auto-post task stays disabled.

## India Standard Time (Asia/Kolkata)
| Job | Time |
|---|---|
| Photo or <=15-second clip + 2–4-line original shayari — Sanvi | Every hour |
| Photo or <=15-second clip + 2–4-line original shayari — Jordan | Every hour |
| Good Morning (each existing opted-in AI chat) | 09:00 |
| Good Afternoon (each existing opted-in AI chat) | 13:00 |
| Good Night (each existing opted-in AI chat) | 22:30 |

Scheduled GitHub Actions only run from the repository default branch. Cron triggers have possible GitHub delay/skipped runs; time windows intentionally do not send stale greetings after an hour. At most one post per bot per IST hour, one greeting per bot per recipient per date/slot. Empty or invalid media pool skips publication and fails loudly instead of posting text-only or scraping. Night-only invocation never posts extra feed media.

## Activation gate (not performed in this change)
1. Confirm the existing Firebase project is `for-you-f6027`, and use the existing authorized `FIREBASE_SERVICE_ACCOUNT` GitHub secret. Do not place credentials in files or logs. A trusted administrator must confirm the two existing dedicated Auth accounts, matching `users/{uid}.userId`, `isBot: true`, name Sanvi or Jordan, and nonempty username; no ordinary human UID can be repurposed. Configure repository variables `SANVI_BOT_UID`, `JORDAN_BOT_UID`, `BOT_ALLOWED_MEDIA_HOSTS` (comma-separated exact HTTPS hosts).
2. Preload manually reviewed docs in `botMediaQueue`. Example **schema** (illustrative only, no live asset URL or approval): `botId: "sanvi" | "jordan"`, `state: "ready"`, `approved: true`, `rightsConfirmed: true`, `rightsReference: "<actual licence or owner approval>"`, `mediaType: "photo" | "video"`, `mediaUrl: "<verified HTTPS asset>"`, `caption: "<2–4 lines of original shayari>"`, `reuseAllowed: true` only if repeat display is authorised. For videos include verified `durationSec <= 15` and `thumbnailUrl`. Use media you own or have permission to distribute; never scrape movie/music clips. Reusable media rotate by least-recently-used bucket; single-use items become used atomically.
3. For greetings, configure `BOT_GREETING_UIDS` with existing recipients who explicitly opted in (max 50). The runner additionally requires a completed profile, scheduled greetings enabled, not muted, notifications not disabled, and an existing user-started chat with each companion. No unsolicited messages to all accounts and no new chat creation. Existing chat messages show as the AI's model role; no AI generation/API calls for greetings and no new push-notification behavior.
4. Run manual dry-run with Apply false. Inspect aggregate logs and queue availability. Enable only `BOT_POSTING_ENABLED=true` / `BOT_GREETING_ENABLED=true` after verified configuration and opt-in. Default is off. Merge into the actual default branch only after review. GitHub private repository included minutes/storage are limited; set spending limit/budget to zero and confirm remaining allowance before enabling. Firebase Spark quotas still apply; 48 posts/day plus queue/lock writes and 6 messages/day per eligible recipient. No Cloud Scheduler/Blaze billing or paid generation is required; ongoing exact zero-cost uptime is not guaranteed by GitHub/Firebase free quotas. 
5. Test one eligible recipient first, then opt-in expansion. Inspect both posts and AI chat history; retry the same hour/slot to verify dedupe. Ensure old account/data and existing bot functions remain unchanged.
