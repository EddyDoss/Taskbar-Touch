package android.content.res
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import com.taskbartouch.app.R
/** Reads the real XML catalog; only the resource-container API is simulated. */
class Resources(val root: File, val configuration: Configuration = Configuration()) {
    fun getStringArray(id: Int): Array<String> {
        val name=if(id==R.array.legacy_source) "legacy_source" else "legacy_translation"
        val folder=if(id==R.array.legacy_source || configuration.selectedLocale.language=="fr") "values" else "values-en"
        val doc=DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(File(root,"$folder/legacy_strings.xml"))
        val arrays=doc.getElementsByTagName("string-array")
        for(i in 0 until arrays.length) {
            val node=arrays.item(i) as org.w3c.dom.Element
            if(node.getAttribute("name")!=name)continue
            val items=node.getElementsByTagName("item")
            return Array(items.length){j->items.item(j).textContent
                .replace("\\'", "'").replace("\\n", "\n").replace("\\\"", "\"")}
        }
        error("Missing string-array $name")
    }
    fun getString(id: Int): String = when(id){
        R.string.example->if(configuration.selectedLocale.language=="fr")"Exemple" else "Example"
        else->{
            val name=when(id){4->"r102_reconnecting";5->"r102_caps_unknown";6->"r102_caps_missing";7->"r102_tab_gone";else->error("Missing string")}
            val folder=if(configuration.selectedLocale.language=="fr")"values" else "values-en"
            val doc=DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(File(root,"$folder/r102_strings.xml"))
            val strings=doc.getElementsByTagName("string")
            (0 until strings.length).map{strings.item(it) as org.w3c.dom.Element}
                .first{it.getAttribute("name")==name}.textContent.replace("\\'", "'")
        }
    }
}
