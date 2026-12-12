package com.taskbartouch.app

import kotlin.math.pow

/** Pure color and motion policy. Shared values are mirrored in AgentVisuals.cs and popup.css. */
object DesignTokens {
    const val RADIUS_DP = 18f
    const val REVEAL_MS = 170L
    const val RETURN_MS = 190L
    const val PANEL_MS = 230L
    fun accent(name: String): Int = when (name) {
        "Vert" -> 0xFF26CF8B.toInt()
        "Orange" -> 0xFFF79A3E.toInt()
        "Violet" -> 0xFFA771FF.toInt()
        "Rose" -> 0xFFEC5B99.toInt()
        else -> 0xFF2C91FF.toInt()
    }
    fun blend(a: Int, b: Int, amount: Float, opacity: Int = 255): Int {
        val t=amount.coerceIn(0f,1f)
        fun channel(shift: Int) = (((a ushr shift and 255)*(1f-t)+(b ushr shift and 255)*t)+0.5f).toInt()
        return (opacity.coerceIn(0,255) shl 24) or (channel(16) shl 16) or (channel(8) shl 8) or channel(0)
    }
    fun composite(fg: Int, bg: Int): Int = blend(bg, fg, (fg ushr 24 and 255)/255f)
    private fun luminance(c: Int): Double {
        fun channel(s: Int): Double { val v=(c ushr s and 255)/255.0;return if(v<=0.04045)v/12.92 else ((v+0.055)/1.055).pow(2.4) }
        return 0.2126*channel(16)+0.7152*channel(8)+0.0722*channel(0)
    }
    fun contrast(a: Int,b: Int): Double { val x=luminance(a)+0.05;val y=luminance(b)+0.05;return maxOf(x,y)/minOf(x,y) }
    fun onAccent(accent: Int): Int = if(contrast(0xFFFFFFFF.toInt(),accent)>=4.5)0xFFFFFFFF.toInt() else 0xFF07121F.toInt()
    /** Accent-colored headings must also be readable with light orange/green themes. */
    fun accentText(accent: Int,light: Boolean): Int {
        val p=palette(accent,light)
        val backgrounds=listOf(false,true).flatMap { solid ->
            val colors=palette(accent,light,solid)
            listOf(colors.bg,colors.bgEnd).flatMap { bg ->
                listOf(colors.row,colors.selected,colors.surface,colors.raised).map { composite(it,bg) }
            }
        }
        val target=if(light)0xFF07121F.toInt() else 0xFFFFFFFF.toInt()
        for(step in 0..100) {
            val candidate=blend(accent,target,step/100f)
            if(backgrounds.all{contrast(candidate,it)>=4.6})return candidate
        }
        return p.text
    }
    data class Palette(val bg: Int,val bgEnd: Int,val surface: Int,val raised: Int,val row: Int,
        val selected: Int,val stroke: Int,val text: Int,val secondary: Int)
    fun palette(accent: Int,light: Boolean,solid: Boolean=false): Palette {
        val bg=if(light)0xFFF1F5FA.toInt() else 0xFF07121F.toInt()
        val raised=if(light)0xFFFFFFFF.toInt() else 0xFF182B43.toInt()
        val base=blend(raised,accent,if(light)0.05f else 0.09f)
        return Palette(bg,blend(bg,accent,if(light)0.045f else 0.055f),
            blend(base,bg,0.20f),raised,
            blend(base,accent,0f,if(solid)255 else if(light)235 else 231),
            blend(base,accent,if(light)0.12f else 0.18f,if(solid)255 else 245),
            blend(if(light)0xFFB9C9DC.toInt() else 0xFF34516F.toInt(),accent,0.23f),
            if(light)0xFF13243A.toInt() else 0xFFF2F7FC.toInt(),
            if(light)0xFF4B6079.toInt() else 0xFFB4C9DF.toInt())
    }
}
