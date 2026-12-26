package com.eczadolabi.pairing

import org.junit.Assert.*
import org.junit.Test

class InviteTest {
    @Test fun qrMetniGeriOkunur() {
        val invite = Invite.create("Ay|şe").copy(port = 4000, addresses = listOf("192.168.1.5", "10.0.0.2"))
        assertEquals(invite, Invite.decode(invite.encode()))
    }

    @Test fun yabanciVeyaEskiQrReddedilir() {
        assertNull(Invite.decode("https://ornek.com"))
        assertNull(Invite.decode("ECZA1|abcdefghijkl|" + "a".repeat(43) + "|Ali"))
    }

    @Test fun davetTekKullanimlik() {
        val gate = InviteGate(Invite.create("A")) { 0 }
        assertTrue(gate.redeem())
        assertFalse(gate.redeem())
    }

    @Test fun davetSuresiDolar() {
        var now = 0L
        val gate = InviteGate(Invite.create("A")) { now }
        now = Invite.LIFETIME_MS
        assertFalse(gate.redeem())
    }
}
