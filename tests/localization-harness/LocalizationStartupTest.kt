package com.taskbartouch.app
import java.io.File
import java.util.Locale
import android.content.Context
import android.content.res.Configuration
import android.content.res.Resources

fun main(args: Array<String>) {
    val context=Context(Resources(File(args.single())))
    val source=context.resources.getStringArray(R.array.legacy_source)
    val config=Configuration().apply{setLocale(Locale.ENGLISH)}
    val target=context.createConfigurationContext(config).resources.getStringArray(R.array.legacy_translation)
    check(source.size==target.size && source.isNotEmpty())
    val placeholder=Regex("\\{([0-9]+)\\}")
    fun sample(value: String)=placeholder.replace(value){m->"value_${m.groupValues[1]}"}
    UiText.init(context,"fr")
    for(entry in source)check(UiText.legacy(sample(entry))==sample(entry))
    check(UiText.get(context,R.string.example)=="Exemple")
    check(UiText.bridgeError("BROWSER_RECONNECTING","raw").contains("reconnecte"))
    UiText.init(context,"en")
    for((from,to) in source.zip(target)) {
        val actual=UiText.legacy(sample(from));val expected=sample(to)
        check(actual==expected){"Translation failed: $from\nEXPECTED $expected\nACTUAL $actual"}
    }
    check(UiText.get(context,R.string.example)=="Example")
    check(UiText.bridgeError("BROWSER_RECONNECTING","raw").contains("reconnect",ignoreCase=true))
    check(UiText.bridgeError("BROWSER_CAPABILITY_MISSING","chrome v0.4.2").contains("chrome v0.4.2"))
    check(UiText.bridgeError("BROWSER_CAPABILITIES_UNKNOWN","raw")!="raw")
    check(UiText.bridgeError("TAB_UNAVAILABLE","raw")!="raw")
    check(UiText.bridgeError("SOME_NATIVE_DETAIL","unchanged")=="unchanged")
    val untouched="Unknown {not_a_placeholder} [title] \\ path"
    check(UiText.legacy(untouched)==untouched)
    UiText.init(context,"fr");check(UiText.legacy(sample(source.first()))==sample(source.first()))
    val oldLocale=Locale.getDefault()
    try {
        Locale.setDefault(Locale.FRENCH);UiText.init(context,"system");check(UiText.language=="fr")
        Locale.setDefault(Locale.GERMAN);UiText.init(context,null);check(UiText.language=="en")
    } finally {Locale.setDefault(oldLocale)}
    println("PASS: UiText production init FR/EN; ${source.size} real entries per language; language switch; default locale; unknown-text fallback.")
    println("Android resources/context simulated. ICU syntax is checked separately. No APK startup certified.")
}
