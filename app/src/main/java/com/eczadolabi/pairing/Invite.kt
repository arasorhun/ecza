package com.eczadolabi.pairing

import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/** QR kodun içeriği. Web adresi veya kişisel kimlik bilgisi içermez (yalnızca görünen ad). */
data class Invite(val sessionId: String, val secret: String, val hostName: String) {
    fun encode(): String = listOf(PREFIX, sessionId, secret, hostName).joinToString("|")

    companion object {
        private const val PREFIX = "ECZA1"
        const val LIFETIME_MS = 120_000L

        fun create(hostName: String, random: SecureRandom = SecureRandom()): Invite {
            fun token(size: Int) = ByteArray(size).also(random::nextBytes)
                .let { Base64.getUrlEncoder().withoutPadding().encodeToString(it) }
            return Invite(token(9), token(32), hostName)
        }

        /** Bizim biçimimizde olmayan QR için null döner. */
        fun decode(text: String): Invite? {
            val parts = text.split("|", limit = 4)
            if (parts.size != 4 || parts[0] != PREFIX) return null
            if (parts[1].length != 12 || parts[2].length != 43) return null
            return Invite(parts[1], parts[2], parts[3])
        }
    }
}

/**
 * Karşı tarafın QR'ı gerçekten gördüğünü kanıtlar. authToken her Nearby bağlantısında
 * farklıdır; bu yüzden bir kanıt başka bağlantıda tekrar kullanılamaz.
 */
object Proof {
    fun create(secret: String, role: String, deviceId: String, authToken: ByteArray): String {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(secret.toByteArray(), "HmacSHA256"))
        mac.update("$role\u0000$deviceId\u0000".toByteArray())
        return Base64.getEncoder().encodeToString(mac.doFinal(authToken))
    }

    fun matches(expected: String, actual: String): Boolean =
        MessageDigest.isEqual(expected.toByteArray(), actual.toByteArray())
}

/** Daveti veren taraf: süre ve tek kullanım denetimi. Süreyi yalnızca bu cihazın saati belirler. */
class InviteGate(val invite: Invite, private val clock: () -> Long) {
    enum class Result { OK, EXPIRED, USED, BAD_PROOF }

    private val expiresAt = clock() + Invite.LIFETIME_MS
    private var used = false

    fun remainingSeconds(): Long = ((expiresAt - clock()) / 1000).coerceAtLeast(0)

    @Synchronized
    fun redeem(deviceId: String, proof: String, authToken: ByteArray): Result = when {
        used -> Result.USED
        clock() >= expiresAt -> Result.EXPIRED
        !Proof.matches(Proof.create(invite.secret, "join", deviceId, authToken), proof) -> Result.BAD_PROOF
        else -> Result.OK.also { used = true }
    }
}
