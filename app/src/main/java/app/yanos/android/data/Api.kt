package app.yanos.android.data

import android.net.Uri
import app.yanos.android.BuildConfig
import app.yanos.android.Config
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * The YanOS API (the Cloudflare Worker in yanos-next, worker/src/api.js). Every call carries the Firebase ID token.
 * Errors come back as {"error": "<code>"}; [ApiError.code] is that code, or "network" when YanOS can't be reached.
 */
class Api(private val auth: Auth) {
    val http: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .addInterceptor { chain -> chain.proceed(chain.request().newBuilder().header("user-agent", USER_AGENT).build()) }
        .build()
    /** Uploads go on as long as the bytes keep flowing: Telegram takes a while with a 50 MB file. */
    private val slow = http.newBuilder().readTimeout(3, TimeUnit.MINUTES).writeTimeout(3, TimeUnit.MINUTES).build()

    // ---- account

    suspend fun me(): Me = Me.from(call("GET", "me"))

    suspend fun setLanguage(lang: String?) {
        call("PATCH", "me", JSONObject().put("lang", lang ?: JSONObject.NULL).toString())
    }

    /** A t.me link that opens the bot with a one-time code; the person confirms it in Telegram. */
    suspend fun telegramLink(): String = call("POST", "tg/link").getString("url")

    suspend fun unlinkTelegram() { call("DELETE", "tg/link") }

    // ---- music and Drive

    suspend fun music(): List<DriveFile> = DriveFile.list(call("GET", "music").optJSONArray("tracks"))

    suspend fun drive(folder: String, query: String = ""): DriveListing {
        val q = if (query.isBlank()) "" else "&q=" + Uri.encode(query.trim())
        return DriveListing.from(call("GET", "drive?folder=" + Uri.encode(folder) + q))
    }

    /** A signed link to the file's bytes (or its preview). It works without the token for at least six hours. */
    suspend fun fileUrl(id: String, thumb: Boolean = false): FileUrl {
        val j = call("GET", "drive/$id/url" + if (thumb) "?thumb=1" else "")
        return FileUrl(j.getString("url"), j.optBoolean("big"))
    }

    suspend fun newFolder(parent: String, name: String) {
        call("POST", "drive/folder", JSONObject().put("folder", parent).put("name", name).toString())
    }

    suspend fun moveFolder(from: String, to: String) {
        call("PATCH", "drive/folder", JSONObject().put("from", from).put("to", to).toString())
    }

    suspend fun deleteFolder(folder: String) { call("DELETE", "drive/folder?folder=" + Uri.encode(folder)) }

    suspend fun changeFile(id: String, name: String? = null, folder: String? = null) {
        val b = JSONObject()
        if (name != null) b.put("name", name)
        if (folder != null) b.put("folder", folder)
        call("PATCH", "drive/$id", b.toString())
    }

    suspend fun deleteFile(id: String) { call("DELETE", "drive/$id") }

    /** The bot puts the file into the person's Telegram chat (also files over 20 MB). */
    suspend fun sendToTelegram(id: String) { call("POST", "drive/$id/send") }

    /**
     * Streams one file to Telegram through the API: [body] must know its length (Telegram takes up to 50 MB).
     * [cover] (a JPEG of at most 320 px and 200 KB, see [Thumbs]) becomes the song's preview in Telegram and YanOS.
     */
    suspend fun upload(music: Boolean, folder: String, name: String, mime: String, body: RequestBody, cover: ByteArray? = null): DriveFile {
        val path = (if (music) "music" else "drive") + "/upload?folder=" + Uri.encode(if (music) "" else folder)
        return DriveFile.from(call("POST", path, raw = withCover(body, cover), headers = fileHeaders(name, mime, cover), client = slow).getJSONObject("file"))
    }

    /** New bytes for a file that stays where it is: the same id, folder and date (a song whose tags were edited). */
    suspend fun replace(id: String, name: String, mime: String, body: RequestBody, cover: ByteArray? = null): DriveFile =
        DriveFile.from(call("PUT", "drive/$id/content", raw = withCover(body, cover), headers = fileHeaders(name, mime, cover), client = slow).getJSONObject("file"))

