package com.eczadolabi.pairing

import java.security.SecureRandom
import java.util.Base64

/**
 * QR kodun içeriği: tek kullanımlık gizli anahtar, görünen ad ve aynı Wi-Fi'deysek
 * doğrudan bağlanmak için yerel ağ adresi. Web adresi içermez.
 */
data class Invite(
    val sessionId: String,
    val secret: String,
    val hostName: String,
    val port: Int = 0,
    val addresses: List<String> = emptyList(),
) {
    fun encode(): String =
        listOf(PREFIX, sessionId, secret, port.toString(), addresses.joinToString(","), hostName).joinToString("|")

    companion object {
        private const val PREFIX = "ECZA2"
        const val LIFETIME_MS = 120_000L

        fun create(hostName: String, random: SecureRandom = SecureRandom()): Invite {
            fun token(size: Int) = ByteArray(size).also(random::nextBytes)
                .let { Base64.getUrlEncoder().withoutPadding().encodeToString(it) }
            return Invite(token(9), token(32), hostName)
        }

        /** Bizim biçimimizde olmayan QR için null döner. */
        fun decode(text: String): Invite? {
            val p = text.split("|", limit = 6)
            if (p.size != 6 || p[0] != PREFIX) return null
            if (p[1].length != 12 || p[2].length != 43) return null
            val port = p[3].toIntOrNull()?.takeIf { it in 0..65_535 } ?: return null
            val addresses = p[4].split(",").filter { it.matches(Regex("""\d{1,3}(\.\d{1,3}){3}""")) }
            return Invite(p[1], p[2], p[5], port, addresses)
        }
    }
}

/** Daveti veren taraf: süre ve tek kullanım denetimi. Süreyi yalnızca bu cihazın saati belirler. */
class InviteGate(val invite: Invite, private val clock: () -> Long) {
    private val expiresAt = clock() + Invite.LIFETIME_MS
    private var used = false

    fun remainingSeconds(): Long = ((expiresAt - clock()) / 1000).coerceAtLeast(0)

    val open: Boolean @Synchronized get() = !used && clock() < expiresAt

    /** Yalnız karşı taraf gizli anahtarı kanıtladıktan sonra çağrılır. */
    @Synchronized
    fun redeem(): Boolean = open.also { if (it) used = true }
}
