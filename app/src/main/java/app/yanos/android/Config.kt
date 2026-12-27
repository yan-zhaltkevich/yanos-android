package app.yanos.android

/**
 * Where YanOS lives. Every value here is public: the Firebase ones name the project and the app, they grant nothing
 * (Google sign-in also checks the app's signing certificate). No secret belongs in this file.
 */
object Config {
    const val API = "https://yanos-api.yanos.workers.dev"
    const val WEB = "https://yanos-app.web.app"
    const val BOT = "yan_os_bot"
    const val APPS = "https://yanos-apps.yanos.workers.dev"
    const val SITE = "https://yanos-os.web.app"

    /** This app's repository: updates come from its GitHub Releases. */
    const val GITHUB_REPO = "yan-zhaltkevich/yanos-android"
    const val REPO_URL = "https://github.com/$GITHUB_REPO"
    /** YanOS itself: the web app, the API and the guide for app makers. */
    const val YANOS_REPO_URL = "https://github.com/yan-zhaltkevich/yanos-next"
    const val APPS_GUIDE_URL = "$YANOS_REPO_URL/blob/main/docs/APPS.md"

    const val FIREBASE_PROJECT = "yanos-app"
    const val FIREBASE_APP_ID = "1:1009404588334:android:06c2de1e16a93de2340abf"
    const val FIREBASE_API_KEY = "AIzaSyCQF_005UlQXCseXhR9y61yyarYrHqkR-k"
    const val FIREBASE_SENDER_ID = "1009404588334"

    /** The project's web OAuth client: Google issues the ID token for it, and Firebase Auth accepts that token. */
    const val GOOGLE_WEB_CLIENT_ID = "1009404588334-7729a0kh5ls63bkv1jmh5k0vaf86g3o1.apps.googleusercontent.com"
}