    private fun fileHeaders(name: String, mime: String, cover: ByteArray?) = buildMap {
        put("x-file-name", Uri.encode(name))
        put("x-file-type", mime)
        if (cover != null) put("x-thumb-size", cover.size.toString())
    }

    /** The cover goes first in the body, then the file: the API cuts it off by x-thumb-size. */
    private fun withCover(body: RequestBody, cover: ByteArray?): RequestBody = if (cover == null) body else object : RequestBody() {
        override fun contentType() = body.contentType()
        override fun contentLength() = cover.size + body.contentLength()
        override fun writeTo(sink: okio.BufferedSink) {
            sink.write(cover)
            body.writeTo(sink)
        }
    }

    // ---- the App Store

    suspend fun apps(): Catalog {
        val j = call("GET", "apps")
        val list = j.optJSONArray("apps") ?: JSONArray()
        val apps = List(list.length()) { AppInfo.from(list.getJSONObject(it)) }
        val col = j.optJSONArray("collection")?.let { a -> List(a.length()) { a.getString(it) } } ?: apps.filter { it.saved }.map { it.slug }
        return Catalog(apps, col.filter { s -> apps.any { it.slug == s } })
    }

    suspend fun setInCollection(slug: String, on: Boolean) { call(if (on) "PUT" else "DELETE", "apps/$slug/collection") }

    /** YanOS.storage for one app and one person: any JSON value, returned as it was kept. */
    suspend fun appData(slug: String, key: String): Any? = call("GET", "apps/$slug/data/" + Uri.encode(key)).opt("value")

    suspend fun setAppData(slug: String, key: String, json: String) { call("PUT", "apps/$slug/data/" + Uri.encode(key), json) }

    suspend fun deleteApp(slug: String) { call("DELETE", "apps/$slug") }

    /** One body: [4 bytes: header length][header JSON][the files one after another] (see uploadApp in api.js). */
    suspend fun publishApp(bundle: ByteArray): AppInfo =
        AppInfo.from(call("POST", "apps", raw = bundle.toRequestBody(OCTET), client = slow).getJSONObject("app"))

    // ---- admin+

    suspend fun adminUsers(): List<AdminUser> {
        val a = call("GET", "admin/users").optJSONArray("users") ?: JSONArray()
        return List(a.length()) { AdminUser.from(a.getJSONObject(it)) }
    }

    suspend fun setBanned(uid: String, banned: Boolean, reason: String?) {
        call("PATCH", "admin/users/" + Uri.encode(uid), JSONObject().put("banned", banned).put("reason", reason ?: "").toString())
    }

    suspend fun adminApps(): List<AppInfo> {
        val a = call("GET", "admin/apps").optJSONArray("apps") ?: JSONArray()
        return List(a.length()) { AppInfo.from(a.getJSONObject(it)) }
    }

    suspend fun changeApp(slug: String, hidden: Boolean? = null, featured: Boolean? = null) {
        val b = JSONObject()
        if (hidden != null) b.put("hidden", hidden)
        if (featured != null) b.put("featured", featured)
        call("PATCH", "admin/apps/$slug", b.toString())
    }

    // ---- the wire

    private suspend fun call(
        method: String,
        path: String,
        json: String? = null,
        raw: RequestBody? = null,
        headers: Map<String, String> = emptyMap(),
        client: OkHttpClient = http,
    ): JSONObject = withContext(Dispatchers.IO) {
        val body = raw ?: json?.toRequestBody(JSON)
        var result = send(client, method, path, body, headers, auth.token())
        if (result.first == 401 && auth.user.value != null && raw == null) {
            result = send(client, method, path, body, headers, auth.token(forceRefresh = true))
        }
        val (status, j) = result
        if (status !in 200..299) throw ApiError(j.optString("error").ifBlank { if (status == 413) "too_big" else "failed" }, status)
        j
    }

