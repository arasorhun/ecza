package com.eczadolabi.sync

import android.Manifest
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.net.wifi.WifiManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import com.eczadolabi.course.Reminders
import com.eczadolabi.data.Profile
import com.eczadolabi.data.ProfileRepository
import com.eczadolabi.data.db.AppDatabase
import com.eczadolabi.data.db.Intake
import com.eczadolabi.data.personName
import com.eczadolabi.pairing.Invite
import com.eczadolabi.pairing.InviteGate
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap

fun nearbyPermissions(): Array<String> = when {
    Build.VERSION.SDK_INT >= 33 -> arrayOf(
        Manifest.permission.BLUETOOTH_ADVERTISE, Manifest.permission.BLUETOOTH_CONNECT,
        Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.NEARBY_WIFI_DEVICES,
    )
    Build.VERSION.SDK_INT >= 31 -> arrayOf(
        Manifest.permission.BLUETOOTH_ADVERTISE, Manifest.permission.BLUETOOTH_CONNECT,
        Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.ACCESS_FINE_LOCATION,
        Manifest.permission.ACCESS_COARSE_LOCATION,
    )
    Build.VERSION.SDK_INT >= 29 -> arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
    else -> arrayOf(Manifest.permission.ACCESS_COARSE_LOCATION)
}

data class SyncStatus(
    val wifi: Boolean = false,
    val bluetooth: Boolean = false,
    val lastTime: Long = 0,
    val lastPeer: String = "",
    val lastVia: String = "",
)

sealed interface JoinResult {
    data class Ok(val peer: String, val via: String) : JoinResult
    data class Failed(val message: String) : JoinResult
}

/**
 * Uygulama ekrandayken, açıksa arka planda da çalışır. Aynı ailedeki telefonları Wi-Fi'de ve Bluetooth'ta arar,
 * verisi farklı olanla eşitlenir. Aile üyesi ekleme ve katılma da buradan geçer.
 */
