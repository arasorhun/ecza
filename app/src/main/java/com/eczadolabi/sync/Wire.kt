package com.eczadolabi.sync

import java.io.Closeable
import java.io.IOException
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/** Wi-Fi ya da Bluetooth fark etmez: sırayı koruyan, küçük paketler taşıyan bir hat. */
interface Link : Closeable {
    fun send(frame: ByteArray)

    /** Sıradaki paketi bekler; hat kapanır ya da süre dolarsa IOException atar. */
    fun receive(): ByteArray
}

object Crypto {
    private val random = SecureRandom()

    fun random(size: Int) = ByteArray(size).also(random::nextBytes)

    fun hmac(key: ByteArray, vararg parts: ByteArray): ByteArray {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(key, "HmacSHA256"))
        parts.forEach(mac::update)
        return mac.doFinal()
    }

    /** Anahtarı açığa vurmadan "aynı aile miyiz" sorusunu yanıtlayan kısa etiket. */
    fun tag(value: String): String =
        MessageDigest.getInstance("SHA-256").digest("ecza:$value".toByteArray())
            .take(8).joinToString("") { "%02x".format(it) }

    fun newKey(): String = random(32).joinToString("") { "%02x".format(it) }
}

/**
 * Hattın üstünde şifreli konuşma. İki taraf da aynı gizli anahtarı bilmiyorsa
 * ilk paket çözülemez ve bağlantı kesilir.
 */
class SecureChannel private constructor(
    private val link: Link,
    private val sendKey: ByteArray,
    private val receiveKey: ByteArray,
) : Closeable {
    private var sent = 0L
    private var received = 0L

    fun send(message: ByteArray) {
        var from = 0
        do {
            val to = minOf(from + CHUNK, message.size)
            val plain = ByteArray(to - from + 1)
            plain[0] = if (to < message.size) 1 else 0
            message.copyInto(plain, 1, from, to)
            link.send(crypt(Cipher.ENCRYPT_MODE, sendKey, sent++, plain))
            from = to
        } while (from < message.size)
    }

    fun receive(): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        while (true) {
            val plain = try {
                crypt(Cipher.DECRYPT_MODE, receiveKey, received++, link.receive())
            } catch (e: java.security.GeneralSecurityException) {
                throw IOException("Doğrulanamadı", e)
            }
            if (plain.isEmpty() || out.size() + plain.size > LIMIT) throw IOException("Geçersiz veri")
            out.write(plain, 1, plain.size - 1)
            if (plain[0].toInt() == 0) return out.toByteArray()
        }
    }

    /** Son mesajı biz gönderdiysek, karşı taraf kapatana kadar bekle ki paket yolda kalmasın. */
    fun awaitClose() {
        try {
            link.receive()
        } catch (_: IOException) {
        }
    }

    override fun close() = link.close()

    private fun crypt(mode: Int, key: ByteArray, counter: Long, data: ByteArray): ByteArray {
        val nonce = java.nio.ByteBuffer.allocate(12).putInt(0).putLong(counter).array()
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(mode, SecretKeySpec(key, "AES"), GCMParameterSpec(128, nonce))
        return cipher.doFinal(data)
    }

    companion object {
        /** Nearby'nin paket sınırının (32 KB) altında. */
        private const val CHUNK = 24_000
        private const val LIMIT = 64 * 1024 * 1024
        private val MAGIC = "ECZ6".toByteArray()
        const val MODE_SYNC: Byte = 1
        const val MODE_JOIN: Byte = 2
        /** Aile telefonundan yeni sürümü indirme. Yalnız yeni sürüm bildiren telefona açılır. */
        const val MODE_UPDATE: Byte = 3

        fun client(link: Link, mode: Byte, secret: String): SecureChannel {
            val mine = Crypto.random(16)
            link.send(MAGIC + mode + mine)
            val theirs = link.receive()
            if (theirs.size != 16) throw IOException("Geçersiz yanıt")
            return SecureChannel(link, key(secret, "c2s", mine, theirs), key(secret, "s2c", mine, theirs))
        }

        /** secretFor: bu türden bağlantı şu an kabul edilmiyorsa null. */
        fun server(link: Link, secretFor: (Byte) -> String?): Pair<Byte, SecureChannel> {
            val hello = link.receive()
            if (hello.size != 21 || !hello.copyOfRange(0, 4).contentEquals(MAGIC)) throw IOException("Geçersiz istek")
            val mode = hello[4]
            val secret = secretFor(mode) ?: throw IOException("Kabul edilmiyor")
            val theirs = hello.copyOfRange(5, 21)
            val mine = Crypto.random(16)
            link.send(mine)
            return mode to SecureChannel(link, key(secret, "s2c", theirs, mine), key(secret, "c2s", theirs, mine))
        }

        private fun key(secret: String, direction: String, client: ByteArray, server: ByteArray) =
            Crypto.hmac(secret.toByteArray(), direction.toByteArray(), client, server)
    }
}
