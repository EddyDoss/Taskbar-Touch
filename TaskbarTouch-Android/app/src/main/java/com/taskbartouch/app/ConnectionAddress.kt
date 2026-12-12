package com.taskbartouch.app

/** Pure Kotlin, accepts IPv4, hostname, or [IPv6] with optional port. */
data class ConnectionAddress(val host: String, val port: Int) {
    companion object {
        fun parse(input: String): ConnectionAddress? {
            val value = input.trim().removePrefix("https://").trimEnd('/')
            if (value.isBlank() || value.length > 255 || value.contains('/') || value.contains(' ')) return null
            val host: String
            val port: Int
            if (value.startsWith("[")) {
                val end = value.indexOf(']')
                if (end < 2) return null
                host = value.substring(1, end)
                val rest = value.substring(end + 1)
                port = when {
                    rest.isEmpty() -> WireProtocol.DEFAULT_PORT
                    rest.startsWith(":") -> rest.substring(1).toIntOrNull() ?: return null
                    else -> return null
                }
            } else {
                if (value.count { it == ':' } > 1) return null // IPv6 must be bracketed
                host = value.substringBefore(':')
                port = if (':' in value) value.substringAfter(':').toIntOrNull() ?: return null
                       else WireProtocol.DEFAULT_PORT
            }
            if (host.isBlank() || port !in 1..65535 || host.contains('@')) return null
            return ConnectionAddress(host, port)
        }
    }
}