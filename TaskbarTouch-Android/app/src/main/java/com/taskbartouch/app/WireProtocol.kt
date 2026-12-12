package com.taskbartouch.app

/** Frozen v1 protocol identifiers shared with the future standalone Windows agent. */
object WireProtocol {
    const val VERSION = 1
    const val DEFAULT_PORT = 18766
    const val SERVICE_TYPE_ANDROID = "_s8pccontrol._tcp."
    const val SERVICE_TYPE_WINDOWS = "_s8pccontrol._tcp"
}