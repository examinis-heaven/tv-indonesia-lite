package id.tvku.app

data class Channel(
    val number: Int,
    val name: String,
    val url: String,
    val referer: String = "",
    val userAgent: String = ""
)
