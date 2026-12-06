package cn.loveq.podcast.cluster

import java.io.File
import java.math.BigInteger
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.KeyFactory
import java.security.KeyPairGenerator
import java.security.MessageDigest
import java.security.PrivateKey
import java.security.PublicKey
import java.security.interfaces.RSAPublicKey
import java.security.spec.PKCS8EncodedKeySpec
import java.security.spec.RSAPublicKeySpec
import java.security.spec.X509EncodedKeySpec
import javax.crypto.Cipher

/**
 * 车机 ADB 用的 RSA 钥匙（自签，第一次连接时车机会弹「允许调试」）。
 *
 * 三个文件都放在应用私有目录：
 * - `adbkey.priv` PKCS#8 私钥
 * - `adbkey.x509` X.509 公钥（用来还原 [PublicKey]）
 * - `adbkey.adb`  adb 自己的 `RSAPublicKey` 结构体，adbd 只认这一种
 *
 * **不能换钥匙**：换了车机就得重新授权一次，所以生成后一直复用。
 */
internal class AdbKeys(private val dir: File) {

    class Keys(
        val privateKey: PrivateKey,
        val publicKey: PublicKey,
        val publicKeyBlob: ByteArray
    ) {

        /** adbd 发来的 20 字节 token，用 PKCS#1 v1.5 + SHA1 签（即 `SHA1withRSA` 的等价手工构造）。 */
        fun sign(token: ByteArray): ByteArray {
            // 关键：用标准 Signature("NONEwithRSA")，输入是「SHA-1 DigestInfo + token」。
            // adbd 发来的 token 本身就是它要的 20 字节 SHA-1，所以这里不再自己算哈希。
            //
            // 之前用 Cipher("RSA/ECB/NoPadding") 手工拼 PKCS#1 v1.5 再私钥加密：
            // 在 JVM（SunJCE）上没问题、单测也过，但 **Android 的 Conscrypt 不支持
            // 用私钥做 ENCRYPT_MODE**，产出的签名被 adbd 判为无效 —— DiLink 4 实车上
            // 的表现就是「每次都要求重新授权」，永远等不到 CNXN（2026-12-06）。
            val signature = java.security.Signature.getInstance("NONEwithRSA")
            signature.initSign(privateKey)
            signature.update(SHA1_DIGEST_INFO)
            signature.update(token)
            return signature.sign()
        }

        /** adb 公钥文本：`base64(blob) 用户名`。用户名会显示在车机的授权弹窗里。 */
        fun publicKeyText(): String = Base64Codec.encode(publicKeyBlob) + " " + AdbKeys.KEY_COMMENT
    }

    /** 首次调用生成并落盘，之后复用。 */
    @Synchronized
    fun keys(): Keys {
        load()?.let { return it }
        return generate()
    }

    private fun load(): Keys? = runCatching {
        val privBytes = File(dir, PRIVATE_FILE).readBytes()
        val x509Bytes = File(dir, X509_FILE).readBytes()
        val blob = File(dir, ADB_FILE).readBytes()
        if (blob.size != BLOB_SIZE) return null

        val factory = KeyFactory.getInstance("RSA")
        Keys(
            privateKey = factory.generatePrivate(PKCS8EncodedKeySpec(privBytes)),
            publicKey = factory.generatePublic(X509EncodedKeySpec(x509Bytes)),
            publicKeyBlob = blob
        )
    }.getOrNull()

    private fun generate(): Keys {
        val generator = KeyPairGenerator.getInstance("RSA").apply { initialize(KEY_BITS) }
        val pair = generator.genKeyPair()
        val blob = adbPublicKeyBlob(pair.public as RSAPublicKey)

        dir.mkdirs()
        File(dir, PRIVATE_FILE).writeBytes(pair.private.encoded)
        File(dir, X509_FILE).writeBytes(pair.public.encoded)
        File(dir, ADB_FILE).writeBytes(blob)

        return Keys(pair.private, pair.public, blob)
    }

