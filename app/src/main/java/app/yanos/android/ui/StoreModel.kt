package app.yanos.android.ui

import android.app.Application
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.yanos.android.R
import app.yanos.android.YanosApp
import app.yanos.android.apps.MiniAppActivity
import app.yanos.android.data.AdminUser
import app.yanos.android.data.AppInfo
import app.yanos.android.data.Catalog
import app.yanos.android.data.ApiError
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.util.zip.ZipInputStream

/** A ZIP picked in Developer, unpacked, with what its yanos.json says; the person checks it before publishing. */
data class Draft(
    val files: List<Pair<String, ByteArray>>,
    val manifest: JSONObject,
    val nameRu: String,
    val nameEn: String,
    val descr: String,
    val slug: String,
    val icon: String,
    val iconFile: String?,
    val color: String,
    val category: String,
) {
    val size get() = files.sumOf { it.second.size.toLong() }
}

/** The App Store, the collection, and what Developer and admin+ do with apps. */
class StoreModel(application: Application) : AndroidViewModel(application) {
    private val y = application as YanosApp

    private val _catalog = MutableStateFlow(y.catalog)
    val catalog: StateFlow<Catalog?> = _catalog.asStateFlow()

    private val _loading = MutableStateFlow(false)
    val loading: StateFlow<Boolean> = _loading.asStateFlow()

    private val _failed = MutableStateFlow(false)
    val failed: StateFlow<Boolean> = _failed.asStateFlow()

    private val _publishing = MutableStateFlow(false)
    val publishing: StateFlow<Boolean> = _publishing.asStateFlow()

    private val _users = MutableStateFlow<List<AdminUser>?>(null)
    val users: StateFlow<List<AdminUser>?> = _users.asStateFlow()

    private val _allApps = MutableStateFlow<List<AppInfo>?>(null)
    val allApps: StateFlow<List<AppInfo>?> = _allApps.asStateFlow()

    init { if (_catalog.value == null) load() }

    fun load() {
        if (_loading.value) return
        viewModelScope.launch {
            _loading.value = true
            try {
                val c = y.api.apps()
                y.catalog = c
                _catalog.value = c
                _failed.value = false
            } catch (e: ApiError) {
                if (_catalog.value == null) _failed.value = true else Notes.fail(e)
            } finally {
                _loading.value = false
            }
        }
    }

    fun inCollection(slug: String) = _catalog.value?.collection?.contains(slug) == true

    /** Get / Remove: the change shows at once, and goes back if the API says no. */
    fun setInCollection(app: AppInfo, on: Boolean) {
        val before = _catalog.value ?: return
        val col = if (on) listOf(app.slug) + before.collection.filter { it != app.slug } else before.collection.filter { it != app.slug }
        put(before.copy(collection = col, apps = before.apps.map { if (it.slug == app.slug) it.copy(saved = on) else it }))
        viewModelScope.launch {
            try {
                y.api.setInCollection(app.slug, on)
                Notes.say(if (on) R.string.col_added else R.string.col_removed)
            } catch (e: ApiError) {
                put(before)
                Notes.fail(e)
            }
        }
    }

    private fun put(c: Catalog) {
        y.catalog = c
        _catalog.value = c
    }

    fun deleteApp(app: AppInfo, then: () -> Unit = {}) {
        viewModelScope.launch {
            try {
                y.api.deleteApp(app.slug)
                Notes.say(R.string.deleted)
                then()
                load()
                if (_allApps.value != null) loadAdminApps()
            } catch (e: ApiError) {
                Notes.fail(e)
            }
        }
    }

    // ---- Developer

    /** Unpacks the ZIP the way the web app does: no folders, no system junk, and one shared top folder taken off. */
    suspend fun readZip(context: Context, uri: Uri): Draft = withContext(Dispatchers.IO) {
        val r = context.contentResolver
        var fileName = "app.zip"
        r.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { if (it.moveToFirst()) it.getString(0)?.let { n -> fileName = n } }
        val junk = Regex("(^|/)(__MACOSX|\\.DS_Store|Thumbs\\.db|\\.git)(/|$)")
        val out = ArrayList<Pair<String, ByteArray>>()
        var total = 0L
        try {
            ZipInputStream(r.openInputStream(uri) ?: throw ApiError("bad_zip", 0)).use { z ->
                while (true) {
                    val e = z.nextEntry ?: break
                    val name = e.name.replace('\\', '/')
                    if (e.isDirectory || junk.containsMatchIn(name)) continue
                    val buf = ByteArrayOutputStream()
                    val chunk = ByteArray(64 * 1024)
                    while (true) {
                        val n = z.read(chunk)
                        if (n < 0) break
                        buf.write(chunk, 0, n)
                        total += n
                        if (total > APP_MAX) throw ApiError("too_big", 413)
                    }
                    out += name to buf.toByteArray()
                }
            }
        } catch (e: ApiError) {
            throw e
        } catch (e: Exception) {
            throw ApiError("bad_zip", 0)
        }
        val roots = out.map { it.first.substringBefore('/') }.toSet()
        val files = if (roots.size == 1 && out.all { '/' in it.first } && out.none { it.first == "index.html" }) {
            val cut = roots.first().length + 1
            out.map { it.first.substring(cut) to it.second }
        } else out
        if (files.none { it.first == "index.html" }) throw ApiError("no_index", 0)

        val man = files.firstOrNull { it.first == "yanos.json" }?.let { runCatching { JSONObject(String(it.second)) }.getOrNull() } ?: JSONObject()
        fun asMap(v: Any?): Map<String, String> = when (v) {
            is JSONObject -> v.keys().asSequence().associateWith { v.optString(it) }
            is String -> mapOf("ru" to v, "en" to v)
            else -> emptyMap()
        }
        val name = asMap(man.opt("name") ?: man.opt("title"))
        val descr = asMap(man.opt("description") ?: man.opt("desc"))
        val lang = langOf(context.resources.configuration.locales[0])
        val slug = (man.optString("id").ifBlank { man.optString("slug") }.ifBlank { fileName.replace(Regex("\\.zip$", RegexOption.IGNORE_CASE), "") })
            .lowercase().removePrefix("x.").replace(Regex("[^a-z0-9-]+"), "-").trim('-').take(32)
        val iconFile = man.optString("icon_file").takeIf { f -> f.isNotBlank() && files.any { it.first == f } }
            ?: files.firstOrNull { Regex("^(icon|_icon)\\.(png|svg|webp)$", RegexOption.IGNORE_CASE).matches(it.first) }?.first
        val icon = man.optString("icon").takeIf { it.isNotBlank() && it.length <= 8 && '.' !in it }.orEmpty()
        val cats = listOf("apps", "create", "work", "dev", "games", "life")
        Draft(
            files, man,
            nameRu = name["ru"] ?: name["en"].orEmpty(),
            nameEn = name["en"] ?: name["ru"].orEmpty(),
            descr = descr.inLang(lang),
            slug = slug,
            icon = icon,
            iconFile = iconFile,
            color = man.optString("color").takeIf { it in Gradients.names } ?: "blue",
            category = man.optString("category").takeIf { it in cats } ?: "apps",
        )
    }

