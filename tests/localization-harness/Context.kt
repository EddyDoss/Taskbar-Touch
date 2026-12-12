package android.content
import android.content.res.Configuration
import android.content.res.Resources
/** A test double, not proof of Activity startup on a physical phone. */
class Context(val resources: Resources) {
    val applicationContext: Context get()=this
    fun createConfigurationContext(config: Configuration)=Context(Resources(resources.root,config))
    fun getString(id: Int): String=resources.getString(id)
}
