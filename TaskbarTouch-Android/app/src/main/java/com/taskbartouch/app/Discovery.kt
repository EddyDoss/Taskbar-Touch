package com.taskbartouch.app

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.net.wifi.WifiManager
import java.util.ArrayDeque

/**
 * Two automatic LAN discovery methods:
 * - DNS-SD (_s8pccontrol._tcp.local.) via native NsdManager;
 * - UDP broadcast challenge/reply (port 18767) as an additional fallback.
 *
 * Discovered names/addresses are UNTRUSTED. The user must manually compare the PC's
 * certificate SHA-256 fingerprint on first pairing; each subsequent call is TLS pinned.
 */
class Discovery(context: Context,
                private val onFound: (FoundPc) -> Unit,
                private val onError: (String) -> Unit) {
    private val nsd = context.getSystemService(Context.NSD_SERVICE) as NsdManager
    private val wifi = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
    private val broadcasts = UdpDiscovery(wifi, onFound)
    private val queue = ArrayDeque<NsdServiceInfo>()
    private var multicast: WifiManager.MulticastLock? = null
    @Volatile private var active = false
    private var nsdRequested = false
    private var resolving = false

    private val listener = object : NsdManager.DiscoveryListener {
        override fun onDiscoveryStarted(serviceType: String) = Unit
        override fun onServiceFound(serviceInfo: NsdServiceInfo) {
            if (!active) return
            synchronized(queue) {
                queue.addLast(serviceInfo)
                resolveNext()
            }
        }
        override fun onServiceLost(serviceInfo: NsdServiceInfo) = Unit
        override fun onDiscoveryStopped(serviceType: String) = Unit
        override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {
            nsdRequested = false
            // UDP discovery may still work even when NSD is unavailable.
            onError("Découverte mDNS indisponible ($errorCode) ; recherche UDP en cours.")
        }
        override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) = Unit
    }

    private fun resolveNext() {
        if (!active || resolving || queue.isEmpty()) return
        resolving = true
        val item = queue.removeFirst()
        try {
            nsd.resolveService(item, object : NsdManager.ResolveListener {
                override fun onServiceResolved(info: NsdServiceInfo) {
                    if (active) {
                        val ip = info.host?.hostAddress
                        if (!ip.isNullOrBlank() && info.port in 1..65535) {
                            onFound(FoundPc(ip, info.port, info.serviceName))
                        }
                    }
                    synchronized(queue) { resolving = false; resolveNext() }
                }
                override fun onResolveFailed(info: NsdServiceInfo, errorCode: Int) {
                    synchronized(queue) { resolving = false; resolveNext() }
                }
            })
        } catch (ex: Exception) {
            resolving = false
            onError("Résolution du PC impossible : ${ex.message}")
            resolveNext()
        }
    }

    fun start() {
        if (active) return
        active = true
        try {
            multicast = wifi.createMulticastLock("s8pc-multicast").apply {
                setReferenceCounted(false)
                acquire()
            }
        } catch (_: Exception) { /* Some Wi-Fi drivers do not permit the lock. */ }
        try {
            nsdRequested = true
            nsd.discoverServices(WireProtocol.SERVICE_TYPE_ANDROID,
                NsdManager.PROTOCOL_DNS_SD, listener)
        } catch (ex: Exception) {
            nsdRequested = false
            onError("mDNS : ${ex.message}. Tentative UDP activée.")
        }
        broadcasts.start()
    }

    fun stop() {
        if (!active) return
        active = false
        broadcasts.stop()
        if (nsdRequested) {
            try { nsd.stopServiceDiscovery(listener) } catch (_: Exception) {}
        }
        nsdRequested = false
        try { multicast?.let { if (it.isHeld) it.release() } } catch (_: Exception) {}
        synchronized(queue) { queue.clear() }
    }
}
