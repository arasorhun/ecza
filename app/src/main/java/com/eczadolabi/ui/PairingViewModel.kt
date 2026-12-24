package com.eczadolabi.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.eczadolabi.data.Profile
import com.eczadolabi.data.ProfileRepository
import com.eczadolabi.pairing.Invite
import com.eczadolabi.pairing.InviteGate
import com.eczadolabi.pairing.NearbyLink
import com.eczadolabi.pairing.Proof
import android.os.SystemClock
import com.eczadolabi.sync.CabinetTransfer
import com.eczadolabi.sync.Chunks
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import org.json.JSONObject

sealed interface PairState {
    data object Idle : PairState
    data class ShowingQr(val qr: String, val secondsLeft: Long) : PairState
    data object Searching : PairState
    data class Confirm(val peer: String, val digits: String, val accepted: Boolean = false) : PairState
    data object Transferring : PairState
    data class Sent(val peer: String, val count: Int) : PairState
    data class Received(val from: String, val count: Int) : PairState
    data class Failed(val message: String) : PairState
}

class PairingViewModel(app: Application) : AndroidViewModel(app) {
    private val repo = ProfileRepository(app)
    private val transfer = CabinetTransfer(app)

    /** loaded=false iken ilk açılış ekranı yanlışlıkla görünmesin. */
    data class ProfileState(val loaded: Boolean = false, val profile: Profile? = null)

    val profile = repo.profile.map { ProfileState(true, it) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, ProfileState())

    private val _state = MutableStateFlow<PairState>(PairState.Idle)
    val state = _state.asStateFlow()

    private var link: NearbyLink? = null
    private var timer: Job? = null

    fun createCabinet(name: String, cabinet: String) =
        viewModelScope.launch { repo.createCabinet(name, cabinet) }

    fun createProfile(name: String) = viewModelScope.launch { repo.createProfile(name) }

    fun forgetName() = viewModelScope.launch { repo.forgetName() }

    fun cancel() {
        timer?.cancel()
        link?.close()
        link = null
        _state.value = PairState.Idle
    }

    private fun failWith(message: String) {
        cancel()
        _state.value = PairState.Failed(message)
    }

    /** Birinci telefon: davet üret ve bekle. */
    fun host() {
        val me = profile.value.profile ?: return
        if (me.cabinetId.isEmpty()) return
        cancel()
        val gate = InviteGate(Invite.create(me.name), SystemClock::elapsedRealtime)
        val session = Session(me, gate.invite, gate)
        link = NearbyLink(getApplication(), session).also {
            session.link = it
            it.advertise(gate.invite.sessionId)
        }
        _state.value = PairState.ShowingQr(gate.invite.encode(), gate.remainingSeconds())
        timer = viewModelScope.launch {
            while (gate.remainingSeconds() > 0) {
                delay(500)
                val s = _state.value
                if (s is PairState.ShowingQr) _state.value = s.copy(secondsLeft = gate.remainingSeconds())
            }
            if (_state.value is PairState.ShowingQr) failWith("Davetin süresi doldu. Yeni bir QR kod oluşturun.")
        }
    }

    /** İkinci telefon: okunan QR ile ara. */
    fun join(qrText: String) {
        val me = profile.value.profile ?: return
        cancel()
        val invite = Invite.decode(qrText)
            ?: return failWith("Bu QR kod bir Ecza Dolabım daveti değil.")
        val session = Session(me, invite, gate = null)
        link = NearbyLink(getApplication(), session).also {
            session.link = it
            it.discover(invite.sessionId, me.name)
        }
        _state.value = PairState.Searching
        timer = viewModelScope.launch {
            delay(45_000)
            if (_state.value is PairState.Searching)
                failWith("Diğer telefon bulunamadı. Davet süresi dolmuş olabilir; iki telefonu yaklaştırıp yeni QR ile deneyin.")
        }
    }

    fun accept() {
        val s = _state.value as? PairState.Confirm ?: return
        _state.value = s.copy(accepted = true)
        link?.accept()
    }

