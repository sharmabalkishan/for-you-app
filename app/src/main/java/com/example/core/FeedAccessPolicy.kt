package com.example.core

import com.example.data.model.FriendRequest
import com.example.data.model.Friendship
import com.example.data.model.pairDocId

/** Match the server's canonical accepted-pair policy; never treat a pending or forged edge as authorization. */
object FeedAccessPolicy {
    fun verifiedFriends(uid: String, edges: List<Friendship>, requests: List<FriendRequest>, blocked: Set<String>): Set<String> {
        val accepted = requests.filter { it.status == "accepted" && it.participantUids.size == 2 && uid in it.participantUids }
            .associateBy { it.id }
        return edges.mapNotNull { edge ->
            if (edge.participantUids.size != 2 || uid !in edge.participantUids) return@mapNotNull null
            val other = edge.participantUids.firstOrNull { it != uid } ?: return@mapNotNull null
            if (other in blocked || !PostLinks.validId(other)) return@mapNotNull null
            val pair = pairDocId(uid, other)
            val request = accepted["req_$pair"]
            other.takeIf { edge.id == pair && request?.participantUids?.toSet() == setOf(uid,other) }
        }.toSet()
    }
}