class SyncEngine private constructor(private val context: Context) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val main = Handler(Looper.getMainLooper())
    private val profiles = ProfileRepository(context)
    private val prefs = context.getSharedPreferences("sync", Context.MODE_PRIVATE)

    @Volatile private var me: Profile? = null
    @Volatile private var digest = ""
    private val store = RoomStore(context) { me?.cabinetId.orEmpty() }

    private val _status = MutableStateFlow(
        SyncStatus(
            lastTime = prefs.getLong("time", 0), lastPeer = prefs.getString("peer", "").orEmpty(),
            lastVia = prefs.getString("via", "").orEmpty(),
        )
    )
    val status = _status.asStateFlow()

    private var visible = false
    /** Uygulama arkadayken de eşitle (bildirimli hizmetle). Ayarlardan kapatılabilir. */
    var background = prefs.getBoolean("background", true)
        private set
    private val running get() = visible || background
    /** Katılma sürerken radyolar yeniden başlatılmaz; bağlantı kopmasın. */
    private var joining = false
    private var server: LanServer? = null
    private var radio: BeaconRadio? = null
    private var nearby: NearbyPeers? = null
    private var multicast: WifiManager.MulticastLock? = null
    private var ticker: Job? = null

    /** Aynı anda aynı telefonla iki kez konuşma. */
    private val busy = ConcurrentHashMap.newKeySet<String>()
    private val lastTry = ConcurrentHashMap<String, Long>()
    /** Bluetooth'ta görülen aile telefonları: cihaz kimliği -> (uç, özet). */
    private val seen = HashMap<String, Pair<String, String>>()
    private var advertised = ""

    // Davet veren taraf.
    @Volatile private var gate: InviteGate? = null
    private var onJoined: ((JoinResult) -> Unit)? = null
    // Katılan taraf.
    private var wanted: Invite? = null
    private var wantedEndpoint: CompletableDeferred<Link>? = null

    init {
        // Bluetooth sonradan açılıp kapanırsa radyoları yeniden kur.
        context.registerReceiver(
            object : BroadcastReceiver() {
                override fun onReceive(c: Context, intent: Intent) {
                    val state = intent.getIntExtra(BluetoothAdapter.EXTRA_STATE, -1)
                    if (running && (state == BluetoothAdapter.STATE_ON || state == BluetoothAdapter.STATE_OFF)) restart()
                }
            },
            IntentFilter(BluetoothAdapter.ACTION_STATE_CHANGED),
        )
        scope.launch {
            profiles.profile.collect {
                val changed = me?.key != it?.key
                me = it
                if (it != null && it.cabinetId.isNotEmpty()) saveOwnName(it)
                if (changed && running) restart()
                // Telefon açılışında veritabanına bakmadan karar verebilmek için.
                if (it != null) prefs.edit().putBoolean("paired", it.key.isNotEmpty()).putString("deviceId", it.deviceId).apply()
                if (changed) ensureService()
            }
        }
        scope.launch {
            val database = AppDatabase.get(context)
            combine(
                database.medicines().observeAll(), database.boxes().observeAll(), database.intakes().observeAll(),
                database.courses().observeAll(),
            ) { medicines, boxes, intakes, courses ->
                digest(
                    medicines.map { Stamp(it.id, it.version, it.updatedAt, it.updatedBy) } +
                        boxes.map { Stamp(it.id, it.version, it.updatedAt, it.updatedBy) } +
                        intakes.map { intakeStamp(it.id, it.takenAt, it.cancelled) } +
                        courses.map { Stamp(it.id, it.version, it.updatedAt, it.updatedBy) }
                )
            }.collect {
                digest = it
                announce()
                // Kür ya da kullanım değişmiş olabilir: sıradaki alarmı yeniden kur.
                withContext(Dispatchers.IO) { runCatching { Reminders.schedule(context) } }
            }
        }
    }

    /** Bu telefondaki kişi, ailedeki diğer telefonların "Başkası içti" listesinde görünsün. */
    private suspend fun saveOwnName(profile: Profile) {
        val dao = AppDatabase.get(context).intakes()
        val id = "kisi-${profile.deviceId}"
        val name = personName(profile.name)
        if (dao.find(id)?.person != name) dao.upsert(Intake(id, "", name, System.currentTimeMillis(), false))
    }

    fun onVisible() {
        visible = true
        restart()
        ensureService()
    }

    fun onResume() {
        if (visible && nearby == null && bluetoothReady()) restart()
    }

    fun onHidden() {
        visible = false
        // Arka planda eşitleme açıksa ve aile kuruluysa çalışmayı sürdür.
        if (!background || me?.key.isNullOrEmpty()) stop()
    }

    fun enableBackground(on: Boolean) {
        background = on
        prefs.edit().putBoolean("background", on).apply()
        if (on) ensureService() else {
            SyncRestart.cancel(context)
            context.stopService(Intent(context, SyncService::class.java))
        }
    }

    /** Sistem hizmeti yeniden başlattığında. */
    fun onServiceStarted() {
        if (!visible && server == null) restart()
    }

    /** Hizmet yalnız uygulama ekrandayken başlatılabilir (Android kuralı). */
    private fun ensureService() {
        if (!background || !visible || me?.key.isNullOrEmpty()) return
        runCatching { context.startForegroundService(Intent(context, SyncService::class.java)) }
        SyncRestart.schedule(context)
    }

    /** İzin ya da Bluetooth durumu değiştiğinde de çağrılır. */
    fun restart() {
        if (joining) return
        stop()
        if (!running) return
        server = runCatching { LanServer(::serve) }.getOrNull()
        radio = runCatching { BeaconRadio(::onBeacon) }.getOrNull()
        multicast = context.getSystemService(WifiManager::class.java)
            ?.createMulticastLock("ecza")?.apply { setReferenceCounted(false); acquire() }
        if (bluetoothReady()) {
            nearby = NearbyPeers(context, ::onFound, ::onNearbyLink) { busy.remove("bt:$it") }.also { it.discover() }
        }
        announce()
        ticker = scope.launch {
            while (isActive) {
                announce()
                delay(3_000)
            }
        }
    }

    private fun stop() {
        ticker?.cancel()
        server?.close(); server = null
        radio?.close(); radio = null
        nearby?.close(); nearby = null
        multicast?.release(); multicast = null
        seen.clear()
        busy.clear()
        advertised = ""
    }

    fun bluetoothReady(): Boolean {
        val on = context.getSystemService(BluetoothManager::class.java)?.adapter?.isEnabled == true
        return on && nearbyPermissions().all { context.checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }
    }

    /** Kendimizi iki yoldan da duyur. */
    private fun announce() {
        val wifi = Lan.addresses().isNotEmpty()
        _status.update { it.copy(wifi = wifi, bluetooth = nearby != null) }
        val profile = me ?: return
        val tag = profile.key.takeIf { it.isNotEmpty() }?.let(Crypto::tag)
        val port = server?.port
        if (tag != null && port != null && wifi) {
            val beacon = Beacon(tag, profile.deviceId, port, digest)
            radio?.let { r -> scope.launch(Dispatchers.IO) { r.announce(beacon) } }
        }
        val invite = gate?.takeIf { it.open }?.invite
        val name = when {
            invite != null -> "J|${invite.sessionId}"
            tag != null -> "S|$tag|${profile.deviceId}|$digest"
            else -> ""
        }
        if (name != advertised && nearby != null) {
            advertised = name
            if (name.isNotEmpty()) nearby?.advertise(name)
            // Bizim verimiz değiştiyse, daha önce görülenlerle yeniden karşılaştır.
            seen.keys.toList().forEach(::maybeConnect)
        }
    }

    // --- Sunucu tarafı (iki yol için de aynı) ---

    private fun serve(link: Link) {
        val profile = me ?: return
        try {
            val (mode, channel) = SecureChannel.server(link) { mode ->
                if (mode == SecureChannel.MODE_JOIN) gate?.takeIf { it.open }?.invite?.secret
                else profile.key.ifEmpty { null }
            }
            val via = if (link is SocketLink) "Wi-Fi" else "Bluetooth"
            val peer = SyncSession.server(channel, profile.name, store) {
                if (mode != SecureChannel.MODE_JOIN) null
                else {
                    if (gate?.redeem() != true) throw IOException("Davet kullanılmış")
                    val now = me!!
                    Cabinet(now.cabinetId, now.cabinetName, now.key)
                }
            }
            done(peer, via)
            if (mode == SecureChannel.MODE_JOIN) main.post { finishInvite(JoinResult.Ok(peer, via)) }
        } catch (e: Exception) {
            // Yarım kalan eşitleme bir sonraki turda yeniden denenir.
        }
    }

    private fun done(peer: String, via: String) {
        val now = System.currentTimeMillis()
        prefs.edit().putLong("time", now).putString("peer", peer).putString("via", via).apply()
        _status.update { it.copy(lastTime = now, lastPeer = peer, lastVia = via) }
    }

    private fun client(link: Link, via: String) {
        val profile = me ?: return
        val channel = SecureChannel.client(link, SecureChannel.MODE_SYNC, profile.key)
        done(SyncSession.client(channel, profile.name, store), via)
    }

    // --- Wi-Fi ---

    private fun onBeacon(beacon: Beacon, host: String) {
        val profile = me ?: return
        if (profile.key.isEmpty() || beacon.tag != Crypto.tag(profile.key)) return
        if (beacon.deviceId == profile.deviceId || beacon.digest == digest) return
        val now = SystemClock.elapsedRealtime()
        if (now - (lastTry[beacon.deviceId] ?: 0) < 4_000 || !busy.add(beacon.deviceId)) return
        lastTry[beacon.deviceId] = now
        scope.launch(Dispatchers.IO) {
            try {
                SocketLink.connect(host, beacon.port).use { client(it, "Wi-Fi") }
            } catch (e: Exception) {
            } finally {
                busy.remove(beacon.deviceId)
            }
        }
    }

    // --- Bluetooth ---

    private fun onFound(endpoint: String, name: String) {
        val p = name.split("|")
        val invite = wanted
        if (p[0] == "J") {
            if (invite != null && p.getOrNull(1) == invite.sessionId) {
                wanted = null
                nearby?.connect(endpoint, "katılan")
            }
            return
        }
        val key = me?.key.orEmpty()
        if (p.size != 4 || p[0] != "S" || key.isEmpty() || p[1] != Crypto.tag(key) || p[2] == me?.deviceId) return
        seen[p[2]] = endpoint to p[3]
        maybeConnect(p[2])
    }

    /** İki taraf birden aramasın: yalnız kimliği küçük olan bağlanır. */
    private fun maybeConnect(device: String) {
        val profile = me ?: return
        val (endpoint, theirs) = seen[device] ?: return
        if (profile.deviceId > device || theirs == digest) return
        val now = SystemClock.elapsedRealtime()
        if (now - (lastTry["bt$device"] ?: 0) < 8_000 || !busy.add("bt:$endpoint")) return
        lastTry["bt$device"] = now
        nearby?.connect(endpoint, profile.deviceId)
    }

    private fun onNearbyLink(link: Link, incoming: Boolean, endpoint: String) {
        val joining = wantedEndpoint
        if (!incoming && joining != null) {
            joining.complete(link)
            return
        }
        scope.launch(Dispatchers.IO) {
            try {
                link.use { if (incoming) serve(it) else client(it, "Bluetooth") }
            } catch (e: Exception) {
            } finally {
                busy.remove("bt:$endpoint")
            }
        }
    }

    // --- Aileye üye ekleme ve katılma ---

    /** Davet üretir. Ne Wi-Fi ne Bluetooth varsa null. */
    suspend fun host(result: (JoinResult) -> Unit): InviteGate? {
        profiles.ensureKey()
        me = profiles.profile.first()
        val profile = me ?: return null
        restart()
        val addresses = Lan.addresses()
        val port = server?.port ?: 0
        if ((addresses.isEmpty() || port == 0) && nearby == null) return null
        val invite = Invite.create(profile.name).copy(port = port, addresses = addresses)
        onJoined = result
        return InviteGate(invite, SystemClock::elapsedRealtime).also {
            gate = it
            announce()
        }
    }

    private fun finishInvite(result: JoinResult) {
        val callback = onJoined
        cancel()
        callback?.invoke(result)
    }

    fun cancel() {
        gate = null
        onJoined = null
        wanted = null
        wantedEndpoint?.cancel()
        wantedEndpoint = null
        announce()
    }

    /** Önce Wi-Fi'deki adresi dener, olmazsa Bluetooth'ta arar. */
    suspend fun join(invite: Invite): JoinResult {
        val profile = me ?: profiles.profile.first() ?: return JoinResult.Failed("Önce adınızı yazın.")
        me = profile
        for (host in invite.addresses) {
            val link = withContext(Dispatchers.IO) {
                runCatching { SocketLink.connect(host, invite.port) }.getOrNull()
            } ?: continue
            return guarded { joinOver(link, "Wi-Fi", invite, profile) }
        }
        if (nearby == null) restart()
        val radio = nearby ?: return JoinResult.Failed(
            "Diğer telefona ulaşılamadı. İki telefonu aynı Wi-Fi ağına bağlayın ya da ikisinde de Bluetooth'u açın."
        )
        return guarded { joinByBluetooth(radio, invite, profile) }
    }

    private suspend fun guarded(block: suspend () -> JoinResult): JoinResult {
        joining = true
        return try {
            block()
        } finally {
            joining = false
            wanted = null
            wantedEndpoint = null
            restart()
        }
    }

    private suspend fun joinByBluetooth(radio: NearbyPeers, invite: Invite, profile: Profile): JoinResult {
        val found = CompletableDeferred<Link>()
        wantedEndpoint = found
        wanted = invite
        radio.discover()
        val link = withTimeoutOrNull(45_000) { found.await() }
        return if (link == null) JoinResult.Failed(
            "Diğer telefon bulunamadı. İki telefonu yaklaştırıp yeni bir QR kodla deneyin."
        ) else joinOver(link, "Bluetooth", invite, profile)
    }

    private suspend fun joinOver(link: Link, via: String, invite: Invite, profile: Profile): JoinResult =
        withContext(Dispatchers.IO) {
            try {
                link.use {
                    var cabinet: Cabinet? = null
                    val channel = SecureChannel.client(it, SecureChannel.MODE_JOIN, invite.secret)
                    val peer = SyncSession.client(channel, profile.name, store) { received ->
                        cabinet = received
                        runBlocking {
                            profiles.joinCabinet(received.id, received.name, received.key)
                            // Katılmadan önce bu telefonda eklenenler de ortak dolaba geçer.
                            AppDatabase.get(context).medicines().moveAll(received.id)
                        }
                        me = profile.copy(cabinetId = received.id, cabinetName = received.name, key = received.key, admin = false)
                    }
                    if (cabinet == null) throw IOException("Aile bilgisi gelmedi")
                    done(peer, via)
                    JoinResult.Ok(peer, via)
                }
            } catch (e: Exception) {
                JoinResult.Failed("Bağlantı yarıda kaldı. Yeni bir QR kodla yeniden deneyin.")
            }
        }

    companion object {
        @Volatile private var instance: SyncEngine? = null

        /** Ana iş parçacığından çağrılır. */
        fun get(context: Context): SyncEngine =
            instance ?: SyncEngine(context.applicationContext).also { instance = it }
    }
}
