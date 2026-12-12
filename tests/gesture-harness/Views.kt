package android.view
import android.os.Clock
class Metrics{val density=1f}
class Resources{val displayMetrics=Metrics()}
class Context
class Parent{fun requestDisallowInterceptTouchEvent(value:Boolean){}}
class Animator{fun cancel(){}}
open class View {
    val context=Context();val resources=Resources();val parent=Parent()
    var width=300;var alpha=1f;var translationX=0f;var visibility=VISIBLE
    var isPressed=false;var isClickable=false;var isLongClickable=false
    private val tags=mutableMapOf<Int,Any?>();private var touch:((View,MotionEvent)->Boolean)?=null
    private var click:((View)->Unit)?=null
    fun setTag(id:Int,value:Any?){tags[id]=value};fun getTag(id:Int)=tags[id]
    fun setOnClickListener(block:(View)->Unit){click=block}
    fun setOnTouchListener(block:(View,MotionEvent)->Boolean){touch=block}
    fun send(action:Int,x:Float=20f,y:Float=20f,time:Long=Clock.now){Clock.advance(time);touch?.invoke(this,MotionEvent(action,x,y,time))}
    fun performHapticFeedback(kind:Int)=true
    fun drawableHotspotChanged(x:Float,y:Float){}
    fun postDelayed(job:Runnable,delay:Long)=Clock.add(job,delay)
    fun removeCallbacks(job:Runnable)=Clock.remove(job)
    fun animate()=Animator()
    companion object{const val VISIBLE=0;const val INVISIBLE=4}
}
class MotionEvent(val actionMasked:Int,val rawX:Float,val rawY:Float,val eventTime:Long){
    val x get()=rawX;val y get()=rawY
    companion object{const val ACTION_DOWN=0;const val ACTION_UP=1;const val ACTION_MOVE=2;const val ACTION_CANCEL=3;const val ACTION_POINTER_DOWN=5}
}
object HapticFeedbackConstants{const val LONG_PRESS=0;const val VIRTUAL_KEY=1}
class ViewConfiguration{val scaledTouchSlop=8
    companion object{fun get(context:Context)=ViewConfiguration();fun getDoubleTapTimeout()=300;fun getLongPressTimeout()=500}}
