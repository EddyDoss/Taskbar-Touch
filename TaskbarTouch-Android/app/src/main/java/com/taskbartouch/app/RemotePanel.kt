package com.taskbartouch.app
import android.app.AlertDialog
import android.content.Context
import android.content.SharedPreferences
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.widget.*
import org.json.JSONObject
import java.util.concurrent.Executors

internal class RemotePanel(context: Context, private val style: UiStyle, private val prefs:SharedPreferences,
    private val pairing: Pairing, private val target:TaskWindow?, private val onLayout:(TaskWindow,String)->Unit):
    InactivityDialog(context,prefs.getInt("idle_seconds",10).coerceIn(5,60)*1000L) {
    private val io=Executors.newSingleThreadExecutor()
    private val ui=Handler(Looper.getMainLooper())
    private var alive=true
    private var sliding=false
    private var readBusy=false
    private var powerBusy=false
    private var confirmation:AlertDialog?=null
    private val volume=SeekBar(context).apply {max=100;isEnabled=false}
    private val level=style.label("…",17f,true)
    private val mute=style.button(UiText.get(context,R.string.r10_mute)){}
    private var muted=false
    private fun s(id:Int)=UiText.get(context,id)
    private val ticker=object:Runnable {
        override fun run(){ if(alive){ readAudio();ui.postDelayed(this,2000L) } }
    }
    init {
        val body=LinearLayout(context).apply {orientation=LinearLayout.VERTICAL;setPadding(style.dp(16f),style.dp(16f),style.dp(16f),style.dp(20f));background=style.panel(style.surface,24f,style.rowStroke)}
        val handle=style.label("⌄     ${s(R.string.r10_remote)}",21f,true).apply {gravity=Gravity.CENTER;setPadding(0,style.dp(12f),0,style.dp(12f))}
        handle.setOnClickListener {dismiss()};closingHandle(handle);body.addView(handle)
        body.addView(style.label(pairing.name,13f,color=style.secondary))
        body.addView(style.label(s(R.string.r10_remote_hint),12f,color=style.secondary))
        val scroll=ScrollView(context);body.addView(scroll,LinearLayout.LayoutParams(-1,0,1f))
        val content=LinearLayout(context).apply {orientation=LinearLayout.VERTICAL};scroll.addView(content)
        fun section(text:String){content.addView(style.label(text,16f,true,style.accentText).apply {setPadding(0,style.dp(18f),0,style.dp(8f))})}
        section(s(R.string.r10_remote))
        val defaults=commandIds.keys.toList()
        val chosen=prefs.getString("remote_commands",null)?.split(",")?.filter { it in commandIds } ?: defaults
        for(chunk in chosen.chunked(3)) {
            val row=LinearLayout(context)
            chunk.forEach { cmd ->
                row.addView(style.commandTile(commandIcon(cmd),s(commandIds.getValue(cmd))){ send(cmd) },LinearLayout.LayoutParams(0,style.dp(86f),1f).apply {setMargins(style.dp(3f),style.dp(3f),style.dp(3f),style.dp(3f))})
            }
            repeat(3-chunk.size){row.addView(android.view.View(context),LinearLayout.LayoutParams(0,1,1f))}
            content.addView(row)
        }
        section(s(R.string.r10_volume))
        val audioCard=LinearLayout(context).apply {orientation=LinearLayout.VERTICAL;setPadding(style.dp(16f),style.dp(14f),style.dp(16f),style.dp(12f));background=style.panel(style.rowSurface,18f,style.rowStroke)}
        audioCard.addView(level);audioCard.addView(volume);content.addView(audioCard)
        volume.progressTintList=android.content.res.ColorStateList.valueOf(style.accent)
        volume.thumbTintList=android.content.res.ColorStateList.valueOf(style.accent)
        volume.progressBackgroundTintList=android.content.res.ColorStateList.valueOf(style.rowStroke)
        mute.isEnabled=false;mute.setOnClickListener { setAudio(JSONObject().put("muted",!muted)) };audioCard.addView(mute)
        volume.setOnSeekBarChangeListener(object:SeekBar.OnSeekBarChangeListener {
            override fun onStartTrackingTouch(b:SeekBar?){sliding=true}
            override fun onProgressChanged(b:SeekBar?,value:Int,user:Boolean){if(user)level.text="$value %"}
            override fun onStopTrackingTouch(b:SeekBar?){sliding=false;setAudio(JSONObject().put("volume",volume.progress))}
        })
        section(s(R.string.r10_layout_target))
        content.addView(style.label(target?.title ?: s(R.string.r10_no_target),13f,color=style.secondary))
        if(target!=null)content.addView(LayoutButtonsView(context,style,48){onLayout(target,it)})

        if(prefs.getBoolean("remote_power",true)) {
            section(s(R.string.r102_power_title))
            content.addView(style.label(s(R.string.r102_power_hint),12f,color=style.secondary))
            val power=LinearLayout(context)
            listOf(Triple("shutdown",R.string.r102_shutdown,R.drawable.ui_power),
                Triple("restart",R.string.r102_restart,R.drawable.ui_restart),
                Triple("logoff",R.string.r102_logoff,R.drawable.ui_signout)).forEach { (command,title,icon) ->
                power.addView(style.commandTile(icon,s(title)){preparePower(command,title)},
                    LinearLayout.LayoutParams(0,style.dp(90f),1f).apply {setMargins(style.dp(3f),style.dp(8f),style.dp(3f),style.dp(3f))})
            }
            content.addView(power)
        }
        body.addView(style.button(s(R.string.r10_back)){dismiss()})
        setSheetContent(body)
    }
    override fun show(){super.show();ui.post(ticker)}
    private fun report(text:String){if(alive)Toast.makeText(context,text,Toast.LENGTH_LONG).show()}
    private fun send(command:String){
        if(!alive)return
        io.execute {try {val r=NetworkClient.remote(pairing,command);ui.post {if(!r.optBoolean("success"))report(r.optString("message",s(R.string.r10_unknown_failure)))}}
            catch(ex:Exception){ui.post {report(ex.message.orEmpty())}}}
    }
    private fun readAudio(){
        if(readBusy || !alive || sliding)return
        readBusy=true
        io.execute {try {val state=NetworkClient.readR10(pairing,"remote/state").optJSONObject("audio")
            ui.post {readBusy=false;if(alive && !sliding)applyAudio(state)}}
            catch(_:Exception){ui.post{readBusy=false;if(alive)applyAudio(null)}}}
    }
    private fun applyAudio(state:JSONObject?){
        val ok=state?.optBoolean("available")==true
        volume.isEnabled=ok;mute.isEnabled=ok
        if(!ok){level.text=s(R.string.r10_audio_unavailable);return}
        volume.progress=state!!.optInt("volume",0).coerceIn(0,100);level.text="${volume.progress} %"
        muted=state.optBoolean("muted",false);mute.text=s(if(muted)R.string.r10_unmute else R.string.r10_mute)
    }
    private fun setAudio(payload:JSONObject){
        if(!alive)return
        io.execute {try {val response=NetworkClient.postR10(pairing,"remote/audio",payload)
            ui.post {if(alive)applyAudio(response.optJSONObject("state"))}}
            catch(ex:Exception){ui.post {report(ex.message.orEmpty())}}}
    }
    private fun powerMessage(result:JSONObject):String = s(when(result.optString("code")) {
        "POWER_REQUESTED" -> R.string.r102_power_requested
        "POWER_CONFIRMATION_EXPIRED" -> R.string.r102_power_expired
        "POWER_PERMISSION_DENIED" -> R.string.r102_power_permission
        "POWER_BUSY" -> R.string.r102_power_busy
        else -> R.string.r102_power_refused
    })
    private fun preparePower(command:String,title:Int) {
        if(!alive || powerBusy)return
        powerBusy=true;pauseTimeout()
        io.execute {
            try {
                val response=NetworkClient.postR10(pairing,"remote/power/prepare",JSONObject().put("command",command))
                ui.post {
                    if(!alive)return@post
                    if(!response.optBoolean("success") || response.isNull("nonce")) {
                        powerBusy=false;resumeTimeout();report(powerMessage(response));return@post
                    }
                    showPowerConfirmation(command,title,response.getString("nonce"))
                }
            }catch(ex:Exception){ui.post {powerBusy=false;resumeTimeout();report(s(R.string.r102_power_unavailable))}}
        }
    }
    private fun showPowerConfirmation(command:String,title:Int,nonce:String) {
        var submitted=false
        val dialog=AlertDialog.Builder(context).setTitle(s(title)+" — "+pairing.name)
            .setMessage(s(R.string.r102_power_confirm))
            .setNegativeButton(s(R.string.r10_cancel),null)
            .setPositiveButton(s(title)){_,_->
                if(alive) {
                    submitted=true
                    io.execute {
                        try {
                            val response=NetworkClient.postR10(pairing,"remote/power/confirm",JSONObject().put("command",command).put("nonce",nonce))
                            ui.post {powerBusy=false;report(powerMessage(response));if(response.optBoolean("success"))dismiss()}
                        }catch(ex:Exception){ui.post {powerBusy=false;report(s(R.string.r102_power_uncertain))}}
                    }
                }
            }.create()
        val expiry=Runnable {if(dialog.isShowing){dialog.dismiss();report(s(R.string.r102_power_expired))}}
        dialog.setOnDismissListener {
            ui.removeCallbacks(expiry);confirmation=null;resumeTimeout()
            if(!submitted)powerBusy=false
        }
        confirmation=dialog
        dialog.show()
        // Do not leave an old, destructive confirmation indefinitely on screen.
        ui.postDelayed(expiry,25_000L)
    }
    override fun dismiss(){
        alive=false;confirmation?.dismiss();confirmation=null
        ui.removeCallbacksAndMessages(null);io.shutdownNow();super.dismiss()
    }
    private fun commandIcon(cmd: String)=when(cmd) {
        "start"->R.drawable.ui_start;"desktop","display"->R.drawable.ui_monitor;"previous"->R.drawable.ui_previous
        "media-previous"->R.drawable.ui_media_previous;"media-play"->R.drawable.ui_media_play;"media-next"->R.drawable.ui_media_next
        "wifi"->R.drawable.ui_wifi;"bluetooth"->R.drawable.ui_bluetooth;"sound"->R.drawable.ui_sound
        else->R.drawable.ui_settings
    }
    companion object {
        val commandIds=linkedMapOf("start" to R.string.r10_start,"desktop" to R.string.r10_desktop,"previous" to R.string.r10_previous,
            "media-previous" to R.string.r10_media_previous,"media-play" to R.string.r10_media_play,"media-next" to R.string.r10_media_next,
            "settings" to R.string.r10_settings,"wifi" to R.string.r10_wifi,"bluetooth" to R.string.r10_bluetooth,
            "sound" to R.string.r10_sound,"display" to R.string.r10_display)
    }
}