    private fun send(client: OkHttpClient, method: String, path: String, body: RequestBody?, headers: Map<String, String>, token: String?): Pair<Int, JSONObject> {
        val b = Request.Builder().url("${Config.API}/v1/$path")
        if (token != null) b.header("authorization", "Bearer $token")
        for ((k, v) in headers) b.header(k, v)
        b.method(method, body ?: if (method == "GET" || method == "DELETE") null else ByteArray(0).toRequestBody(null))
        try {
            client.newCall(b.build()).execute().use { r ->
                val text = r.body?.string().orEmpty()
                return r.code to (runCatching { JSONObject(text) }.getOrNull() ?: JSONObject())
            }
        } catch (e: IOException) {
            throw ApiError("network", 0)
        }
    }

    companion object {
        val USER_AGENT = "YanOS-Android/${BuildConfig.VERSION_NAME}"
        private val JSON = "application/json; charset=utf-8".toMediaType()
        private val OCTET = "application/octet-stream".toMediaType()
    }
}

class ApiError(val code: String, val status: Int) : Exception(code)

data class FileUrl(val url: String, val big: Boolean)

data class Me(
    val uid: String,
    val name: String?,
    val email: String?,
    val photo: String?,
    val telegram: String?,
    val linked: Boolean,
    val banned: Boolean,
    val admin: Boolean,
    val lang: String?,
) {
    val firstName: String? get() = name?.trim()?.split(" ")?.firstOrNull()?.ifBlank { null }

    /** The same shape as GET /v1/me, so [from] reads it back. */
    fun toJson(): JSONObject = JSONObject()
        .put("uid", uid).put("name", name ?: JSONObject.NULL).put("email", email ?: JSONObject.NULL)
        .put("photo", photo ?: JSONObject.NULL).put("tg", if (linked) JSONObject().put("name", telegram ?: JSONObject.NULL) else JSONObject.NULL)
        .put("banned", banned).put("admin", admin).put("lang", lang ?: JSONObject.NULL)

    companion object {
        fun from(j: JSONObject): Me {
            val tg = j.optJSONObject("tg")
            return Me(
                j.getString("uid"), j.str("name"), j.str("email"), j.str("photo"), tg?.str("name"), tg != null,
                j.optBoolean("banned"), j.optBoolean("admin"), j.str("lang"),
            )
        }
    }
}

/** A file in Drive (and a song in Music: the same thing, with kind "music"). */
data class DriveFile(
    val id: String,
    val kind: String,
    val name: String,
    val size: Long,
    val mime: String,
    val folder: String,
    val created: Long,
    /** A signed link to the preview, valid for hours (the API signs the first few hundred). */
    val thumb: String?,
    /** Imported files over 20 MB are kept in pieces, and those open fine. */
    val split: Boolean,
    val title: String,
    val artist: String?,
    /** Seconds, 0 when Telegram did not say. */
    val duration: Long,
) {
    /** Telegram hands bots files up to 20 MB, so a bigger file can only be opened in Telegram itself. */
    val openable get() = split || size <= 20L * 1024 * 1024
    val isAudio get() = kind == "music" || mime.startsWith("audio/")
    val isImage get() = mime.startsWith("image/")
    val isVideo get() = mime.startsWith("video/")
    val isMp3 get() = mime == "audio/mpeg" || mime == "audio/mp3" || name.endsWith(".mp3", ignoreCase = true)

    /** The same shape as the API's file view, so [from] reads it back (the music library kept for offline). */
    fun toJson(): JSONObject = JSONObject()
        .put("id", id).put("kind", kind).put("name", name).put("size", size).put("mime", mime).put("folder", folder)
        .put("created", created).put("thumb", thumb ?: JSONObject.NULL).put("split", split)
        .put("meta", JSONObject().put("title", title).put("performer", artist ?: JSONObject.NULL).put("duration", duration))

    companion object {
        fun from(j: JSONObject): DriveFile {
            val meta = j.optJSONObject("meta") ?: JSONObject()
            val name = j.str("name") ?: "file"
            return DriveFile(
                id = j.getString("id"),
                kind = j.str("kind") ?: "drive",
                name = name,
                size = j.optLong("size"),
                mime = j.str("mime") ?: "application/octet-stream",
                folder = j.str("folder") ?: "",
                created = j.optLong("created"),
                thumb = j.str("thumb"),
                split = j.optBoolean("split"),
                title = meta.str("title") ?: name.replace(Regex("\\.[A-Za-z0-9]{2,4}$"), ""),
                artist = meta.str("performer"),
                duration = meta.optLong("duration"),
            )
        }

        fun list(a: JSONArray?): List<DriveFile> = if (a == null) emptyList() else List(a.length()) { from(a.getJSONObject(it)) }
    }
}

