package com.eczadolabi.sync

import android.content.Context
import com.google.android.gms.nearby.Nearby
import com.google.android.gms.nearby.connection.*
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit

/**
 * Bluetooth yolu (Nearby Connections). Herkes hem görünür olur hem arar;
 * görünen adı gören taraf bağlanıp bağlanmayacağına karar verir.
 * Gizlilik ve kimlik doğrulama üstteki SecureChannel'dadır.
 */
class NearbyPeers(
    context: Context,
    /** Görülen telefonun duyurduğu ad. */
    private val onFound: (endpoint: String, name: String) -> Unit,
    /** Bağlantı kuruldu; incoming ise isteği karşı taraf başlattı. */
    private val onLink: (link: Link, incoming: Boolean, endpoint: String) -> Unit,
    private val onFailed: (endpoint: String) -> Unit,
) {
    private val client = Nearby.getConnectionsClient(context.applicationContext)
    private val links = ConcurrentHashMap<String, NearbyLink>()
    private val incoming = ConcurrentHashMap<String, Boolean>()

    private inner class NearbyLink(val id: String) : Link {
        val inbox = LinkedBlockingQueue<ByteArray>()

        override fun send(frame: ByteArray) {
            if (links[id] !== this) throw IOException("Bağlantı kapalı")
            client.sendPayload(id, Payload.fromBytes(frame)).addOnFailureListener { drop(id) }
        }

        override fun receive(): ByteArray {
            val next = inbox.poll(30, TimeUnit.SECONDS)
            if (next == null || next.isEmpty()) throw IOException("Bağlantı koptu")
            return next
        }

        override fun close() {
            if (links.remove(id, this)) client.disconnectFromEndpoint(id)
        }
    }

    private val discovery = object : EndpointDiscoveryCallback() {
        override fun onEndpointFound(id: String, info: DiscoveredEndpointInfo) = onFound(id, info.endpointName)
        override fun onEndpointLost(id: String) = Unit
    }

    fun discover() {
        client.stopDiscovery()
        client.startDiscovery(SERVICE_ID, discovery, DiscoveryOptions.Builder().setStrategy(STRATEGY).build())
    }

    fun advertise(name: String) {
        client.stopAdvertising()
        client.startAdvertising(name, SERVICE_ID, lifecycle, AdvertisingOptions.Builder().setStrategy(STRATEGY).build())
    }

    fun connect(endpoint: String, myName: String) {
        incoming[endpoint] = false
        client.requestConnection(myName, endpoint, lifecycle).addOnFailureListener {
            incoming.remove(endpoint)
            onFailed(endpoint)
        }
    }

    fun close() {
        client.stopAdvertising()
        client.stopDiscovery()
        links.keys.toList().forEach(::drop)
        client.stopAllEndpoints()
    }

    private fun drop(id: String) {
        links.remove(id)?.inbox?.offer(ByteArray(0))
        client.disconnectFromEndpoint(id)
    }

    private val payloads = object : PayloadCallback() {
        override fun onPayloadReceived(id: String, payload: Payload) {
            payload.asBytes()?.let { links[id]?.inbox?.offer(it) }
        }

        override fun onPayloadTransferUpdate(id: String, update: PayloadTransferUpdate) = Unit
    }

    private val lifecycle = object : ConnectionLifecycleCallback() {
        override fun onConnectionInitiated(id: String, info: ConnectionInfo) {
            incoming.putIfAbsent(id, true)
            client.acceptConnection(id, payloads)
        }

        override fun onConnectionResult(id: String, resolution: ConnectionResolution) {
            val wasIncoming = incoming.remove(id) ?: return
            if (!resolution.status.isSuccess) return onFailed(id)
            val link = NearbyLink(id)
            links[id] = link
            onLink(link, wasIncoming, id)
        }

        override fun onDisconnected(id: String) {
            links.remove(id)?.inbox?.offer(ByteArray(0))
        }
    }

    private companion object {
        const val SERVICE_ID = "com.eczadolabi.pairing"
        val STRATEGY: Strategy = Strategy.P2P_CLUSTER
    }
}
