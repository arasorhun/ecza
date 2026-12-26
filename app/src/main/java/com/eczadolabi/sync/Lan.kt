package com.eczadolabi.sync

import java.io.*
import java.net.*

/** Ortak Wi-Fi ağı (ya da telefon erişim noktası) üzerinden hat. */
class SocketLink(private val socket: Socket) : Link {
    private val input = DataInputStream(BufferedInputStream(socket.getInputStream()))
    private val output = DataOutputStream(BufferedOutputStream(socket.getOutputStream()))

    init {
        socket.soTimeout = 30_000
    }

    override fun send(frame: ByteArray) {
        output.writeInt(frame.size)
        output.write(frame)
        output.flush()
    }

    override fun receive(): ByteArray {
        val size = input.readInt()
        if (size < 0 || size > 65_536) throw IOException("Geçersiz paket")
        return ByteArray(size).also { input.readFully(it) }
    }

    override fun close() = socket.close()

    companion object {
        fun connect(host: String, port: Int, timeoutMs: Int = 4_000): SocketLink {
            val socket = Socket()
            try {
                socket.connect(InetSocketAddress(host, port), timeoutMs)
            } catch (e: IOException) {
                socket.close()
                throw e
            }
            return SocketLink(socket)
        }
    }
}

/** Gelen bağlantıları kabul eder; her biri kendi iş parçacığında işlenir. */
class LanServer(private val handle: (Link) -> Unit) : Closeable {
    private val server = ServerSocket(0)
    val port: Int get() = server.localPort

    init {
        Thread {
            while (!server.isClosed) {
                val socket = try {
                    server.accept()
                } catch (e: IOException) {
                    break
                }
                Thread { runCatching { SocketLink(socket).use(handle) } }.start()
            }
        }.start()
    }

    override fun close() = server.close()
}

/** Evdeki ağda "buradayım" duyurusu. digest farklıysa karşı taraf bağlanıp eşitler. */
data class Beacon(val tag: String, val deviceId: String, val port: Int, val digest: String) {
    fun encode() = "ECZA2|$tag|$deviceId|$port|$digest".toByteArray()

    companion object {
        const val PORT = 47_811

        fun decode(data: ByteArray, length: Int): Beacon? {
            val p = String(data, 0, length).split("|")
            if (p.size != 5 || p[0] != "ECZA2") return null
            val port = p[3].toIntOrNull()?.takeIf { it in 1..65_535 } ?: return null
            return Beacon(p[1], p[2], port, p[4])
        }
    }
}

class BeaconRadio(private val onBeacon: (Beacon, String) -> Unit) : Closeable {
    private val socket = DatagramSocket(null).apply {
        reuseAddress = true
        broadcast = true
        bind(InetSocketAddress(Beacon.PORT))
    }

    init {
        Thread {
            val buffer = ByteArray(512)
            while (!socket.isClosed) {
                val packet = DatagramPacket(buffer, buffer.size)
                try {
                    socket.receive(packet)
                } catch (e: IOException) {
                    break
                }
                val from = packet.address.hostAddress ?: continue
                Beacon.decode(packet.data, packet.length)?.let { onBeacon(it, from) }
            }
        }.start()
    }

    fun announce(beacon: Beacon) {
        val data = beacon.encode()
        for (address in Lan.broadcastAddresses()) {
            runCatching { socket.send(DatagramPacket(data, data.size, address, Beacon.PORT)) }
        }
    }

    override fun close() = socket.close()
}

object Lan {
    /** Mobil veri arayüzleri hariç. */
    private fun interfaces(): List<NetworkInterface> = runCatching {
        NetworkInterface.getNetworkInterfaces().toList().filter { n ->
            n.isUp && !n.isLoopback && listOf("rmnet", "ccmni", "tun", "dummy", "p2p").none { n.name.startsWith(it) }
        }
    }.getOrDefault(emptyList())

    fun addresses(): List<String> = interfaces()
        .flatMap { it.inetAddresses.toList() }
        .filter { it is Inet4Address && it.isSiteLocalAddress }
        .mapNotNull { it.hostAddress }

    fun broadcastAddresses(): List<InetAddress> = interfaces()
        .flatMap { it.interfaceAddresses }
        .mapNotNull { it.broadcast }
}