    /** One body, as the API wants it: [4 bytes: header length][header JSON][the files one after another]. */
    fun publish(d: Draft, lang: String, done: () -> Unit) {
        if (_publishing.value) return
        viewModelScope.launch {
            _publishing.value = true
            try {
                val man = d.manifest
                fun obj(v: Any?) = (v as? JSONObject) ?: if (v is String) JSONObject().put("ru", v).put("en", v) else JSONObject()
                val name = obj(man.opt("name") ?: man.opt("title"))
                    .put("ru", d.nameRu.ifBlank { d.nameEn }).put("en", d.nameEn.ifBlank { d.nameRu })
                val descr0 = obj(man.opt("description") ?: man.opt("desc"))
                val descr = if (d.descr.isNotBlank()) JSONObject(descr0.toString()).put(lang, d.descr).also { if (!it.has("en")) it.put("en", d.descr) } else descr0
                val shots = man.optJSONArray("screenshots")?.let { a -> (0 until a.length()).map { a.optString(it) }.filter { s -> d.files.any { it.first == s } }.take(6) }.orEmpty()
                val version = man.opt("version")?.takeIf { it is String || it is Number }?.toString()?.take(20)
                val header = JSONObject()
                    .put("slug", d.slug.trim().lowercase())
                    .put("name", name)
                    .put("descr", descr)
                    .put("icon", d.icon.trim().ifBlank { d.iconFile.orEmpty() })
                    .put("color", d.color)
                    .put("category", d.category)
                    .put("needs", man.optString("needs").takeIf { it == "desktop" || it == "phone" } ?: JSONObject.NULL)
                    .put("credits", man.optJSONObject("credits") ?: JSONObject.NULL)
                    .put("shots", JSONArray(shots))
                    .put("appVersion", version ?: JSONObject.NULL)
                    .put("files", JSONArray(d.files.map { JSONObject().put("path", it.first).put("size", it.second.size).put("type", "") }))
                val hb = header.toString().toByteArray()
                val body = ByteBuffer.allocate(4 + hb.size + d.size.toInt())
                body.putInt(hb.size)
                body.put(hb)
                for (f in d.files) body.put(f.second)
                y.api.publishApp(body.array())
                Notes.say(R.string.published)
                done()
                load()
            } catch (e: ApiError) {
                Notes.fail(e)
            } finally {
                _publishing.value = false
            }
        }
    }

    // ---- admin+

    fun loadUsers() {
        viewModelScope.launch {
            try { _users.value = y.api.adminUsers() } catch (e: ApiError) { Notes.fail(e); if (_users.value == null) _users.value = emptyList() }
        }
    }

    fun setBanned(u: AdminUser, banned: Boolean, reason: String? = null) {
        viewModelScope.launch {
            try {
                y.api.setBanned(u.uid, banned, reason)
                _users.value = _users.value?.map { if (it.uid == u.uid) it.copy(banned = banned) else it }
            } catch (e: ApiError) {
                Notes.fail(e)
            }
        }
    }

    fun loadAdminApps() {
        viewModelScope.launch {
            try { _allApps.value = y.api.adminApps() } catch (e: ApiError) { Notes.fail(e); if (_allApps.value == null) _allApps.value = emptyList() }
        }
    }

    fun changeApp(a: AppInfo, hidden: Boolean? = null, featured: Boolean? = null) {
        viewModelScope.launch {
            try {
                y.api.changeApp(a.slug, hidden, featured)
                _allApps.value = _allApps.value?.map { if (it.slug == a.slug) it.copy(hidden = hidden ?: it.hidden, featured = featured ?: it.featured) else it }
                load()
            } catch (e: ApiError) {
                Notes.fail(e)
            }
        }
    }

    companion object {
        const val APP_MAX = 40L * 1024 * 1024
    }
}

/** Opens a mini-app full screen in its own sealed box. */
fun openApp(context: Context, app: AppInfo) {
    context.startActivity(MiniAppActivity.intent(context, app, app.name.inLang(langOf(context.resources.configuration.locales[0]))).addFlags(Intent.FLAG_ACTIVITY_NEW_DOCUMENT))
}
