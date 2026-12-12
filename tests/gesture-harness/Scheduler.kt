package android.os
object Clock {
    var now=0L
    private data class Task(val time:Long,val job:Runnable)
    private val tasks=mutableListOf<Task>()
    fun add(job:Runnable,delay:Long){tasks.add(Task(now+delay,job))}
    fun remove(job:Runnable){tasks.removeAll{it.job===job}}
    fun advance(to:Long){while(true){val job=tasks.filter{it.time<=to}.minByOrNull{it.time}?:break;tasks.remove(job);now=job.time;job.job.run()};now=to}
    fun reset(){tasks.clear();now=0L}
}
class Looper { companion object {fun getMainLooper()=Looper()} }
class Handler(looper:Looper) {
    fun postDelayed(job:Runnable,delay:Long)=Clock.add(job,delay)
    fun removeCallbacks(job:Runnable)=Clock.remove(job)
}
