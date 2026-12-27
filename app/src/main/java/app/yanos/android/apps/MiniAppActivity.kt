package app.yanos.android.apps

import android.annotation.SuppressLint
import android.app.ActivityManager
import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.Message
import android.view.HapticFeedbackConstants
import android.view.ViewGroup
import android.webkit.PermissionRequest
import android.webkit.URLUtil
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.webkit.JavaScriptReplyProxy
import androidx.webkit.WebMessageCompat
import androidx.webkit.WebViewAssetLoader
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import app.yanos.android.BuildConfig
import app.yanos.android.Config
import app.yanos.android.R
import app.yanos.android.YanosApp
import app.yanos.android.data.ApiError
import app.yanos.android.data.AppInfo
import app.yanos.android.ui.AppIcon
import app.yanos.android.ui.Danger
import app.yanos.android.ui.GlassButton
import app.yanos.android.ui.Item
import app.yanos.android.ui.Line
import app.yanos.android.ui.Group
import app.yanos.android.ui.Sheet
import app.yanos.android.ui.SoftButton
import app.yanos.android.ui.Y
import app.yanos.android.ui.YIcons
import app.yanos.android.ui.YanosTheme
import app.yanos.android.ui.Gradients
import app.yanos.android.ui.formatSize
import app.yanos.android.ui.glass
import app.yanos.android.ui.inLang
import app.yanos.android.ui.langOf
import app.yanos.android.ui.openUrl
import app.yanos.android.ui.press
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

/**
 * One mini-app, full screen, in its own sealed box.
 *
 * The WebView shows a small page of ours (HOST) holding the app in a sandboxed iframe, as the web app does. The
 * YanOS bridge is given only to that page (addWebMessageListener with HOST's origin), never to the app's frame: the
 * app talks to the page with the SDK's postMessage, and the page passes the message on to us. So an app gets exactly
 * what the web gives it (hello, its own storage, haptics, close) and nothing of the person's Drive or account.
 */
class MiniAppActivity : ComponentActivity() {
    private val y get() = application as YanosApp
    private lateinit var web: WebView
    private lateinit var app: AppInfo
    private var bridge: JavaScriptReplyProxy? = null
    private var dark = false
    private var fileCallback: ValueCallback<Array<Uri>>? = null

    private val chooseFile = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        fileCallback?.onReceiveValue(WebChromeClient.FileChooserParams.parseResult(r.resultCode, r.data))
        fileCallback = null
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        app = fromIntent(intent)
        val name = app.name.inLang(lang())
        if (Build.VERSION.SDK_INT >= 33) setTaskDescription(ActivityManager.TaskDescription.Builder().setLabel(name).build())
        else @Suppress("DEPRECATION") setTaskDescription(ActivityManager.TaskDescription(name))

        web = makeWebView()
        val progress = mutableFloatStateOf(0f)
        web.webChromeClient = Chrome(progress)

