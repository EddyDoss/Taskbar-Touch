package com.taskbartouch.app

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.view.Gravity
import android.view.View
import android.widget.TextView
import kotlin.math.roundToInt

/** Tinted, readable surfaces. Background translucency only: text/icons never inherit a permanent alpha. */
class UiStyle(private val c: Context, val accent: Int, val light: Boolean = false,
              val solid: Boolean = c.getSharedPreferences("taskbar_touch_settings_v1",Context.MODE_PRIVATE).getBoolean("solid_surfaces",false)) {
    private val palette=DesignTokens.palette(accent,light,solid)
    val bg=palette.bg
    val surface=palette.surface
    val surfaceRaised=palette.raised
    val outline=palette.stroke
    val outlineSoft=alpha(palette.stroke,if(solid)100 else 82)
    val text=palette.text
    val secondary=palette.secondary
    val onAccent=DesignTokens.onAccent(accent)
    val accentText=DesignTokens.accentText(accent,light)
    val accentSoft=DesignTokens.blend(surface,accent,0.22f)
    val rowSurface=palette.row
    val rowSurfaceSelected=palette.selected
    val rowStroke=palette.stroke
    fun dp(v: Float)=(c.resources.displayMetrics.density*v).roundToInt()
    fun alpha(color: Int, percent: Int): Int = (color and 0xFFFFFF) or ((255*percent.coerceIn(0,100)/100) shl 24)
    fun backdrop()=GradientDrawable(GradientDrawable.Orientation.TL_BR,intArrayOf(bg,palette.bgEnd,bg))
    fun round(color: Int,radius: Float=12f,stroke: Int?=null)=GradientDrawable().apply {
        setColor(color);cornerRadius=dp(radius).toFloat();if(stroke!=null)setStroke(dp(1f),stroke)
    }
    fun panel(color: Int=surface,radius: Float=DesignTokens.RADIUS_DP,stroke: Int?=outlineSoft)=
        GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,intArrayOf(
            DesignTokens.blend(color,if(light)Color.WHITE else accent,if(light)0.12f else 0.035f,color ushr 24),color)).apply {
            cornerRadius=dp(radius).toFloat();if(stroke!=null)setStroke(dp(1f),stroke)
        }
    fun interactive(color: Int,radius: Float=12f,stroke: Int?=null): android.graphics.drawable.Drawable =
        RippleDrawable(ColorStateList.valueOf(alpha(accent,if(light)15 else 22)),panel(color,radius,stroke),round(Color.WHITE,radius))
    fun label(value: String,size: Float=14f,bold: Boolean=false,color: Int=text)=TextView(c).apply {
        text=value;textSize=size;setTextColor(color);gravity=Gravity.CENTER_VERTICAL
        typeface=Typeface.create(if(bold)"sans-serif-medium" else "sans-serif",Typeface.NORMAL)
        includeFontPadding=false
    }
    fun button(value: String,handler: () -> Unit)=label(UiText.legacy(value),14f,true).apply {
        gravity=Gravity.CENTER;setPadding(dp(14f),dp(13f),dp(14f),dp(13f));minHeight=dp(48f)
        background=interactive(rowSurface,14f,rowStroke);isClickable=true;isFocusable=true
        setOnClickListener{handler()}
    }
    fun glassButton(value: String,handler: () -> Unit)=button(value,handler).apply {
        background=interactive(accent,14f,alpha(accent,90));setTextColor(onAccent)
    }
    fun gap(width: Int=0,height: Int=0)=View(c).apply {
        layoutParams=android.widget.LinearLayout.LayoutParams(dp(width.toFloat()),dp(height.toFloat()))
    }
    fun iconButton(icon: Int,description: String,action: () -> Unit): android.widget.FrameLayout = android.widget.FrameLayout(c).apply {
        contentDescription=description;isFocusable=true
        background=interactive(rowSurface,12f,outlineSoft)
        addView(android.widget.ImageView(c).apply {setImageResource(icon);imageTintList=ColorStateList.valueOf(text);importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_NO},
            android.widget.FrameLayout.LayoutParams(dp(22f),dp(22f),Gravity.CENTER))
        setOnClickListener{action()}
    }
    fun commandTile(icon: Int,title: String,action: () -> Unit): android.widget.LinearLayout = android.widget.LinearLayout(c).apply {
        orientation=android.widget.LinearLayout.VERTICAL;gravity=Gravity.CENTER;isFocusable=true;contentDescription=title
        setPadding(dp(6f),dp(10f),dp(6f),dp(10f));background=interactive(rowSurface,16f,rowStroke)
        addView(android.widget.ImageView(c).apply {setImageResource(icon);imageTintList=ColorStateList.valueOf(text);importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_NO},
            android.widget.LinearLayout.LayoutParams(dp(27f),dp(27f)).apply {bottomMargin=dp(7f)})
        addView(label(title,12f,true).apply {gravity=Gravity.CENTER;maxLines=2;ellipsize=android.text.TextUtils.TruncateAt.END})
        setOnClickListener{action()}
    }
    fun parseAccent(choice: String)=DesignTokens.accent(choice)
}
