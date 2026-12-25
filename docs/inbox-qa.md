# For You Inbox — design and QA

Native Compose implementation (not a pixel-for-pixel reproduction of another app). Scope theme to Inbox only; white, near-black/gray text, soft pills, blue unread dot and distinctive For You accent. Keep existing AI chats, direct chat schema, media cards, identity and signing configuration.

Manual QA:
- Search names, usernames and latest preview; check Primary, General, Requests, Unread, Pinned, close friends and media filters.
- Long-press or overflow pin, mark unread, mute, move folder, remove from inbox; verify private preferences and other account's data unchanged.
- Check avatar with live V2 and legacy story, expired story and no-story fallback; row opens chat.
- Publish text/emoji and optional metadata-only track/artist note. Check friend-only read, 24h expiry, remove, private reply. No protected audio copied or played.
- Accept recipient-side message request; decline hides for this account; Block uses existing block flow. Never delete shared chat data from inbox.
- Verify bottom nav, AI chat, logout settings, actual new-message send, read count, push and offline rollback.
- Current limitations: location is deliberately off (no live map service or location opt-in backend yet); no cross-account switcher, direct reel deep link from the row, swipe actions, persisted seen story ring, or per-note sender delivery receipt. Incoming request decline hides until another message rather than rejecting at server. New active chats require a real accepted friendship; messages require parent membership and recipient acceptance. Read timestamps are written only if opted into receipts; users cannot forge the peer timestamp. Audit historical friend documents before deployment. Verify live backend/rules and Android devices before installing.
