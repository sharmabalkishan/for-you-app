package com.example.data.model

/** Keep the deployed photo/mediaUrls schema, including legacy multi-photo posts. */
object PostMediaPolicy {
    const val MAX_ITEMS = 3
    const val MAX_URL_LENGTH = 350_000
    private val httpsUrl = Regex("https://[^\\s/]+[^\\s]*")
    private val imageData = Regex("data:image/(jpeg|png|webp);base64,[A-Za-z0-9+/=]+")

    fun hasValidMedia(type: String, urls: List<String>): Boolean {
        if (urls.isEmpty() || urls.size > MAX_ITEMS) return false
        if (type !in setOf("photo", "video")) return false
        if (type == "video" && urls.size != 1) return false
        return urls.all { url ->
            url.length <= MAX_URL_LENGTH &&
                (httpsUrl.matches(url) || (type == "photo" && imageData.matches(url)))
        }
    }

    // Text belongs to the existing separate Shayari experience, never the Home feed.
    fun canPublish(postType: String, caption: String, type: String, urls: List<String>): Boolean =
        hasValidMedia(type, urls) ||
            (postType == "shayari" && caption.isNotBlank() && type == "text" && urls.isEmpty())
}
