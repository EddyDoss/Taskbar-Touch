package com.taskbartouch.app
import android.app.Activity
import android.app.AlertDialog
import android.content.SharedPreferences
import android.view.Gravity
import android.view.View
import android.widget.*

/** No permanent settings in the kiosk. FR/EN resources are also used when Android follows the system locale. */
internal class SettingsPanel(private val host:Activity,private val style:UiStyle,
    private val prefs:SharedPreferences,private val callbacks:Actions) {
    interface Actions {
        fun backToKiosk();fun connect();fun forget();fun chooseFavoriteScreen()
        fun clearSessionPins();fun manageHidden();fun changedAppearance();fun showScreenMap()
        fun tutorial() {}
        fun taskbarPreference(value:Boolean?) {}
    }
    private fun s(id:Int)=UiText.get(host,id)
    fun render(root:LinearLayout,pairing:Pairing?,monitorCount:Int,pinnedCount:Int,favorite:String?) {
        val title=style.button("‹   ${s(R.string.r10_preferences)}"){callbacks.backToKiosk()}
        root.addView(title,LinearLayout.LayoutParams(-1,style.dp(56f)))
        val scroll=ScrollView(host);root.addView(scroll,LinearLayout.LayoutParams(-1,0,1f))
        val body=LinearLayout(host).apply {orientation=LinearLayout.VERTICAL;setPadding(style.dp(16f),0,style.dp(16f),style.dp(22f))};scroll.addView(body)
        fun section(id:Int){body.addView(style.label(s(id),17f,true,style.accentText).apply{setPadding(0,style.dp(18f),0,style.dp(8f))})}
        fun option(title:String,detail:String,action:()->Unit){
            val card=LinearLayout(host).apply{orientation=LinearLayout.VERTICAL;setPadding(style.dp(14f),style.dp(12f),style.dp(14f),style.dp(12f));background=style.interactive(style.rowSurface,12f,style.rowStroke);setOnClickListener{action()}}
            card.addView(style.label(title,15f,true));card.addView(style.label(detail,12f,color=style.secondary))
            body.addView(card,LinearLayout.LayoutParams(-1,-2).apply{bottomMargin=style.dp(6f)})
        }
        fun choose(title:Int,labels:List<String>,selected:(Int)->Unit){AlertDialog.Builder(host).setTitle(s(title)).setItems(labels.toTypedArray()){_,i->selected(i)}.setNegativeButton(s(R.string.r10_cancel),null).show()}
        fun toggle(key:String,default:Boolean,title:Int,detail:String){
            option(s(title),(if(prefs.getBoolean(key,default))s(R.string.r10_enabled) else s(R.string.r10_disabled))+" · "+detail){
                prefs.edit().putBoolean(key,!prefs.getBoolean(key,default)).apply();callbacks.changedAppearance()
            }
        }
        section(R.string.r10_connection)
        option(s(R.string.r10_pair),pairing?.name ?: "—"){callbacks.connect()}
        option(s(R.string.r10_forget),""){callbacks.forget()}
        section(R.string.r10_appearance)
        option(s(R.string.r10_language),UiText.language.uppercase()){
            choose(R.string.r10_language,listOf(s(R.string.r10_system),"Français","English")){i->prefs.edit().putString("language",listOf("system","fr","en")[i]).apply();UiText.init(host,prefs.getString("language","system"));callbacks.changedAppearance()}
        }
        option(s(R.string.r10_accent),prefs.getString("accent","Bleu").orEmpty()){
            val keys=listOf("Bleu","Vert","Orange","Violet","Rose")
            choose(R.string.r10_accent,if(UiText.language=="fr")keys else listOf("Blue","Green","Orange","Purple","Pink")){i->prefs.edit().putString("accent",keys[i]).apply();callbacks.changedAppearance()}
        }
        option(s(R.string.r10_theme),s(if(prefs.getBoolean("light",false))R.string.r10_light else R.string.r10_dark)){
            prefs.edit().putBoolean("light",!prefs.getBoolean("light",false)).apply();callbacks.changedAppearance()
        }
        toggle("reduce_motion",false,R.string.r101_motion,s(R.string.r101_motion_hint))
        toggle("solid_surfaces",false,R.string.r101_solid,s(R.string.r101_solid_hint))
        option(s(R.string.r10_density),prefs.getString("density","auto").orEmpty()){
            choose(R.string.r10_density,listOf(s(R.string.r10_auto),s(R.string.r10_comfortable),s(R.string.r10_dense))){i->prefs.edit().putString("density",listOf("auto","confort","dense")[i]).apply();callbacks.changedAppearance()}
        }
        section(R.string.r10_gestures)
        body.addView(style.label(s(R.string.r102_swipe_hint),12f,color=style.secondary))
        option(s(R.string.r10_screens),favorite ?: s(R.string.r10_none_favorite)){callbacks.chooseFavoriteScreen()}
        option(s(R.string.r10_map),"$monitorCount"){callbacks.showScreenMap()}
        option(s(R.string.r10_tap_mode),s(if(prefs.getString("tap_mode","standard")=="direct")R.string.r10_direct else R.string.r10_standard)){
            choose(R.string.r10_tap_mode,listOf(s(R.string.r10_standard),s(R.string.r10_direct))){i->prefs.edit().putString("tap_mode",if(i==0)"standard" else "direct").apply();callbacks.changedAppearance()}
        }
        option(s(R.string.r10_spatial),s(if(prefs.getBoolean("spatial_targets",true))R.string.r10_spatial else R.string.r10_aligned)){
            prefs.edit().putBoolean("spatial_targets",!prefs.getBoolean("spatial_targets",true)).apply();callbacks.changedAppearance()
        }
        section(R.string.r10_secondary)
        toggle("show_windows_pins",false,R.string.r10_show_pins,s(R.string.r10_pin_limit))
        toggle("remote_power",true,R.string.r102_power_title,s(R.string.r102_power_hint))
        option(s(R.string.r10_commands),s(R.string.r10_remote)){
            val commands=RemotePanel.commandIds.keys.toList();val active=prefs.getString("remote_commands",null)?.split(",")?.toSet()?:commands.toSet()
            val checked=commands.map {it in active}.toBooleanArray()
            AlertDialog.Builder(host).setTitle(s(R.string.r10_commands)).setMultiChoiceItems(commands.map{s(RemotePanel.commandIds.getValue(it))}.toTypedArray(),checked){_,i,on->checked[i]=on}
                .setPositiveButton("OK"){_,_->prefs.edit().putString("remote_commands",commands.filterIndexed{i,_->checked[i]}.joinToString(",")).apply()}.setNegativeButton(s(R.string.r10_cancel),null).show()
        }
        option(s(R.string.r10_timeout),"${prefs.getInt("idle_seconds",10)} s"){
            choose(R.string.r10_timeout,listOf("10 s","20 s","30 s","60 s")){i->prefs.edit().putInt("idle_seconds",listOf(10,20,30,60)[i]).apply();callbacks.changedAppearance()}
        }
        val hide=PcPreferences(prefs).autoHide(pairing)
        option(s(R.string.r10_autohide),s(when(hide){true->R.string.r10_autohide_on;false->R.string.r10_autohide_off;null->R.string.r10_autohide_follow})){
            AlertDialog.Builder(host).setTitle(s(R.string.r10_autohide)).setMessage(s(R.string.r10_autohide_hint))
                .setPositiveButton(s(R.string.r10_autohide_on)){_,_->callbacks.taskbarPreference(true)}
                .setNegativeButton(s(R.string.r10_autohide_off)){_,_->callbacks.taskbarPreference(false)}
                .setNeutralButton(s(R.string.r10_autohide_follow)){_,_->callbacks.taskbarPreference(null)}.show()
        }
        section(R.string.r10_session)
        option(s(R.string.r10_session_pins),"$pinnedCount"){callbacks.clearSessionPins()}
        option(s(R.string.r10_hidden),""){callbacks.manageHidden()}
        toggle("keep_awake",true,R.string.r10_keep_awake,"")
        section(R.string.r10_help)
        option(s(R.string.r10_tutorial),s(R.string.r10_simulation)){callbacks.tutorial()}
        body.addView(style.label(s(R.string.r10_about),12f,color=style.secondary))
        body.addView(style.button(s(R.string.r10_back)){callbacks.backToKiosk()})
    }
}
