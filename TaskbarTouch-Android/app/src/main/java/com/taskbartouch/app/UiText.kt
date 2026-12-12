package com.taskbartouch.app
import android.content.Context
import android.content.res.Configuration
import java.util.Locale

object UiText {
    // Android uses ICU: BOTH braces in a literal placeholder must be escaped.
    // An unescaped closing brace can throw PatternSyntaxException during onCreate.
    private val placeholder = Regex("\\{[0-9]+\\}")
    private var localized: Context? = null
    private var exact = emptyMap<String,String>()
    private var templates = emptyList<Pair<Regex,String>>()
    var language: String = "fr"
        private set
    fun init(context: Context, choice: String?) {
        val selected=choice?.takeIf { it=="fr" || it=="en" } ?: if(Locale.getDefault().language=="fr") "fr" else "en"
        language=selected
        val config=Configuration(context.resources.configuration)
        config.setLocale(Locale.forLanguageTag(selected))
        localized=context.applicationContext.createConfigurationContext(config)
        val source=localized!!.resources.getStringArray(R.array.legacy_source)
        val translated=localized!!.resources.getStringArray(R.array.legacy_translation)
        val pairs=source.zip(translated)
        exact=pairs.filterNot{it.first.contains(placeholder)}.toMap()
        // Specific labels must precede catch-all templates such as "Écran {0}".
        templates=pairs.filter{it.first.contains(placeholder)}
            .sortedByDescending { (from, _) -> placeholder.replace(from, "").length }
            .map{(from,to)->
            val pattern=from.split(placeholder).joinToString("(.*?)"){Regex.escape(it)}
            Regex("^$pattern$",RegexOption.DOT_MATCHES_ALL) to to
        }

    }
    fun get(context: Context, id: Int): String = (localized ?: context).getString(id)
    fun bridgeError(code:String,detail:String):String {
        val id=when(code) {
            "BROWSER_RECONNECTING" -> R.string.r102_reconnecting
            "BROWSER_CAPABILITIES_UNKNOWN" -> R.string.r102_caps_unknown
            "BROWSER_CAPABILITY_MISSING" -> R.string.r102_caps_missing
            "TAB_UNAVAILABLE" -> R.string.r102_tab_gone
            else -> return detail
        }
        val message=localized?.getString(id) ?: detail
        return if(code=="BROWSER_CAPABILITY_MISSING" && detail.isNotBlank()) "$message\n$detail" else message
    }
    /** Only call for UI-owned text, never for titles received from the PC. */
    fun legacy(source:String):String {
        if(language=="fr")return source
        exact[source]?.let{return it}
        for((pattern,translation) in templates){
            val match=pattern.matchEntire(source)?:continue
            var output=translation
            for(i in 1 until match.groupValues.size)output=output.replace("{${i-1}}",match.groupValues[i])
            return output
        }
        return source // Low-level Windows/COM diagnostics keep their original detail.
    }

}
