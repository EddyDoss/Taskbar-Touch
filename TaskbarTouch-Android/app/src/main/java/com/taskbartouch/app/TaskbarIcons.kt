package com.taskbartouch.app

import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Typeface
import android.util.Base64
import android.util.LruCache
import android.view.Gravity
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView

/** Icônes natives Windows et favicons Chromium ; sans miniatures des fenêtres. */
internal class TaskbarIcons(private val context: Context) {
    private val cache = LruCache<String, android.graphics.Bitmap>(48)

    private fun fallbackColor(app: String): Int {
        if (AppIdentity.isPwa(app)) {
            return when (AppIdentity.pwaBrowser(app)) {
                "edge" -> 0xFF14A5A4.toInt()
                else -> 0xFF2879CF.toInt()
            }
        }
        return when (AppIdentity.groupKey(app)) {
            "chrome", "google chrome" -> 0xFF2879CF.toInt()
            "outlook", "olk" -> 0xFF2675BB.toInt()
            "excel" -> 0xFF228B5A.toInt()
            "word", "winword", "microsoft word" -> 0xFF347BC0.toInt()
            "teams", "ms-teams" -> 0xFF655CC2.toInt()
            "edge", "msedge", "microsoft edge" -> 0xFF14A5A4.toInt()
            "powerpoint" -> 0xFFC65C37.toInt()
            else -> 0xFF486E99.toInt()
        }
    }
    private fun fallbackLetter(app: String): String {
        if (AppIdentity.isPwa(app)) return AppIdentity.displayName(app).take(1).uppercase().ifEmpty { "•" }
        return when (AppIdentity.groupKey(app)) {
            "chrome", "google chrome" -> "C"
            "outlook", "olk" -> "O"
            "excel" -> "X"
            "word", "winword", "microsoft word" -> "W"
            "teams", "ms-teams" -> "T"
            "edge", "msedge", "microsoft edge" -> "E"
            "explorer", "explorateur" -> "▣"
            "powershell", "terminal" -> ">_"
            else -> AppIdentity.displayName(app).take(1).uppercase().ifEmpty { "•" }
        }
    }
    fun create(row: TaskRow, size: Int, style: UiStyle): View {
        if(row.groupKey==R10Policy.PIN_GROUP) return style.label("▦",size*0.7f,true,style.accentText).apply {
            gravity=Gravity.CENTER
            contentDescription=UiText.get(context,R.string.r10_closed_pins)
            layoutParams=LinearLayout.LayoutParams(style.dp(size.toFloat()),style.dp(size.toFloat()))
        }

        // Le PNG de groupRepresentative peut être celui de ChatGPT/Odoo (PWA).
        // Un groupe Chrome/Edge porte TOUJOURS la marque de son navigateur.
        val groupDrawable = when {
            // L'Explorateur reste le dossier jaune, même quand la fenêtre active
            // est une fenêtre de copie/progression dotée d'une autre icône.
            row.groupKey == "explorer" || (row.item != null && row.item.groupKey == "explorer") ->
                R.drawable.taskbar_brand_explorer
            row.isGroup -> when (AppIdentity.fixedGroupBrand(row.groupKey)) {
                "chrome" -> R.drawable.taskbar_brand_chrome
                "edge" -> R.drawable.taskbar_brand_edge
                else -> null
            }
            else -> null
        }
        if (groupDrawable != null) return ImageView(context).apply {
            setImageResource(groupDrawable)
            scaleType = ImageView.ScaleType.FIT_CENTER
            contentDescription = "Icône ${row.groupName}"
            layoutParams = LinearLayout.LayoutParams(style.dp(size.toFloat()), style.dp(size.toFloat()))
        }
        val w = row.item ?: row.groupRepresentative
        val base64 = w?.iconPngBase64
        if (!base64.isNullOrEmpty() && base64.length <= 70_000) {
            // Même taille de PNG ne signifie pas même contenu : la clé inclut son empreinte.
            val key = "${w.id}:${base64.hashCode()}"
            val bmp = cache.get(key) ?: try {
                val bytes = Base64.decode(base64, Base64.DEFAULT)
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.also { cache.put(key, it) }
            } catch (_: Exception) { null }
            if (bmp != null) return ImageView(context).apply {
                setImageBitmap(bmp)
                scaleType = ImageView.ScaleType.FIT_CENTER
                contentDescription = "Icône ${w.application}"
                layoutParams = LinearLayout.LayoutParams(style.dp(size.toFloat()), style.dp(size.toFloat()))
            }
        }
        return TextView(context).apply {
            text = fallbackLetter(w?.application ?: "Application")
            setTextColor(Color.WHITE)
            textSize = if (size >= 43) 24f else 19f
            setTypeface(Typeface.DEFAULT, Typeface.BOLD)
            gravity = Gravity.CENTER
            background = style.round(fallbackColor(w?.application ?: ""), 10f)
            contentDescription = "${w?.application ?: "Application"} (icône indisponible)"
            layoutParams = LinearLayout.LayoutParams(style.dp(size.toFloat()), style.dp(size.toFloat()))
        }
    }
}
