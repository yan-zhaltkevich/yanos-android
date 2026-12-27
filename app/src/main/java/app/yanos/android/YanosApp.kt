package app.yanos.android

import android.app.Application
import app.yanos.android.data.Api
import app.yanos.android.data.Auth
import app.yanos.android.data.Catalog
import app.yanos.android.data.Me
import app.yanos.android.data.Offline
import app.yanos.android.data.Prefs
import app.yanos.android.data.Retag
import app.yanos.android.data.Updates
import app.yanos.android.data.Uploads
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.request.crossfade
import coil3.svg.SvgDecoder
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions

/** What the whole process shares: the account, the API, settings, uploads, and what the screens last loaded. */
class YanosApp : Application(), SingletonImageLoader.Factory {
    lateinit var auth: Auth
        private set
    lateinit var api: Api
        private set
    lateinit var prefs: Prefs
        private set
    lateinit var uploads: Uploads
        private set
    lateinit var updates: Updates
        private set
    lateinit var offline: Offline
        private set
    lateinit var retag: Retag
        private set

    /** The signed-in person, as the API last described them (mini-apps greet them by first name). */
    @Volatile var me: Me? = null

    /** The App Store as last loaded, so a mini-app opens without asking again. */
    @Volatile var catalog: Catalog? = null

    override fun onCreate() {
        super.onCreate()
        if (FirebaseApp.getApps(this).isEmpty()) {
            FirebaseApp.initializeApp(
                this,
                FirebaseOptions.Builder()
                    .setProjectId(Config.FIREBASE_PROJECT)
                    .setApplicationId(Config.FIREBASE_APP_ID)
                    .setApiKey(Config.FIREBASE_API_KEY)
                    .setGcmSenderId(Config.FIREBASE_SENDER_ID)
                    .build(),
            )
        }
        prefs = Prefs(this)
        auth = Auth(this)
        api = Api(auth)
        uploads = Uploads(this, api)
        updates = Updates(this, api.http)
        offline = Offline(this)
        retag = Retag(this, api, offline)
    }

    /** Pictures everywhere: covers, previews and app icons (some are SVG), faded in. */
    override fun newImageLoader(context: PlatformContext): ImageLoader =
        ImageLoader.Builder(context).components { add(SvgDecoder.Factory()) }.crossfade(true).build()
}
