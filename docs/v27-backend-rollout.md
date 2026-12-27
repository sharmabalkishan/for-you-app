# V27 authorized backend rollout
- Original locked Firebase project and prior rule SHA retained; only exact audited candidate accepted.
- No billing enablement. Billing API must explicitly report disabled before any production mutation.
- Six reviewed indexes created additively; existing indexes never removed. Wait for all READY before changing rules.
- All 58 emulator tests must pass (including legacy auth/chat/voice authorization). Compile candidate ruleset server-side and compare its hash; recheck live release immediately prior to activation.
- Original immutable ruleset remains available. If current release differs from audited base, stop instead of overwriting. If activation status uncertain, read it before retrying.
- No production users, posts, chats, bot schedules, hosting, Cloud Functions, APK or signing changes. Supabase relay is a separate additive rollout, not part of this Firebase workflow.
