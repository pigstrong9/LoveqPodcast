package cn.loveq.podcast.cluster

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.math.BigInteger
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.Signature
import java.security.interfaces.RSAPublicKey
import javax.crypto.Cipher

/**
 * 车机 ADB 认的钥匙与签名格式。
 *
 * 这层是**零容错**的：adbd 拿公钥比对、用 RSA 验签，格式差一个字节就是「连上了但一直要求授权」。
 * 更糟的是 pubkey 格式是 adb 自己的 `RSAPublicKey` 结构体（不是标准 X.509），
 * 所以这里用**结构断言 + 用 JCE 反向验签**两种方式把它钉死。
 */
class AdbKeysTest {

    @get:Rule
    val temp = TemporaryFolder()

    @Test
    fun `生成一次后复用同一把钥匙`() {
        val dir = temp.newFolder("adb")

        val first = AdbKeys(dir).keys()
        val second = AdbKeys(dir).keys()   // 模拟重启后再拿一次

        assertArrayEquals(
            "每次换钥匙会让车机反复弹授权框",
            first.publicKeyBlob,
            second.publicKeyBlob
        )
        assertArrayEquals(first.sign(TOKEN), second.sign(TOKEN))
    }

    @Test
    fun `公钥 blob 是 524 字节且尾部是指数 65537`() {
        val blob = AdbKeys(temp.newFolder("adb2")).keys().publicKeyBlob

        assertEquals(524, blob.size)                       // 4 + 4 + 64*4 + 64*4 + 4
        val buf = ByteBuffer.wrap(blob).order(ByteOrder.LITTLE_ENDIAN)
        assertEquals(64, buf.int)                          // 模数按 32 位字计数
        assertEquals(65537, blob.copyOfRange(520, 524).let {
            ByteBuffer.wrap(it).order(ByteOrder.LITTLE_ENDIAN).int
        })
    }

    @Test
    fun `从 blob 里能还原出模数`() {
        val keys = AdbKeys(temp.newFolder("adb3")).keys()
        val blob = keys.publicKeyBlob
        val modulus = (keys.publicKey as RSAPublicKey).modulus

        // n[] 是小端 32 位字数组，从偏移 8 开始共 64 个字
        val words = ByteBuffer.wrap(blob, 8, 256).order(ByteOrder.LITTLE_ENDIAN)
        val rebuilt = BigInteger(1, ByteArray(256).also { bytes ->
            // 小端 → 大端
            val le = ByteArray(256).also { words.get(it) }
            for (i in 0 until 256) bytes[i] = le[255 - i]
        })

        assertEquals(modulus, rebuilt)
    }

    @Test
    fun `n0inv 满足 adbd 的校验条件`() {
        val keys = AdbKeys(temp.newFolder("adb4")).keys()
        val blob = keys.publicKeyBlob
        val buf = ByteBuffer.wrap(blob).order(ByteOrder.LITTLE_ENDIAN)
        val n0 = BigInteger(1, blob.copyOfRange(8, 12).reversedArray())   // 最低 32 位
        val n0inv = buf.getInt(4).toLong() and 0xFFFFFFFFL

        // adbd 要求 n0 * (-n0inv) ≡ 1 (mod 2^32)，即 n0 * n0inv ≡ -1
        val product = n0.toLong() * n0inv and 0xFFFFFFFFL
        assertEquals(0xFFFFFFFFL, product)
    }

    @Test
    fun `签名是 adbd 认的 PKCS1 v1_5 格式`() {
        val keys = AdbKeys(temp.newFolder("adb5")).keys()
        val signature = keys.sign(TOKEN)

        assertEquals("2048 位钥匙的签名必须是 256 字节", 256, signature.size)

        // adbd 用 RSA_verify(NID_sha1, token) 验签：解出来必须是
        // PKCS#1 v1.5 结构里的 DigestInfo。这里用公钥解签名再逐字比对，
        // 而不是用 SHA1withRSA 反验 —— 因为 adbd 的 token 本身就是待签摘要，
        // 客户端**不再自己算一遍 SHA-1**（照 DiPlay 在 DiLink 4/5 上的做法）。
        val cipher = Cipher.getInstance("RSA/ECB/PKCS1Padding")
        cipher.init(Cipher.DECRYPT_MODE, keys.publicKey)
        val digestInfo = cipher.doFinal(signature)

        val expectedPrefix = byteArrayOf(
            0x30, 0x21, 0x30, 0x09, 0x06, 0x05, 0x2b, 0x0e, 0x03, 0x02, 0x1a, 0x05, 0x00, 0x04, 0x14
        )
        assertArrayEquals("DigestInfo 前缀不对，adbd 会拒绝", expectedPrefix, digestInfo.copyOfRange(0, 15))
        assertArrayEquals("摘要内容应是 adbd 给的 token 原文", TOKEN, digestInfo.copyOfRange(15, 35))
    }

    @Test
    fun `签名内容随 token 变化`() {
        val keys = AdbKeys(temp.newFolder("adb6")).keys()
        assertTrue(!keys.sign(TOKEN).contentEquals(keys.sign(ByteArray(20) { 7 })))
    }

    @Test
    fun `公钥文本带用户名后缀，供车机弹窗显示`() {
        val keys = AdbKeys(temp.newFolder("adb7")).keys()
        val text = keys.publicKeyText()

        val base64 = text.substringBefore(' ')
        // 524 字节 → base64 700 字符，解回来必须分毫不差
        assertEquals(700, base64.length)
        assertArrayEquals(keys.publicKeyBlob, java.util.Base64.getDecoder().decode(base64))
        assertTrue("要有用户名，否则车机弹窗里是一行空白", text.endsWith(" loveq@headunit"))
    }

    private companion object {
        val TOKEN = ByteArray(20) { it.toByte() }
    }
}
