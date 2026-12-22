package com.eczadolabi.pairing

import android.content.Context
import com.google.android.gms.nearby.Nearby
import com.google.android.gms.nearby.connection.*

/** Nearby Connections'ın ince sarmalayıcısı. Her oturum için yeni bir nesne oluşturulur. */
class NearbyLink(context: Context, private val listener: Listener) {
    interface Listener {
        fun onConfirmNeeded(peerName: String, digits: String, authToken: ByteArray)
        fun onConnected()
        fun onMessage(text: String)
        fun onDisconnected()
        fun onError(message: String)
    }

    private val client = Nearby.getConnectionsClient(context.applicationContext)
    private val strategy = Strategy.P2P_POINT_TO_POINT
    private var endpoint: String? = null
    private var closed = false

    fun advertise(sessionId: String) {
        client.startAdvertising(
            sessionId, SERVICE_ID, lifecycle,
            AdvertisingOptions.Builder().setStrategy(strategy).build()
        ).addOnFailureListener { fail("Cihaz görünür yapılamadı", it) }
    }

    fun discover(sessionId: String, myName: String) {
        val callback = object : EndpointDiscoveryCallback() {
            override fun onEndpointFound(id: String, info: DiscoveredEndpointInfo) {
                // Yalnızca QR'daki oturuma bağlan.
                if (closed || endpoint != null || info.endpointName != sessionId) return
                endpoint = id
                client.stopDiscovery()
                client.requestConnection(myName, id, lifecycle)
                    .addOnFailureListener { fail("Bağlantı isteği gönderilemedi", it) }
            }

            override fun onEndpointLost(id: String) = Unit
        }
        client.startDiscovery(
            SERVICE_ID, callback,
            DiscoveryOptions.Builder().setStrategy(strategy).build()
        ).addOnFailureListener { fail("Cihaz araması başlatılamadı", it) }
    }

    fun accept() {
        endpoint?.let { id ->
            client.acceptConnection(id, payloads).addOnFailureListener { fail("Onay gönderilemedi", it) }
        }
    }

    fun send(text: String) {
        endpoint?.let { id ->
            client.sendPayload(id, Payload.fromBytes(text.toByteArray()))
                .addOnFailureListener { fail("Veri gönderilemedi", it) }
        }
    }

    fun close() {
        closed = true
        client.stopAdvertising()
        client.stopDiscovery()
        client.stopAllEndpoints()
    }

    private fun fail(what: String, e: Exception) {
        if (!closed) listener.onError("$what (${e.message}). Bluetooth'un ve Wi-Fi'nin açık olduğunu kontrol edin.")
    }

    private val lifecycle = object : ConnectionLifecycleCallback() {
        override fun onConnectionInitiated(id: String, info: ConnectionInfo) {
            if (closed) return
            // Aynı anda ikinci bir cihaz bağlanmaya çalışırsa reddet.
            if (endpoint != null && endpoint != id) {
                client.rejectConnection(id)
                return
            }
            endpoint = id
            listener.onConfirmNeeded(info.endpointName, info.authenticationDigits, info.rawAuthenticationToken)
        }

        override fun onConnectionResult(id: String, resolution: ConnectionResolution) {
            if (closed || id != endpoint) return
            if (resolution.status.isSuccess) {
                client.stopAdvertising()
                listener.onConnected()
            } else {
                listener.onError("Eşleşme onaylanmadı veya bağlantı kurulamadı.")
            }
        }

        override fun onDisconnected(id: String) {
            if (!closed && id == endpoint) listener.onDisconnected()
        }
    }

    private val payloads = object : PayloadCallback() {
        override fun onPayloadReceived(id: String, payload: Payload) {
            if (closed || id != endpoint) return
            payload.asBytes()?.let { listener.onMessage(String(it)) }
        }

        override fun onPayloadTransferUpdate(id: String, update: PayloadTransferUpdate) = Unit
    }

    private companion object {
        const val SERVICE_ID = "com.eczadolabi.pairing"
    }
}
