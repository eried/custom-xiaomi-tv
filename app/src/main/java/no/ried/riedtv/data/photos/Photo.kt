package no.ried.riedtv.data.photos

import kotlinx.serialization.Serializable

@Serializable
data class Photo(val uri: String, val credit: String)

enum class BgSource { COMMONS, FOLDER }
