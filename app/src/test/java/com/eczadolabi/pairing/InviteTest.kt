package com.eczadolabi.pairing

import org.junit.Assert.*
import org.junit.Test

class InviteTest {
    private val token = byteArrayOf(1, 2, 3)
    private var now = 1_000L
    private fun gate() = InviteGate(Invite.create("Baba")) { now }
    private fun InviteGate.proof(t: ByteArray = token) = Proof.create(invite.secret, "join", "cihaz", t)

    @Test fun qrRoundTrip() {
        val invite = Invite.create("Anne | Şükran")
        assertEquals(invite, Invite.decode(invite.encode()))
    }

    @Test fun foreignQrRejected() {
        assertNull(Invite.decode("https://example.com"))
        assertNull(Invite.decode("ECZA1|a|b|c"))
    }

    @Test fun invitesAreUnique() {
        assertNotEquals(Invite.create("a").secret, Invite.create("a").secret)
    }

    @Test fun singleUse() {
        val g = gate()
        assertEquals(InviteGate.Result.OK, g.redeem("cihaz", g.proof(), token))
        assertEquals(InviteGate.Result.USED, g.redeem("cihaz", g.proof(), token))
    }

    @Test fun expires() {
        val g = gate()
        now += Invite.LIFETIME_MS
        assertEquals(InviteGate.Result.EXPIRED, g.redeem("cihaz", g.proof(), token))
    }

    @Test fun proofFromAnotherConnectionRejected() {
        val g = gate()
        assertEquals(InviteGate.Result.BAD_PROOF, g.redeem("cihaz", g.proof(byteArrayOf(9)), token))
    }

    @Test fun hostAndJoinProofsDiffer() {
        assertNotEquals(Proof.create("s", "join", "d", token), Proof.create("s", "host", "d", token))
    }
}
