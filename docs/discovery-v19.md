# For You discovery and clip browsing (V19)

- Explore: two-column public media tiles (real post links, existing video thumbnail pipeline); search public captions, authors, categories, audio titles and Unicode hashtags. Topics list unique hashtags and post totals. People/handle search opens profiles and reuses the private-account-aware Follow / Requested / Following button. Exact friend-code lookup remains, with existing Friends/Requests entry points.
- Discovery uses existing shared Firestore feed, directory, hidden posts, blocks and follow state. A known non-private profile and valid public media are required for recommendation. Private/friends-only posts, own posts, hidden, blocked and malformed records are excluded from discovery. Direct post access retains the existing server rules. This is not a change to server audience authorization.
- Clips: For You (public discovery), Following (followed authors and already-authorized media only), Recent (legacy accessible chronological pool). No follow grants access to friend-only or private content. Only the primary onscreen clip plays after scrolling settles. Existing feed actions and story-first avatar route are preserved.
- Ranking: local bounded recency/engagement and follow preference; interleave authors; retain positions across counter updates, append new eligible media, remove deleted or excluded IDs; refresh re-ranks. The ranked candidate pool is the newest 500 matched posts, not a global search index or ML service. No new tracking, paid API, deployment or Firebase rules changes.
- Refresh reuses existing StateFlows, force-reads relevant data on explicit pull-to-refresh, and does not call daily bot posting. Existing Home refresh behavior is unchanged.
- People search is over existing loaded directory, not server full-text search. Public Firestore queries and server access model are unchanged. The client hides known blocked and private authors in discovery but does not add server-level deny rules for public posts.

## QA
1. Explore opens a real photo/video post; back returns to discovery. Search by username, caption, hashtag, Hindi; topic selection filters exact hashtag. Test no results and retry.
2. Follow/cancel/unfollow public and private profiles from people list; exact friend code opens correct profile; existing Friends/Requests accessible.
3. Verify private/friend-only, blocked, hidden, text-only and unknown-profile records are not recommended; remove an item while displayed and verify list update.
4. Swipe vertically in Clips, confirm only one video plays, no playback during fling/background; test mode switching, empty Following, tap avatar/name, likes/comments/save/share.
5. Verify Recent still contains authorized friend-only clips and own clips; Following never grants extra access. Pull-to-refresh with and without connectivity.
6. Test actual Android UI on device; source checks do not prove real video playback or visual behavior.
