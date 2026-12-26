package com.example.core

/** A managed post stores an opaque stable reference, not a public or expiring storage URL. */
object PostVideoReference {
    private const val PREFIX="https://foryou.invalid/post-video/"
    fun id(reference:String):String? = reference.takeIf{it.startsWith(PREFIX)}
        ?.removePrefix(PREFIX)?.takeIf{it.matches(Regex("[A-Za-z0-9_-]{1,128}"))}
    fun of(id:String):String {
        require(id.matches(Regex("[A-Za-z0-9_-]{1,128}")))
        return PREFIX+id
    }
}