    companion object {
        private const val KEY_BITS = 2048
        private const val WORDS = KEY_BITS / 32          // 64
        private const val BLOB_SIZE = 4 + 4 + WORDS * 4 + WORDS * 4 + 4   // 524

        private const val PRIVATE_FILE = "adbkey.priv"
        private const val X509_FILE = "adbkey.x509"
        private const val ADB_FILE = "adbkey.adb"

        /** 出现在车机授权弹窗里的名字。 */
        const val KEY_COMMENT = "loveq@headunit"

        /** PKCS#1 v1.5 里 SHA-1 的 DigestInfo 前缀（DER）。 */
        private val SHA1_DIGEST_INFO = byteArrayOf(
            0x30, 0x21, 0x30, 0x09, 0x06, 0x05, 0x2b, 0x0e, 0x03, 0x02, 0x1a, 0x05, 0x00, 0x04, 0x14
        )

        /**
         * 编码成 adb 的 `RSAPublicKey`（源码见 AOSP `adb/adb_host_auth.c`）：
         * ```
         * int len;            // n[] 的 32 位字数
         * uint32_t n0inv;     // -1 / n[0] mod 2^32
         * uint32_t n[64];     // 模数，小端字数组
         * uint32_t rr[64];    // R^2 mod n，R = 2^(len*32)
         * int exponent;
         * ```
         */
        private fun adbPublicKeyBlob(key: RSAPublicKey): ByteArray {
            val modulus = key.modulus
            val r32 = BigInteger.ONE.shiftLeft(32)
            val r = BigInteger.ONE.shiftLeft(WORDS * 32)

            val n0 = modulus.mod(r32)
            val n0inv = n0.modInverse(r32).negate().mod(r32)

            var n = modulus
            // 注意：这里必须用 valueOf(2)，不能写 BigInteger.TWO —— 那个常量是
            // Java 9 / Android API 31 才有的，在 DiLink 4（Android 10）上会抛
            // NoSuchFieldError 把进程带走（2026-12-06 实车踩过）
            var rr = r.modPow(BigInteger.valueOf(2), modulus)
            val nWords = IntArray(WORDS)
            val rrWords = IntArray(WORDS)
            for (i in 0 until WORDS) {
                n = n.divideAndRemainder(r32).let { nWords[i] = it[1].toInt(); it[0] }
                rr = rr.divideAndRemainder(r32).let { rrWords[i] = it[1].toInt(); it[0] }
            }

            val buffer = ByteBuffer.allocate(BLOB_SIZE).order(ByteOrder.LITTLE_ENDIAN)
            buffer.putInt(WORDS)
            buffer.putInt(n0inv.toInt())
            nWords.forEach(buffer::putInt)
            rrWords.forEach(buffer::putInt)
            buffer.putInt(key.publicExponent.toInt())
            return buffer.array()
        }
    }
}

/**
 * 标准 base64（带 `=` 补位）。
 *
 * 为什么不用 `java.util.Base64`：它要 API 26，本项目 minSdk 24；
 * 而 `android.util.Base64` 在 JVM 单测里是空桩，两条路都走不通。
 */
internal object Base64Codec {

    private const val ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/"

    fun encode(bytes: ByteArray): String {
        val out = StringBuilder((bytes.size + 2) / 3 * 4)
        var i = 0
        while (i < bytes.size) {
            val b0 = bytes[i].toInt() and 0xFF
            val b1 = bytes.getOrNull(i + 1)?.toInt()?.and(0xFF)
            val b2 = bytes.getOrNull(i + 2)?.toInt()?.and(0xFF)

            out.append(ALPHABET[b0 shr 2])
            out.append(ALPHABET[((b0 and 0x03) shl 4) or ((b1 ?: 0) shr 4)])
            out.append(if (b1 == null) '=' else ALPHABET[((b1 and 0x0F) shl 2) or ((b2 ?: 0) shr 6)])
            out.append(if (b2 == null) '=' else ALPHABET[b2 and 0x3F])

            i += 3
        }
        return out.toString()
    }

    /** 解码；补位符与空白直接跳过，非法字符按 0 处理（车机回来的串不该有，但不必因此崩掉）。 */
    fun decode(text: String): ByteArray {
        val out = java.io.ByteArrayOutputStream(text.length)
        var buffer = 0
        var bits = 0
        for (c in text) {
            val value = when (c) {
                in 'A'..'Z' -> c - 'A'
                in 'a'..'z' -> c - 'a' + 26
                in '0'..'9' -> c - '0' + 52
                '+' -> 62
                '/' -> 63
                '=', '\n', '\r', ' ', '\t' -> -1
                else -> 0
            }
            if (value < 0) continue
            buffer = (buffer shl 6) or value
            bits += 6
            if (bits >= 8) {
                bits -= 8
                out.write((buffer shr bits) and 0xFF)
            }
        }
        return out.toByteArray()
    }
}