    /** gate != null ise bu cihaz daveti veren taraftır. */
    private inner class Session(
        val me: Profile,
        val invite: Invite,
        val gate: InviteGate?,
    ) : NearbyLink.Listener {
        lateinit var link: NearbyLink
        private var token = ByteArray(0)
        private var peer = ""
        private val collector = Chunks.Collector()
        private var sentCount = 0

        private fun active() = this@PairingViewModel.link === link

        override fun onConfirmNeeded(peerName: String, digits: String, authToken: ByteArray) {
            if (!active()) return
            token = authToken
            peer = if (gate == null) invite.hostName else peerName
            _state.value = PairState.Confirm(peer, digits)
        }

        override fun onConnected() {
            if (!active()) return
            _state.value = PairState.Transferring
            timer?.cancel()
            timer = viewModelScope.launch {
                delay(90_000)
                if (_state.value is PairState.Transferring) failWith("Veri aktarımı zaman aşımına uğradı.")
            }
            if (gate == null) {
                link.send(
                    JSONObject()
                        .put("type", "hello")
                        .put("deviceId", me.deviceId)
                        .put("proof", Proof.create(invite.secret, "join", me.deviceId, token))
                        .toString()
                )
            }
        }

        override fun onMessage(text: String) {
            if (!active()) return
            try {
                val msg = JSONObject(text)
                when (msg.getString("type")) {
                    "hello" -> if (gate != null) sendData(msg)
                    "part" -> if (gate == null) {
                        collector.add(msg.getInt("i"), msg.getInt("n"), msg.getString("s"))
                            ?.let { receiveData(JSONObject(it)) }
                    }
                    "ack" -> if (gate != null) {
                        timer?.cancel()
                        _state.value = PairState.Sent(peer, sentCount)
                        link.close()
                    }
                }
            } catch (e: org.json.JSONException) {
                failWith("Karşı cihazdan anlaşılamayan veri geldi. İki telefonda da aynı sürüm kurulu olmalı.")
            } catch (e: IllegalArgumentException) {
                failWith("Karşı cihazdan anlaşılamayan veri geldi.")
            }
        }

        private fun sendData(hello: JSONObject) {
            val result = gate!!.redeem(hello.getString("deviceId"), hello.getString("proof"), token)
            if (result != InviteGate.Result.OK) {
                return failWith(
                    if (result == InviteGate.Result.EXPIRED) "Davetin süresi doldu."
                    else "Davet doğrulanamadı."
                )
            }
            viewModelScope.launch {
                try {
                    val parts = withContext(Dispatchers.IO) {
                        val payload = transfer.export(me)
                        val medicines = payload.getJSONArray("medicines")
                        sentCount = (0 until medicines.length()).count { !medicines.getJSONObject(it).getBoolean("deleted") }
                        Chunks.split(
                            JSONObject()
                                .put("deviceId", me.deviceId)
                                .put("proof", Proof.create(invite.secret, "host", me.deviceId, token))
                                .put("payload", payload)
                                .toString()
                        )
                    }
                    if (!active()) return@launch
                    parts.forEachIndexed { i, part ->
                        link.send(JSONObject().put("type", "part").put("i", i).put("n", parts.size).put("s", part).toString())
                    }
                } catch (e: Exception) {
                    if (active()) failWith("Dolap gönderilemedi.")
                }
            }
        }

        private fun receiveData(msg: JSONObject) {
            val expected = Proof.create(invite.secret, "host", msg.getString("deviceId"), token)
            if (!Proof.matches(expected, msg.getString("proof"))) return failWith("Davet doğrulanamadı.")
            val payload = msg.getJSONObject("payload")
            viewModelScope.launch {
                try {
                    val count = withContext(Dispatchers.IO) { transfer.import(payload) }
                    repo.joinCabinet(payload.getString("cabinetId"), payload.getString("cabinetName"))
                    if (!active()) return@launch
                    timer?.cancel()
                    _state.value = PairState.Received(peer, count)
                    link.send(JSONObject().put("type", "ack").toString())
                } catch (e: Exception) {
                    if (active()) failWith("Dolap alınamadı. Yeniden deneyin.")
                }
            }
        }

        override fun onDisconnected() {
            if (!active()) return
            val s = _state.value
            if (s !is PairState.Sent && s !is PairState.Received) failWith("Bağlantı koptu.")
        }

        override fun onError(message: String) {
            if (active()) failWith(message)
        }
    }

    override fun onCleared() {
        link?.close()
    }
}
