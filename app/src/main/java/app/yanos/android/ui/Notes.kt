package app.yanos.android.ui

import android.annotation.SuppressLint
import android.content.Context
import android.text.format.DateFormat
import androidx.annotation.PluralsRes
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.platform.LocalConfiguration
import app.yanos.android.R
import app.yanos.android.data.ApiError
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import java.text.NumberFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/** Something to say for a moment at the bottom of the screen. */
sealed interface Note {
    data class Text(@StringRes val id: Int, val args: List<Any> = emptyList()) : Note
    data class Count(@PluralsRes val id: Int, val n: Int) : Note
    data class Failed(val code: String) : Note
    data class Plain(val text: String) : Note
}

/** One place every part of the app can say something through; the shell shows it. */
object Notes {
    private val _flow = MutableSharedFlow<Note>(extraBufferCapacity = 8)
    val flow: SharedFlow<Note> = _flow

    fun say(@StringRes id: Int, vararg args: Any) { _flow.tryEmit(Note.Text(id, args.toList())) }
    fun count(@PluralsRes id: Int, n: Int) { _flow.tryEmit(Note.Count(id, n)) }
    fun fail(e: Throwable) { _flow.tryEmit(Note.Failed((e as? ApiError)?.code ?: "failed")) }
    fun plain(text: String) { _flow.tryEmit(Note.Plain(text)) }

    fun text(context: Context, n: Note): String = when (n) {
        is Note.Text -> context.getString(n.id, *n.args.toTypedArray())
        is Note.Count -> context.resources.getQuantityString(n.id, n.n, n.n)
        is Note.Failed -> errorText(context, n.code)
        is Note.Plain -> n.text
    }

    /** err_<code> from the web app's words, as the web app shows them. */
    @SuppressLint("DiscouragedApi")
    fun errorText(context: Context, code: String): String {
        val id = context.resources.getIdentifier("err_$code", "string", context.packageName)
        return context.getString(if (id != 0) id else R.string.err_failed)
    }
}

/** The person's language, as one of the seven YanOS speaks. */
@Composable
@ReadOnlyComposable
fun currentLang(): String = langOf(LocalConfiguration.current.locales[0])

fun langOf(l: Locale): String {
    val c = l.language.lowercase()
    return when {
        c == "be" || c == "kk" -> "ru"
        c in setOf("en", "ru", "uk", "pl", "de", "es", "zh") -> c
        else -> "en"
    }
}

/** An app's name or description in the person's language, like L() in the web app. */
fun Map<String, String>.inLang(lang: String): String = this[lang] ?: this["en"] ?: this["ru"] ?: values.firstOrNull() ?: ""

fun formatSize(context: Context, bytes: Long): String {
    val mb = 1024.0 * 1024
    val num = NumberFormat.getNumberInstance().apply { maximumFractionDigits = 1 }
    return when {
        bytes >= 1024 * mb -> num.format(bytes / 1024 / mb) + " " + context.getString(R.string.gb)
        bytes >= mb -> num.format(bytes / mb) + " " + context.getString(R.string.mb)
        else -> maxOf(1, Math.round(bytes / 1024.0)).toString() + " " + context.getString(R.string.kb)
    }
}

/** "12 Mar", or "12 Mar 2025" when it is not this year. */
fun formatDate(seconds: Long): String {
    val d = Date(seconds * 1000)
    val c = Calendar.getInstance().apply { time = d }
    val thisYear = c.get(Calendar.YEAR) == Calendar.getInstance().get(Calendar.YEAR)
    val pattern = DateFormat.getBestDateTimePattern(Locale.getDefault(), if (thisYear) "dMMM" else "dMMMy")
    return java.text.SimpleDateFormat(pattern, Locale.getDefault()).format(d)
}
