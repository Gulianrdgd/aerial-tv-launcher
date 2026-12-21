package nl.julian.aerial.ui

import kotlinx.serialization.json.Json
import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.tv.material3.LocalTextStyle
import java.util.Locale

/**
 * Translations live in assets/translations/<language>.json, one file per
 * language: the English text as it appears in the code, and its translation.
 * Texts with a number or a name in them use {0}, {1}… placeholders, e.g.
 * "{0} seconds": "{0} seconden"; the translation may move them around.
 * Anything without an entry (app names, show titles, new texts) stays English.
 * See CONTRIBUTING.md for adding a language.
 */
object Translations {
    @Volatile private var exact: Map<String, String> = emptyMap()
    @Volatile private var patterns: List<Pair<Regex, Pair<List<Int>, String>>> = emptyList()
    private val memo = java.util.concurrent.ConcurrentHashMap<String, String>()
    /** Bumped on every load and read by [tr], so translated texts redraw when the language changes. */
    private val version = mutableIntStateOf(0)
    @Volatile private var loaded: Locale? = null

    /**
     * Loads [language] (null = the TV's language), if there's a file for it,
     * and makes it the app's locale, so dates and the clock in words follow.
     * Call at startup and whenever the setting changes.
     */
    /** Open until the first load is done; [tr] waits on it, so no text shows in English first. */
    private val firstLoad = java.util.concurrent.CountDownLatch(1)

    /**
     * Starts the first load on a background thread: parsing the file and
     * building its placeholder patterns used to hold up the main thread at
     * every start. The home screen waits for the settings anyway, so by the
     * time it shows text, this is done.
     */
    fun loadInBackground(context: Context) {
        val app = context.applicationContext
        Thread({ load(app) }, "translations").start()
    }

    @Synchronized
    fun load(context: Context, language: String? = null) {
        val system = context.resources.configuration.locales[0]
        // Only the language changes: the TV's region still decides °C or °F.
        val locale = language?.let { runCatching { Locale.Builder().setLocale(system).setLanguage(it).build() }.getOrNull() } ?: system
        if (locale == loaded) return firstLoad.countDown()
        loaded = locale
        Locale.setDefault(locale)
        val lang = locale.language
        val all = runCatching {
            val text = context.assets.open("translations/$lang.json").bufferedReader().use { it.readText() }
            Json.decodeFromString<Map<String, String>>(text)
        }.getOrDefault(emptyMap())
        val placeholder = Regex("""\{(\d)\}""")
        exact = all.filterKeys { !placeholder.containsMatchIn(it) }
        // "{0} first" -> ^(.+?) first$, remembering which placeholder each group is.
        // Longest fixed text first, so "Connected to {0} · …" wins over "{0} first".
        patterns = all.filterKeys { placeholder.containsMatchIn(it) }.map { (key, value) ->
            val order = placeholder.findAll(key).map { it.groupValues[1].toInt() }.toList()
            val regex = key.split(placeholder).joinToString("(.+?)") { Regex.escape(it) }
            Regex(regex) to (order to value)
        }.sortedByDescending { (r, _) -> r.pattern.length }
        memo.clear()
        version.intValue++
        firstLoad.countDown()
    }

    fun tr(text: String): String {
        if (firstLoad.count > 0) firstLoad.await()
        version.intValue
        if (exact.isEmpty() && patterns.isEmpty()) return text
        return memo.getOrPut(text) {
            exact[text] ?: patterns.firstNotNullOfOrNull { (regex, target) ->
                regex.matchEntire(text)?.let { m ->
                    val (order, value) = target
                    // Placeholders can hold a translatable text too, such as a setting's value.
                    order.foldIndexed(value) { i, out, n -> out.replace("{$n}", tr(m.groupValues[i + 1])) }
                }
            } ?: text
        }
    }
}

/** The text in the chosen language (the TV's, by default), when there's a translation for it. */
fun tr(text: String): String = Translations.tr(text)

/** tv-material's Text, translated with [tr]. Imported in place of androidx.tv.material3.Text. */
@Composable
fun Text(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    fontSize: TextUnit = TextUnit.Unspecified,
    fontStyle: FontStyle? = null,
    fontWeight: FontWeight? = null,
    fontFamily: FontFamily? = null,
    letterSpacing: TextUnit = TextUnit.Unspecified,
    textDecoration: TextDecoration? = null,
    textAlign: TextAlign? = null,
    lineHeight: TextUnit = TextUnit.Unspecified,
    overflow: TextOverflow = TextOverflow.Clip,
    softWrap: Boolean = true,
    maxLines: Int = Int.MAX_VALUE,
    minLines: Int = 1,
    onTextLayout: (TextLayoutResult) -> Unit = {},
    style: TextStyle = LocalTextStyle.current,
) = androidx.tv.material3.Text(
    tr(text), modifier, color, fontSize, fontStyle, fontWeight, fontFamily, letterSpacing, textDecoration,
    textAlign, lineHeight, overflow, softWrap, maxLines, minLines, onTextLayout, style,
)

