package com.taskbartouch.app
import android.content.SharedPreferences

/** Preferences scoped to a certificate identity, never an IP address or a stale monitor geometry. */
class PcPreferences(private val prefs: SharedPreferences) {
    private fun key(pc: Pairing?, field: String) = "pc_${R10Policy.computerKey(pc?.fingerprint.orEmpty())}_$field"
    fun favorite(pc: Pairing?): String? {
        if (pc == null) return null
        val k = key(pc,"favorite")
        if (!prefs.contains(k)) {
            // One-time migration from R9.x, preserving the user's choice.
            val legacy = prefs.getString("favorite_screen", null).orEmpty()
            prefs.edit().putString(k,legacy).remove("favorite_screen").apply()
        }
        return prefs.getString(k, "")?.takeIf { it.isNotBlank() }
    }
    fun favorite(pc: Pairing?, id: String?) { prefs.edit().putString(key(pc,"favorite"),id.orEmpty()).apply() }
    fun autoHide(pc: Pairing?): Boolean? = if (prefs.contains(key(pc,"autohide"))) prefs.getBoolean(key(pc,"autohide"),false) else null
    fun autoHide(pc: Pairing?, value: Boolean?) {
        val edit = prefs.edit()
        if(value == null) edit.remove(key(pc,"autohide")) else edit.putBoolean(key(pc,"autohide"),value)
        edit.apply()
    }
}
