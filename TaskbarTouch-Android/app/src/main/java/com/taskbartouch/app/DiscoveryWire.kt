package com.taskbartouch.app

/** Wire format v1, dependency-free to allow JVM tests without Android SDK. */
object DiscoveryWire {
    const val UDP_PORT = 18767
    private const val REQUEST = "S8PC_DISCOVER_V1"
    private const val RESPONSE = "S8PC_HERE_V1"

    fun query(nonce: String): String {
        require(nonce.matches(Regex("[a-f0-9]{32}")))
        return "$REQUEST|$nonce"
    }

    fun parseResponse(raw: String, nonce: String): DiscoveryReply? {
        val fields = raw.split('|')
        if (fields.size != 4 || fields[0] != RESPONSE || fields[1] != nonce) return null
        val port = fields[3].toIntOrNull() ?: return null
        val name = fields[2].trim()
        if (port !in 1..65535 || name.isBlank() || name.length > 100) return null
        return DiscoveryReply(name, port)
    }
}

data class DiscoveryReply(val name: String, val port: Int)
