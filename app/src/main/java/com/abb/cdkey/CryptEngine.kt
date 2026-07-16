package com.abb.cdkey

import java.io.File
import java.io.InputStream
import java.io.OutputStream

/**
 * ABB RAPID 程序加密引擎
 *
 * 逆向自 cdkey_CHS.exe (ABB RobotWare CDKey Tool)
 * 算法完整还原：
 *   1. 密钥种子 = (文件名首字母toLower ASCII × 点/下划线前字符数) % 204
 *   2. PRNG: k_next = (k * 21 + 255) & 0xFF  (即 k*21 + 255 mod 256)
 *   3. 加密: out = (in + k) & 0xFF
 *   4. 解密: out = (in - k + 256) & 0xFF
 *
 * 文件格式 (fopenwrite type=1, i.e. crypt mode FD):
 *   Byte 0: 0xFD  (magic, 表示已加密)
 *   Byte 1: (filenameLen * 8) & 0xFF   (key低8位 << 3 分量)
 *   Byte 2: filenameLen >> 5           (key高位分量)
 *   Byte 3: seed + 0x5A               (种子字节，读取时 -0x5A 还原)
 *   Byte 4+: 加密后的数据流
 *
 * 注：原始程序有两种加密格式(0xFE/0xFD)，此处实现最完整的 0xFD 格式。
 */
object CryptEngine {

    // ── PRNG ──────────────────────────────────────────────────────────────
    // 对应 fcn.004302c0：k = (k*21 + 255) & 0xFF  (k*21 = k*16+k*4+k = k<<4+k<<2+k)
    private fun nextKey(k: Int): Int {
        val v = k * 21 + 255
        return v and 0xFF
    }

    // ── 密钥种子初始化 ─────────────────────────────────────────────────────
    // 对应 fcn.004300a0：
    //   basename = 去掉路径后的文件名
    //   firstChar = basename[0].lowercaseChar().code
    //   nameLen = 点或下划线之前的字符数（对应 strpbrk(name, "._")）
    //   seed = (firstChar * nameLen) % 204
    fun initSeed(filename: String): Int {
        val basename = filename
            .replace('\\', '/')
            .substringAfterLast('/')
        if (basename.isEmpty()) return 0
        val firstChar = basename[0].lowercaseChar().code
        // 找 '.' 或 '_' 之前的长度
        val dotIdx = basename.indexOfFirst { it == '.' || it == '_' }
        val nameLen = if (dotIdx >= 0) dotIdx else basename.length
        return (firstChar * nameLen) % 204
    }

    // ── 加密 ───────────────────────────────────────────────────────────────
    fun encrypt(input: ByteArray, filename: String): ByteArray {
        var k = initSeed(filename)
        val basename = filename.replace('\\', '/').substringAfterLast('/')
        val dotIdx = basename.indexOfFirst { it == '.' || it == '_' }
        val nameLen = if (dotIdx >= 0) dotIdx else basename.length

        val out = mutableListOf<Byte>()
        // 文件头 4 字节
        out.add(0xFD.toByte())
        out.add(((nameLen * 8) and 0xFF).toByte())
        out.add((nameLen shr 5).toByte())
        out.add(((k + 0x5A) and 0xFF).toByte())

        // 加密数据
        for (b in input) {
            k = nextKey(k)
            val enc = (b.toInt() and 0xFF + k) and 0xFF
            out.add(enc.toByte())
        }
        return out.toByteArray()
    }

    // ── 解密 ───────────────────────────────────────────────────────────────
    fun decrypt(input: ByteArray): ByteArray {
        if (input.size < 4) throw IllegalArgumentException("文件太短，不是有效的加密文件")
        val magic = input[0].toInt() and 0xFF
        if (magic != 0xFD && magic != 0xFE) throw IllegalArgumentException("文件头不匹配，不是有效的加密文件 (magic=0x${magic.toString(16)})")

        // 从文件头还原种子
        var k = ((input[3].toInt() and 0xFF) - 0x5A + 256) and 0xFF

        val out = mutableListOf<Byte>()
        for (i in 4 until input.size) {
            k = nextKey(k)
            val dec = ((input[i].toInt() and 0xFF) - k + 256) and 0xFF
            out.add(dec.toByte())
        }
        return out.toByteArray()
    }

    // ── 流式加密（用于大文件）─────────────────────────────────────────────
    fun encryptStream(input: InputStream, output: OutputStream, filename: String) {
        var k = initSeed(filename)
        val basename = filename.replace('\\', '/').substringAfterLast('/')
        val dotIdx = basename.indexOfFirst { it == '.' || it == '_' }
        val nameLen = if (dotIdx >= 0) dotIdx else basename.length

        output.write(0xFD)
        output.write((nameLen * 8) and 0xFF)
        output.write(nameLen shr 5)
        output.write((k + 0x5A) and 0xFF)

        val buf = ByteArray(8192)
        var n: Int
        while (input.read(buf).also { n = it } != -1) {
            for (i in 0 until n) {
                k = nextKey(k)
                output.write((buf[i].toInt() and 0xFF + k) and 0xFF)
            }
        }
    }

    // ── 流式解密 ───────────────────────────────────────────────────────────
    fun decryptStream(input: InputStream, output: OutputStream) {
        val header = ByteArray(4)
        if (input.read(header) < 4) throw IllegalArgumentException("文件太短")
        val magic = header[0].toInt() and 0xFF
        if (magic != 0xFD && magic != 0xFE) throw IllegalArgumentException("文件头不匹配 (0x${magic.toString(16)})")
        var k = ((header[3].toInt() and 0xFF) - 0x5A + 256) and 0xFF

        val buf = ByteArray(8192)
        var n: Int
        while (input.read(buf).also { n = it } != -1) {
            for (i in 0 until n) {
                k = nextKey(k)
                output.write(((buf[i].toInt() and 0xFF) - k + 256) and 0xFF)
            }
        }
    }

    fun isEncrypted(data: ByteArray): Boolean {
        if (data.size < 1) return false
        val magic = data[0].toInt() and 0xFF
        return magic == 0xFD || magic == 0xFE
    }
}
