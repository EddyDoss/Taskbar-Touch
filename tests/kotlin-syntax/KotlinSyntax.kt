import com.intellij.openapi.util.Disposer
import com.intellij.psi.PsiErrorElement
import com.intellij.psi.util.PsiTreeUtil
import org.jetbrains.kotlin.cli.jvm.compiler.EnvironmentConfigFiles
import org.jetbrains.kotlin.cli.jvm.compiler.KotlinCoreEnvironment
import org.jetbrains.kotlin.config.CompilerConfiguration
import org.jetbrains.kotlin.psi.KtPsiFactory
import java.io.File
fun main(args:Array<String>) {
 val disposable=Disposer.newDisposable()
 val env=KotlinCoreEnvironment.createForProduction(disposable,CompilerConfiguration(),EnvironmentConfigFiles.JVM_CONFIG_FILES)
 val factory=KtPsiFactory(env.project,false)
 var files=0; var errors=0
 File(args[0]).walkTopDown().filter{it.extension=="kt"}.forEach{path->
   files++
   val text=path.readText();val file=factory.createFile(path.name,text)
   PsiTreeUtil.collectElementsOfType(file,PsiErrorElement::class.java).forEach{e->
     errors++;println("SYNTAX ${path}: ${text.take(e.textOffset).count{it=='\n'}+1} : ${e.errorDescription}")
   }
 }
 println("KOTLIN SYNTAX ONLY: $files files, $errors errors (not Android type checking)")
 Disposer.dispose(disposable)
 check(errors==0)
}
