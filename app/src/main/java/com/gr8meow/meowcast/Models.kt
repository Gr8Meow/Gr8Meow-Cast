package com.gr8meow.meowcast

import android.net.Uri

enum class Kind { VIDEO, AUDIO, IMAGE }

data class MediaEntry(
    val id: Int,
    val uri: Uri,
    val name: String,
    val mime: String,
    val size: Long,
    val kind: Kind
)

data class CastDevice(
    val name: String,
    val location: String,
    val usn: String,
    val avControl: String,
    val avService: String,
    val rcControl: String?,
    val rcService: String?
) {
    val host: String
        get() = try { java.net.URL(location).host } catch (e: Exception) { location }
}
