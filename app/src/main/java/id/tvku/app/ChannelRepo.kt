package id.tvku.app

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

object ChannelRepo {
    private const val CACHE_FILE = "channels.json"

    fun loadLocal(context: Context): List<Channel> {
        val cache = File(context.filesDir, CACHE_FILE)
        val raw = if (cache.exists() && cache.length() > 10) {
            cache.readText(Charsets.UTF_8)
        } else {
            context.assets.open(CACHE_FILE).bufferedReader(Charsets.UTF_8).use { it.readText() }
        }
        return parse(raw)
    }

    suspend fun fetchFromGitHub(context: Context): List<Channel>? = withContext(Dispatchers.IO) {
        var conn: HttpURLConnection? = null
        try {
            val url = URL(BuildConfig.CHANNELS_URL)
            conn = (url.openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = true
                connectTimeout = 8000
                readTimeout = 8000
                setRequestProperty("User-Agent", "TVKu/1.0")
            }
            if (conn.responseCode !in 200..299) return@withContext null
            val body = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            val parsed = parse(body)
            if (parsed.isEmpty()) return@withContext null
            File(context.filesDir, CACHE_FILE).writeText(body, Charsets.UTF_8)
            parsed
        } catch (_: Exception) {
            null
        } finally {
            conn?.disconnect()
        }
    }

    private fun parse(jsonText: String): List<Channel> {
        return try {
            val root = JSONObject(jsonText)
            val arr = root.getJSONArray("channels")
            val list = ArrayList<Channel>(arr.length())
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val url = o.optString("url", "").trim()
                if (url.isEmpty()) continue
                list.add(
                    Channel(
                        number = o.optInt("number", i + 1),
                        name = o.optString("name", "Channel ${i + 1}").trim(),
                        url = url,
                        referer = o.optString("referer", "").trim(),
                        userAgent = o.optString("userAgent", "").trim()
                    )
                )
            }
            list.sortedBy { it.number }
        } catch (_: Exception) {
            emptyList()
        }
    }
}
