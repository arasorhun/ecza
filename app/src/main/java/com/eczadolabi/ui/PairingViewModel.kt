package com.eczadolabi.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.eczadolabi.data.Profile
import com.eczadolabi.data.ProfileRepository
import com.eczadolabi.pairing.Invite
import com.eczadolabi.sync.JoinResult
import com.eczadolabi.sync.SyncEngine
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

sealed interface PairState {
    data object Idle : PairState
    data class ShowingQr(val qr: String, val secondsLeft: Long) : PairState
    data object Connecting : PairState
    data class Added(val peer: String, val via: String) : PairState
    data class Joined(val from: String, val via: String) : PairState
    data class Failed(val message: String) : PairState
}

class PairingViewModel(app: Application) : AndroidViewModel(app) {
    private val repo = ProfileRepository(app)
    private val engine = SyncEngine.get(app)

    /** loaded=false iken ilk açılış ekranı yanlışlıkla görünmesin. */
    data class ProfileState(val loaded: Boolean = false, val profile: Profile? = null)

    val profile = repo.profile.map { ProfileState(true, it) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, ProfileState())

    val sync = engine.status

    private val _state = MutableStateFlow<PairState>(PairState.Idle)
    val state = _state.asStateFlow()

    private var job: Job? = null

    fun createCabinet(name: String, cabinet: String) =
        viewModelScope.launch { repo.createCabinet(name, cabinet) }

    fun createProfile(name: String) = viewModelScope.launch { repo.createProfile(name) }

    fun forgetName() = viewModelScope.launch { repo.forgetName() }

    /** İzin verildikten ya da Bluetooth açıldıktan sonra. */
    fun refreshRadios() = engine.restart()

    fun bluetoothReady() = engine.bluetoothReady()

    fun cancel() {
        job?.cancel()
        engine.cancel()
        _state.value = PairState.Idle
    }

    /** Birinci telefon: davet üret ve bekle. */
    fun host() {
        cancel()
        job = viewModelScope.launch {
            val gate = engine.host { result ->
                job?.cancel()
                _state.value = when (result) {
                    is JoinResult.Ok -> PairState.Added(result.peer, result.via)
                    is JoinResult.Failed -> PairState.Failed(result.message)
                }
            }
            if (gate == null) {
                _state.value = PairState.Failed("Wi-Fi ağına bağlanın ya da Bluetooth'u açın, sonra yeniden deneyin.")
                return@launch
            }
            val qr = gate.invite.encode()
            while (gate.remainingSeconds() > 0) {
                _state.value = PairState.ShowingQr(qr, gate.remainingSeconds())
                delay(500)
            }
            engine.cancel()
            _state.value = PairState.Failed("Davetin süresi doldu. Yeni bir QR kod oluşturun.")
        }
    }

    /** İkinci telefon: okunan QR ile bağlan. */
    fun join(qrText: String) {
        cancel()
        val invite = Invite.decode(qrText)
        if (invite == null) {
            _state.value = PairState.Failed("Bu QR kod okunamadı. İki telefonda da uygulamanın son sürümü kurulu olmalı.")
            return
        }
        _state.value = PairState.Connecting
        job = viewModelScope.launch {
            _state.value = when (val result = engine.join(invite)) {
                is JoinResult.Ok -> PairState.Joined(result.peer, result.via)
                is JoinResult.Failed -> PairState.Failed(result.message)
            }
        }
    }
}