/** The time in Dutch words, to the nearest five minutes: "tien over zeven", "half acht", "kwart voor acht". */
fun timeInDutch(hour24: Int, minute: Int): String {
    val m = (minute + 2) / 5 * 5
    val h = (hour24 + if (m >= 20) 1 else 0) % 12
    val name = listOf("twaalf", "één", "twee", "drie", "vier", "vijf", "zes", "zeven", "acht", "negen", "tien", "elf")[h]
    return when (m % 60) {
        0 -> "$name uur"
        5 -> "vijf over $name"
        10 -> "tien over $name"
        15 -> "kwart over $name"
        20 -> "tien voor half $name"
        25 -> "vijf voor half $name"
        30 -> "half $name"
        35 -> "vijf over half $name"
        40 -> "tien over half $name"
        45 -> "kwart voor $name"
        50 -> "tien voor $name"
        else -> "vijf voor $name"
    }
}

/** The time in German words, to the nearest five minutes: "zehn nach sieben", "halb acht", "Viertel vor acht". */
fun timeInGerman(hour24: Int, minute: Int): String {
    val m = (minute + 2) / 5 * 5
    val h = (hour24 + if (m >= 25) 1 else 0) % 12
    val name = listOf("zwölf", "eins", "zwei", "drei", "vier", "fünf", "sechs", "sieben", "acht", "neun", "zehn", "elf")[h]
    return when (m % 60) {
        0 -> if (h == 1) "ein Uhr" else "$name Uhr"
        5 -> "fünf nach $name"
        10 -> "zehn nach $name"
        15 -> "Viertel nach $name"
        20 -> "zwanzig nach $name"
        25 -> "fünf vor halb $name"
        30 -> "halb $name"
        35 -> "fünf nach halb $name"
        40 -> "zwanzig vor $name"
        45 -> "Viertel vor $name"
        50 -> "zehn vor $name"
        else -> "fünf vor $name"
    }
}

/** The time in French words: "sept heures dix", "midi et demi", "huit heures moins le quart". */
fun timeInFrench(hour24: Int, minute: Int): String {
    val m = (minute + 2) / 5 * 5
    val h = (hour24 + if (m >= 35) 1 else 0) % 24
    val name = when (h) {
        0 -> "minuit"
        12 -> "midi"
        else -> listOf("une heure", "deux heures", "trois heures", "quatre heures", "cinq heures", "six heures", "sept heures", "huit heures", "neuf heures", "dix heures", "onze heures")[h % 12 - 1]
    }
    return when (m % 60) {
        0 -> name
        5 -> "$name cinq"
        10 -> "$name dix"
        15 -> "$name et quart"
        20 -> "$name vingt"
        25 -> "$name vingt-cinq"
        30 -> if (h % 12 == 0) "$name et demi" else "$name et demie"
        35 -> "$name moins vingt-cinq"
        40 -> "$name moins vingt"
        45 -> "$name moins le quart"
        50 -> "$name moins dix"
        else -> "$name moins cinq"
    }
}

/** The time in Spanish words: "las siete y diez", "las siete y media", "las ocho menos cuarto". */
fun timeInSpanish(hour24: Int, minute: Int): String {
    val m = (minute + 2) / 5 * 5
    val h = (hour24 + if (m >= 35) 1 else 0) % 12
    val name = listOf("las doce", "la una", "las dos", "las tres", "las cuatro", "las cinco", "las seis", "las siete", "las ocho", "las nueve", "las diez", "las once")[h]
    return when (m % 60) {
        0 -> "$name en punto"
        5 -> "$name y cinco"
        10 -> "$name y diez"
        15 -> "$name y cuarto"
        20 -> "$name y veinte"
        25 -> "$name y veinticinco"
        30 -> "$name y media"
        35 -> "$name menos veinticinco"
        40 -> "$name menos veinte"
        45 -> "$name menos cuarto"
        50 -> "$name menos diez"
        else -> "$name menos cinco"
    }
}

/** The time in Italian words: "le sette e dieci", "le sette e mezza", "le otto meno un quarto". */
fun timeInItalian(hour24: Int, minute: Int): String {
    val m = (minute + 2) / 5 * 5
    val h = (hour24 + if (m >= 40) 1 else 0) % 12
    val name = listOf("le dodici", "l'una", "le due", "le tre", "le quattro", "le cinque", "le sei", "le sette", "le otto", "le nove", "le dieci", "le undici")[h]
    return when (m % 60) {
        0 -> "$name in punto"
        5 -> "$name e cinque"
        10 -> "$name e dieci"
        15 -> "$name e un quarto"
        20 -> "$name e venti"
        25 -> "$name e venticinque"
        30 -> "$name e mezza"
        35 -> "$name e trentacinque"
        40 -> "$name meno venti"
        45 -> "$name meno un quarto"
        50 -> "$name meno dieci"
        else -> "$name meno cinque"
    }
}

/** The time in Brazilian Portuguese words: "sete e dez", "sete e meia", "quinze para as oito". */
fun timeInPortuguese(hour24: Int, minute: Int): String {
    val m = (minute + 2) / 5 * 5
    val h = (hour24 + if (m >= 35) 1 else 0) % 12
    val name = listOf("doze", "uma", "duas", "três", "quatro", "cinco", "seis", "sete", "oito", "nove", "dez", "onze")[h]
    val before = if (h == 1) "para a $name" else "para as $name"
    return when (m % 60) {
        0 -> if (h == 1) "uma hora" else "$name horas"
        5 -> "$name e cinco"
        10 -> "$name e dez"
        15 -> "$name e quinze"
        20 -> "$name e vinte"
        25 -> "$name e vinte e cinco"
        30 -> "$name e meia"
        35 -> "vinte e cinco $before"
        40 -> "vinte $before"
        45 -> "quinze $before"
        50 -> "dez $before"
        else -> "cinco $before"
    }
}