        setContent {
            val theme by y.prefs.theme.collectAsStateWithLifecycle()
            val accent by y.prefs.accent.collectAsStateWithLifecycle()
            YanosTheme(theme, accent) {
                val c = Y.colors
                LaunchedEffect(c.dark) {
                    val changed = dark != c.dark
                    dark = c.dark
                    web.setBackgroundColor(c.bg.toArgb())
                    if (web.url == null) web.loadUrl("$HOST/host/index.html") else if (changed) sendEvent("theme", if (c.dark) "dark" else "light")
                }
                Frame(name, progress.floatValue)
            }
        }
    }

    @Composable
    private fun Frame(name: String, progress: Float) {
        val c = Y.colors
        var full by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
        var info by androidx.compose.runtime.remember { mutableStateOf(false) }
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        LaunchedEffect(full) {
            controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            if (full) controller.hide(WindowInsetsCompat.Type.systemBars()) else controller.show(WindowInsetsCompat.Type.systemBars())
        }
        BackHandler {
            when {
                full -> full = false
                web.canGoBack() -> web.goBack()
                else -> finish()
            }
        }
        Box(Modifier.fillMaxSize().background(c.bg)) {
            Column(Modifier.fillMaxSize()) {
                AnimatedVisibility(!full, enter = slideInVertically { -it } + fadeIn(), exit = slideOutVertically { -it } + fadeOut()) {
                    Row(
                        Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        GlassButton(YIcons.Close, stringResource(R.string.close), ::finish, size = 40.dp)
                        Spacer(Modifier.width(10.dp))
                        AppIcon(app, 32.dp)
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(name, style = MaterialTheme.typography.titleMedium, color = c.fg, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                stringResource(R.string.in_box) + " · " + stringResource(R.string.in_box_s),
                                style = MaterialTheme.typography.labelMedium.copy(fontSize = 11.sp), color = c.muted, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            )
                        }
                        GlassButton(YIcons.Expand, stringResource(R.string.full_screen), { full = true }, size = 40.dp)
                        Spacer(Modifier.width(8.dp))
                        GlassButton(YIcons.Info, stringResource(R.string.information), { info = true }, size = 40.dp)
                    }
                }
                Box(Modifier.weight(1f).fillMaxWidth().then(if (full) Modifier else Modifier.navigationBarsPadding()).imePadding()) {
                    AndroidView({ web }, Modifier.fillMaxSize())
                    if (progress in 0.01f..0.99f) {
                        LinearProgressIndicator({ progress }, Modifier.fillMaxWidth().height(2.dp), color = c.a1, trackColor = c.fill)
                    }
                }
            }
            if (full) ExitFull { full = false }
        }
        if (info) InfoSheet { info = false }
    }

    /** A small pill to leave full screen; it fades after a few seconds (Back works too). */
    @Composable
    private fun androidx.compose.foundation.layout.BoxScope.ExitFull(onExit: () -> Unit) {
        var shown by androidx.compose.runtime.remember { mutableStateOf(true) }
        LaunchedEffect(Unit) { kotlinx.coroutines.delay(2600); shown = false }
        AnimatedVisibility(shown, Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 10.dp), enter = fadeIn(), exit = fadeOut()) {
            Row(
                Modifier.clip(CircleShape).glass(CircleShape, strong = true).press(onExit).padding(horizontal = 16.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(YIcons.Shrink, null, Modifier.size(16.dp), tint = Y.colors.fg)
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.exit_full), style = MaterialTheme.typography.labelLarge, color = Y.colors.fg)
            }
        }
    }

    @Composable
    private fun InfoSheet(onDismiss: () -> Unit) {
        val c = Y.colors
        val context = LocalContext.current
        val lang = lang()
        Sheet(onDismiss) {
            Row(Modifier.padding(horizontal = 24.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                AppIcon(app, 52.dp)
                Spacer(Modifier.width(14.dp))
                Column {
                    Text(app.name.inLang(lang), style = MaterialTheme.typography.titleLarge, color = c.fg)
                    Text(app.slug + if (app.size > 0) " · " + formatSize(context, app.size) else "", style = MaterialTheme.typography.bodyMedium, color = c.muted)
                }
            }
            app.descr.inLang(lang).takeIf { it.isNotBlank() }?.let {
                Text(it, style = MaterialTheme.typography.bodyMedium, color = c.fg, modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp))
            }
            val cr = app.credits
            Group(Modifier.padding(vertical = 8.dp)) {
                if (cr?.by != null) { Item(stringResource(R.string.author), sub = cr.by); Line(14.dp) }
                if (cr?.license != null) { Item(stringResource(R.string.license), sub = cr.license); Line(14.dp) }
                if (cr?.source != null && cr.source.startsWith("https://")) {
                    Item(stringResource(R.string.source), sub = cr.source.removePrefix("https://"), onClick = { openUrl(context, cr.source) })
                    Line(14.dp)
                }
                Item(stringResource(R.string.in_box), sub = stringResource(R.string.privacy_s), icon = YIcons.Shield, brush = Gradients.of("green"))
            }
            SoftButton(stringResource(R.string.back_to_app), onDismiss, Modifier.padding(horizontal = 16.dp).fillMaxWidth())
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun makeWebView(): WebView {
        WebView.setWebContentsDebuggingEnabled(BuildConfig.DEBUG)
        val loader = WebViewAssetLoader.Builder()
            .setDomain(HOST_DOMAIN)
            .addPathHandler("/host/") { path -> if (path == "index.html") WebResourceResponse("text/html", "utf-8", hostPage().byteInputStream()) else null }
            .build()
        return WebView(this).apply {
            layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.mediaPlaybackRequiresUserGesture = false
            settings.setSupportMultipleWindows(true)
            settings.javaScriptCanOpenWindowsAutomatically = false
            settings.allowFileAccess = false
            settings.allowContentAccess = false
            settings.userAgentString = settings.userAgentString + " YanOS-Android/" + BuildConfig.VERSION_NAME
            webViewClient = object : WebViewClient() {
                override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest) = loader.shouldInterceptRequest(request.url)
                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                    if (!request.isForMainFrame || request.url.host == HOST_DOMAIN) return false
                    openUrl(this@MiniAppActivity, request.url.toString())   // the box never leaves for another site
                    return true
                }
            }
            setDownloadListener { url, _, disposition, mime, _ ->
                if (url.startsWith("https://") || url.startsWith("http://")) {
                    val name = URLUtil.guessFileName(url, disposition, mime)
                    val dm = getSystemService(DownloadManager::class.java)
                    dm.enqueue(
                        DownloadManager.Request(Uri.parse(url)).setMimeType(mime).setTitle(name)
                            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                            .setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, name),
                    )
                }
            }
            if (WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER)) {
                WebViewCompat.addWebMessageListener(this, "yanosHost", setOf(HOST)) { _, message, origin, isMainFrame, reply ->
                    if (isMainFrame && origin.toString() == HOST) onHostMessage(message, reply)
                }
            }
        }
    }

    /** Our page: the app's iframe with the web app's sandbox, and a relay for the SDK's messages. */
    private fun hostPage(): String {
        val src = app.url + "?lang=" + lang() + "&theme=" + (if (dark) "dark" else "light")
        val bg = String.format("#%06X", 0xFFFFFF and (if (dark) 0xFF07080C else 0xFFEEF0F6).toInt())
        val apps = Config.APPS
        return """<!doctype html><html><head><meta charset="utf-8">
<meta name="viewport" content="width=device-width,initial-scale=1,viewport-fit=cover">
<style>html,body{margin:0;height:100%;overflow:hidden;background:$bg}iframe{border:0;width:100%;height:100%;display:block;background:$bg}</style>
</head><body>
<iframe id="f" src="${attr(src)}" sandbox="allow-scripts allow-same-origin allow-forms allow-popups allow-popups-to-escape-sandbox allow-modals allow-downloads allow-pointer-lock" allow="fullscreen; clipboard-write; autoplay"></iframe>
<script>
const f = document.getElementById("f"), O = ${JSONObject.quote(apps)};
addEventListener("message", (e) => {
  if (e.source !== f.contentWindow || e.origin !== O) return;
  const d = e.data;
  if (d && d.yanos === "sdk") yanosHost.postMessage(JSON.stringify(d));
});
yanosHost.onmessage = (e) => { try { f.contentWindow.postMessage(JSON.parse(e.data), O); } catch (_) {} };
yanosHost.postMessage(JSON.stringify({ yanos: "host" }));
</script></body></html>"""
    }

    private fun onHostMessage(message: WebMessageCompat, reply: JavaScriptReplyProxy) {
        bridge = reply
        val d = runCatching { JSONObject(message.data ?: return) }.getOrNull() ?: return
        if (d.optString("yanos") != "sdk") return
        val id = d.opt("id")
        val args = d.optJSONObject("args") ?: JSONObject()
        val answer = { ok: Boolean, result: Any?, error: String? ->
            if (id != null && id != 0 && id != JSONObject.NULL) {
                val r = JSONObject().put("yanos", "sdk-reply").put("id", id).put("ok", ok)
                    .put("result", result ?: JSONObject.NULL).put("error", error ?: JSONObject.NULL)
                if (WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER)) reply.postMessage(r.toString())
            }
        }
        val key = args.optString("key").take(200)
        when (d.optString("method")) {
            "hello" -> answer(
                true,
                JSONObject().put("user", JSONObject().put("name", y.me?.firstName ?: "Guest").put("lang", lang()))
                    .put("lang", lang()).put("theme", if (dark) "dark" else "light"),
                null,
            )
            "storage.get" -> lifecycleScope.launch {
                try { answer(true, y.api.appData(app.slug, key), null) } catch (e: ApiError) { answer(false, null, e.code) }
            }
            "storage.set" -> lifecycleScope.launch {
                try {
                    y.api.setAppData(app.slug, key, json(args.opt("value")))
                    answer(true, JSONObject().put("ok", true), null)
                } catch (e: ApiError) { answer(false, null, e.code) }
            }
            "haptic" -> web.performHapticFeedback(
                when (args.optString("kind")) {
                    "heavy" -> HapticFeedbackConstants.LONG_PRESS
                    "medium" -> HapticFeedbackConstants.CONTEXT_CLICK
                    "success" -> if (Build.VERSION.SDK_INT >= 30) HapticFeedbackConstants.CONFIRM else HapticFeedbackConstants.CONTEXT_CLICK
                    "error", "warning" -> if (Build.VERSION.SDK_INT >= 30) HapticFeedbackConstants.REJECT else HapticFeedbackConstants.LONG_PRESS
                    else -> HapticFeedbackConstants.CLOCK_TICK
                },
            )
            "close" -> finish()
            else -> answer(false, null, "unknown_method")
        }
    }

    private fun sendEvent(name: String, value: Any) {
        if (!WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER)) return
        bridge?.postMessage(JSONObject().put("yanos", "event").put("name", name).put("value", value).toString())
    }

    private inner class Chrome(private val progress: androidx.compose.runtime.MutableFloatState) : WebChromeClient() {
        override fun onProgressChanged(view: WebView, newProgress: Int) { progress.floatValue = newProgress / 100f }

        override fun onShowFileChooser(view: WebView, callback: ValueCallback<Array<Uri>>, params: FileChooserParams): Boolean {
            fileCallback?.onReceiveValue(null)
            fileCallback = callback
            return try {
                chooseFile.launch(params.createIntent())
                true
            } catch (e: Exception) {
                fileCallback = null
                false
            }
        }

        /** Camera and microphone stay closed: YanOS doesn't ask Android for them. */
        override fun onPermissionRequest(request: PermissionRequest) = request.deny()

        /** A link that opens a new window goes to the browser. */
        override fun onCreateWindow(view: WebView, isDialog: Boolean, isUserGesture: Boolean, resultMsg: Message): Boolean {
            if (!isUserGesture) return false
            val catcher = WebView(view.context)
            catcher.webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(v: WebView, r: WebResourceRequest): Boolean {
                    openUrl(this@MiniAppActivity, r.url.toString())
                    v.destroy()
                    return true
                }
            }
            (resultMsg.obj as WebView.WebViewTransport).webView = catcher
            resultMsg.sendToTarget()
            return true
        }
    }

    override fun onPause() {
        super.onPause()
        web.onPause()
    }

    override fun onResume() {
        super.onResume()
        web.onResume()
    }

    override fun onDestroy() {
        fileCallback?.onReceiveValue(null)
        (web.parent as? ViewGroup)?.removeView(web)
        web.destroy()
        super.onDestroy()
    }

    private fun lang() = langOf(resources.configuration.locales[0])

    private fun fromIntent(i: Intent): AppInfo {
        val slug = i.getStringExtra("slug").orEmpty()
        y.catalog?.apps?.firstOrNull { it.slug == slug }?.let { return it }
        return AppInfo(
            slug = slug, name = mapOf("en" to i.getStringExtra("name").orEmpty()), descr = emptyMap(),
            icon = i.getStringExtra("icon"), color = i.getStringExtra("color") ?: "blue", category = "apps",
            url = i.getStringExtra("url").orEmpty(), needs = null, credits = null, size = 0, created = 0, updated = 0,
            mine = false, private = false, hidden = false, featured = false, shots = emptyList(), appVersion = null, saved = false,
        )
    }

    companion object {
        private const val HOST_DOMAIN = "appassets.androidplatform.net"
        private const val HOST = "https://$HOST_DOMAIN"

        fun intent(context: Context, app: AppInfo, name: String): Intent = Intent(context, MiniAppActivity::class.java)
            .setData(Uri.parse("yanos://app/${app.slug}"))
            .putExtra("slug", app.slug)
            .putExtra("name", name)
            .putExtra("url", app.url)
            .putExtra("icon", app.icon)
            .putExtra("color", app.color)

        private fun attr(s: String) = s.replace("&", "&amp;").replace("\"", "&quot;").replace("<", "&lt;")

        /** A value from the SDK as JSON text, the way the web app sends it (null deletes). */
        private fun json(v: Any?): String = when (v) {
            null, JSONObject.NULL -> "null"
            is JSONObject, is JSONArray -> v.toString()
            is String -> JSONObject.quote(v)
            is Boolean, is Number -> v.toString()
            else -> JSONObject.quote(v.toString())
        }
    }
}
