package com.example.core

import com.example.data.model.DirectoryEntry
import com.example.data.model.Post

sealed interface DiscoveryRead<out T> {
    data object Loading : DiscoveryRead<Nothing>
    data object Failed : DiscoveryRead<Nothing>
    data class Confirmed<T>(val value: T) : DiscoveryRead<T>
}

data class DiscoveryCatalog(
    val directory: List<DirectoryEntry>,
    val publicPosts: List<Post>,
    val blocked: Set<String>,
    val hidden: Set<String>
)

object DiscoveryReadPolicy {
    const val READ_TIMEOUT_MS = 12_000L

    // Neither cached data nor a locally pending block/hide can establish a current result.
    fun <T> snapshot(fromCache: Boolean, pending: Boolean, decode: () -> T): DiscoveryRead<T> =
        if (fromCache || pending) DiscoveryRead.Loading else DiscoveryRead.Confirmed(decode())

    fun catalog(
        directory: DiscoveryRead<List<DirectoryEntry>>,
        publicPosts: DiscoveryRead<List<Post>>,
        blocked: DiscoveryRead<Set<String>>,
        hidden: DiscoveryRead<Set<String>>
    ): DiscoveryRead<DiscoveryCatalog> {
        if (listOf(directory, publicPosts, blocked, hidden).any { it is DiscoveryRead.Failed })
            return DiscoveryRead.Failed
        if (directory is DiscoveryRead.Confirmed && publicPosts is DiscoveryRead.Confirmed &&
            blocked is DiscoveryRead.Confirmed && hidden is DiscoveryRead.Confirmed)
            return DiscoveryRead.Confirmed(DiscoveryCatalog(directory.value, publicPosts.value, blocked.value, hidden.value))
        return DiscoveryRead.Loading
    }

    /** A missing or ambiguous author record is not proof that an account is public. */
    fun publicMedia(catalog: DiscoveryCatalog, viewer: String): List<Post> {
        val publicAuthors = catalog.directory.groupBy { it.userId }
            .filterValues { entries -> entries.size == 1 && !entries.single().privateProfile }
            .keys
        return catalog.publicPosts.filter {
            it.authorId in publicAuthors &&
                DiscoveryPolicy.discoverable(it, viewer, emptySet(), catalog.hidden, catalog.blocked, emptySet())
        }.distinctBy { it.id }
    }
}
