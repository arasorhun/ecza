package com.eczadolabi.sync

import java.io.File
import java.io.IOException
import java.nio.ByteBuffer

/**
 * APK'yı şifreli hat üzerinden parça parça aktarır. Her parça onaylanır:
 * bellek şişmez ve yavaş Bluetooth'ta gönderen önden koşmaz.
 */
object UpdateTransfer {
    private const val CHUNK = 128 * 1024
    private const val LIMIT = 200L * 1024 * 1024
    private val OK = byteArrayOf(1)

    fun serve(channel: SecureChannel, file: File) {
        channel.receive() // istek; anahtar burada doğrulanır
        channel.send(ByteBuffer.allocate(8).putLong(file.length()).array())
        file.inputStream().use { input ->
            val buffer = ByteArray(CHUNK)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                channel.send(buffer.copyOf(read))
                channel.receive()
            }
        }
        channel.awaitClose()
    }

    fun fetch(channel: SecureChannel, target: File, progress: (Int) -> Unit) {
        channel.send(OK)
        val size = channel.receive()
        if (size.size != 8) throw IOException("Geçersiz yanıt")
        val total = ByteBuffer.wrap(size).long
        if (total <= 0 || total > LIMIT) throw IOException("Geçersiz boyut")
        var got = 0L
        target.outputStream().use { out ->
            while (got < total) {
                val part = channel.receive()
                if (part.isEmpty() || got + part.size > total) throw IOException("Geçersiz veri")
                out.write(part)
                got += part.size
                channel.send(OK)
                progress((got * 100 / total).toInt())
            }
        }
    }
}
