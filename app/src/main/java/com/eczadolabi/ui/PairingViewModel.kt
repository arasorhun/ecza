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
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

sealed interface PairState {
    data object Idle : PairState
    data class ShowingQr(val qr: String, val secondsLeft: Long) : PairState
    data object Searching : PairState
    data class Confirm(val peer: String, val digits: String, val accepted: Boolean = false) : PairState
    data object Transferring : PairState
    data class Sent(val peer: String) : PairState
    data class Received(val from: String, val json: String) : PairState
    data class Failed(val message: String) : PairState
}

class PairingViewModel(app: Application) : AndroidViewModel(app) {
    private val repo = ProfileRepository(app)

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
                delay(20_000)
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
                    "data" -> if (gate == null) receiveData(msg)
                    "ack" -> if (gate != null) {
                        timer?.cancel()
                        _state.value = PairState.Sent(peer)
                        link.close()
                    }
                }
            } catch (e: org.json.JSONException) {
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
            link.send(
                JSONObject()
                    .put("type", "data")
                    .put("deviceId", me.deviceId)
                    .put("proof", Proof.create(invite.secret, "host", me.deviceId, token))
                    .put("payload", samplePayload())
                    .toString()
            )
        }

        private fun receiveData(msg: JSONObject) {
            val expected = Proof.create(invite.secret, "host", msg.getString("deviceId"), token)
            if (!Proof.matches(expected, msg.getString("proof"))) return failWith("Davet doğrulanamadı.")
            timer?.cancel()
            _state.value = PairState.Received(peer, msg.getJSONObject("payload").toString(2))
            link.send(JSONObject().put("type", "ack").toString())
        }

        private fun samplePayload() = JSONObject()
            .put("gonderen", me.name)
            .put("ilac", "Örnek İlaç 500 mg")
            .put(
                "partiler", JSONArray()
                    .put(JSONObject().put("skt", "2027-06").put("miktar", 12))
                    .put(JSONObject().put("skt", "2028-01").put("miktar", 20))
            )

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
