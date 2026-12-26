package com.example.core

import com.example.data.model.Post

/** Same content eligibility at Feed, Explore, direct links, Profile and DM boundaries. */
object PostAccessPolicy {
    fun validMediaRecord(post: Post): Boolean =
        PostLinks.validId(post.id) && PostLinks.validId(post.authorId) &&
            post.audience in setOf("public", "friends", "private") &&
            FeedMediaPolicy.hasSupportedMedia(post.mediaType, post.mediaUrls)

    /** Friends must be verified accepted pairs, never just an unverified edge. */
    fun accessible(post: Post, viewer: String, verifiedFriends: Set<String>, blocked: Set<String>): Boolean =
        validMediaRecord(post) && post.authorId !in blocked &&
            (post.authorId == viewer || post.audience == "public" ||
                (post.audience == "friends" && post.authorId in verifiedFriends))

    fun visible(post: Post, viewer: String, verifiedFriends: Set<String>, hidden: Set<String>, blocked: Set<String>): Boolean =
        post.id !in hidden && accessible(post, viewer, verifiedFriends, blocked)

    // Hidden means "not interested" in feed, not revocation of an explicit saved/shared/direct link.
    fun sharedPreview(post: Post, viewer: String, verifiedFriends: Set<String>, blocked: Set<String>): Boolean =
        post.audience != "private" && accessible(post, viewer, verifiedFriends, blocked)
}