data class Folder(val name: String, val count: Int)

data class DriveListing(val folder: String, val folders: List<Folder>, val files: List<DriveFile>, val count: Int, val bytes: Long) {
    companion object {
        fun from(j: JSONObject): DriveListing {
            val f = j.optJSONArray("folders") ?: JSONArray()
            val u = j.optJSONObject("usage") ?: JSONObject()
            return DriveListing(
                j.str("folder") ?: "",
                List(f.length()) { f.getJSONObject(it).let { o -> Folder(o.getString("name"), o.optInt("n")) } },
                DriveFile.list(j.optJSONArray("files")),
                u.optInt("n"), u.optLong("size"),
            )
        }
    }
}

data class Credits(val by: String?, val license: String?, val source: String?)

/** An app in the App Store (appView in api.js). Names and descriptions come by language. */
data class AppInfo(
    val slug: String,
    val name: Map<String, String>,
    val descr: Map<String, String>,
    val icon: String?,
    val color: String,
    val category: String,
    /** Where its files are served, ending with "/". */
    val url: String,
    val needs: String?,
    val credits: Credits?,
    val size: Long,
    val created: Long,
    val updated: Long,
    val mine: Boolean,
    val private: Boolean,
    val hidden: Boolean,
    val featured: Boolean,
    val shots: List<String>,
    val appVersion: String?,
    val saved: Boolean,
    /** admin+ only: who uploaded it. */
    val by: String? = null,
) {
    /** An emoji, or null when the icon is a picture ([iconUrl]). */
    val emoji get() = icon?.takeUnless { PICTURE.containsMatchIn(it) }?.ifBlank { null }
    val iconUrl get() = icon?.takeIf { PICTURE.containsMatchIn(it) }?.let { url + it }

    companion object {
        private val PICTURE = Regex("\\.(png|svg|webp|jpe?g)$", RegexOption.IGNORE_CASE)

        fun from(j: JSONObject): AppInfo {
            val c = j.optJSONObject("credits")
            val shots = j.optJSONArray("shots")
            return AppInfo(
                slug = j.getString("slug"),
                name = j.optJSONObject("name").toMap(),
                descr = j.optJSONObject("descr").toMap(),
                icon = j.str("icon"),
                color = j.str("color") ?: "blue",
                category = j.str("category") ?: "apps",
                url = j.getString("url"),
                needs = j.str("needs"),
                credits = c?.let { Credits(it.str("by"), it.str("license"), it.str("source")) },
                size = j.optLong("size"),
                created = j.optLong("created"),
                updated = j.optLong("updated"),
                mine = j.optBoolean("mine"),
                private = j.optBoolean("private"),
                hidden = j.optBoolean("hidden"),
                featured = j.optBoolean("featured"),
                shots = if (shots == null) emptyList() else List(shots.length()) { shots.getString(it) },
                appVersion = j.str("appVersion"),
                saved = j.optBoolean("saved"),
                by = j.str("by"),
            )
        }
    }
}

data class Catalog(val apps: List<AppInfo>, val collection: List<String>)

data class AdminUser(
    val uid: String, val email: String?, val name: String?, val photo: String?, val telegram: Boolean,
    val seen: Long, val banned: Boolean, val files: Int, val apps: Int,
) {
    companion object {
        fun from(j: JSONObject) = AdminUser(
            j.getString("uid"), j.str("email"), j.str("name"), j.str("photo"), j.optBoolean("tg"),
            j.optLong("seen"), j.optBoolean("banned"), j.optInt("files"), j.optInt("apps"),
        )
    }
}

/** A string field, or null when it is missing, JSON null or blank (optString would turn null into "null"). */
internal fun JSONObject.str(key: String): String? = if (isNull(key)) null else optString(key).ifBlank { null }

private fun JSONObject?.toMap(): Map<String, String> {
    if (this == null) return emptyMap()
    val m = LinkedHashMap<String, String>()
    for (k in keys()) str(k)?.let { m[k] = it }
    return m
}
