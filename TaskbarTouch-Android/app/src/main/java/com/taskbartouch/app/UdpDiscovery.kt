package com.taskbartouch.app

import android.net.wifi.WifiManager
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.SocketTimeoutException
import java.util.UUID
import kotlin.concurrent.thread

/**
 * Additional automatic PC discovery method for networks that suppress mDNS but allow UDP.
 * One foreground-only background thread. The peer's IP comes from the datagram source,
 * never from an untrusted data field. No credentials are sent in the broadcast.
 */
class UdpDiscovery(private val wifi: WifiManager, private val onFound: (FoundPc) -> Unit) {
    private val gate = Any()
    @Volatile private var running = false
    @Volatile private var session = 0L
    private var socket: DatagramSocket? = null
    private var worker: Thread? = null

    fun start() {
        val mySession: Long
        synchronized(gate) {
            if (running) return
            running = true
            session++
            mySession = session
        }
        worker = thread(name = "s8pc-udp-discovery", isDaemon = true) {
            try {
                DatagramSocket().use { s ->
                    synchronized(gate) { if (session == mySession) socket = s }
                    s.broadcast = true
                    s.soTimeout = 1500
                    while (running && session == mySession) {
                        val nonce = UUID.randomUUID().toString().replace("-", "")
                        val payload = DiscoveryWire.query(nonce).toByteArray(Charsets.UTF_8)
                        for (addr in broadcastAddresses()) {
                            try {
                                s.send(DatagramPacket(payload, payload.size, addr, DiscoveryWire.UDP_PORT))
                            } catch (_: Exception) { /* Keep trying alternative addresses. */ }
                        }
                        val until = android.os.SystemClock.elapsedRealtime() + 3200
                        while (running && session == mySession &&
                               android.os.SystemClock.elapsedRealtime() < until) {
                            val buffer = ByteArray(600)
                            val packet = DatagramPacket(buffer, buffer.size)
                            try {
                                s.receive(packet)
                                val response = DiscoveryWire.parseResponse(
                                    String(packet.data, packet.offset, packet.length, Charsets.UTF_8), nonce)
                                if (response != null && running && session == mySession) {
                                    val ip = packet.address.hostAddress
                                    if (!ip.isNullOrBlank()) onFound(FoundPc(ip, response.port, response.name))
                                }
                            } catch (_: SocketTimeoutException) { /* end of this receive window */ }
                            catch (_: Exception) { if (!running) break }
                        }
                        if (running && session == mySession) Thread.sleep(2000)
                    }
                }
            } catch (_: InterruptedException) { /* Stopped by Activity. */ }
            catch (_: Exception) { /* Manual address entry remains available. */ }
            finally {
                synchronized(gate) {
                    if (session == mySession) { socket = null; running = false }
                }
            }
        }
    }

    private fun broadcastAddresses(): List<InetAddress> {
        val list = mutableListOf(InetAddress.getByName("255.255.255.255"))
        try {
            @Suppress("DEPRECATION") val d = wifi.dhcpInfo
            if (d != null && d.netmask != 0) {
                val b = d.ipAddress and d.netmask or d.netmask.inv()
                val bytes = byteArrayOf((b and 255).toByte(), (b shr 8 and 255).toByte(),
                    (b shr 16 and 255).toByte(), (b shr 24 and 255).toByte())
                list.add(InetAddress.getByAddress(bytes))
            }
        } catch (_: Exception) { }
        return list.distinctBy { it.hostAddress }
    }

    fun stop() {
        synchronized(gate) {
            running = false
            session++
            try { socket?.close() } catch (_: Exception) {}
            socket = null
            worker?.interrupt()
            worker = null
        }
    }
}
