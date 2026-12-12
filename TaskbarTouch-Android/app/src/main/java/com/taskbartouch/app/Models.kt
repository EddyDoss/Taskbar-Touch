package com.taskbartouch.app

import org.json.JSONObject

// Android interface models: the agent is authoritative for action definitions.
data class FoundPc(val host: String, val port: Int, val advertisedName: String)
data class Pairing(val host: String, val port: Int, val fingerprint: String, val deviceId: String,
                   val token: String, val name: String)
data class RemoteTile(val id: String, val tab: String, val label: String, val icon: String,
                      val action: String, val preview: String, val requireConfirm: Boolean) {
    companion object {
        fun fromJson(o: JSONObject) = RemoteTile(o.getString("id"), o.getString("tab"),
            o.getString("label"), o.optString("icon", "star"), o.optString("action", "shortcut"),
            o.optString("preview", ""), o.optBoolean("requireConfirm", false))
    }
}

