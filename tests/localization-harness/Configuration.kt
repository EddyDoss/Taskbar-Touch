package android.content.res
import java.util.Locale
/** Test double only; this is not an Android runtime. */
class Configuration() {
    var selectedLocale: Locale = Locale.getDefault()
    constructor(other: Configuration): this() { selectedLocale=other.selectedLocale }
    fun setLocale(locale: Locale) { selectedLocale=locale }
}
