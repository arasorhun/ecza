package com.eczadolabi.sync

import java.io.File
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread
import org.junit.Assert.assertArrayEquals
import org.junit.Test

class UpdateTransferTest {
    private class Pipe(val inbox: LinkedBlockingQueue<ByteArray>, val other: LinkedBlockingQueue<ByteArray>) : Link {
        override fun send(frame: ByteArray) { other.put(frame) }
        override fun receive(): ByteArray = inbox.poll(5, TimeUnit.SECONDS)?.takeIf { it.isNotEmpty() }
            ?: throw java.io.IOException("kapandı")
        override fun close() { other.put(ByteArray(0)) }
    }

    @Test fun dosyaAynenAktarilir() {
        val a = LinkedBlockingQueue<ByteArray>()
        val b = LinkedBlockingQueue<ByteArray>()
        val source = File.createTempFile("kaynak", ".apk").apply { writeBytes(ByteArray(300_000) { (it * 7).toByte() }) }
        val target = File.createTempFile("hedef", ".apk")
        val server = thread {
            val (_, channel) = SecureChannel.server(Pipe(a, b)) { "gizli" }
            UpdateTransfer.serve(channel, source)
        }
        val link = Pipe(b, a)
        UpdateTransfer.fetch(SecureChannel.client(link, SecureChannel.MODE_UPDATE, "gizli"), target) {}
        link.close()
        server.join(5_000)
        assertArrayEquals(source.readBytes(), target.readBytes())
    }
}
