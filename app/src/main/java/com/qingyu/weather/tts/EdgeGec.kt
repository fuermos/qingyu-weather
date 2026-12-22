package com.qingyu.weather.tts

/**
 * Edge TTS Sec-MS-GEC v2 token 计算。
 *
 * 移植自 MIT 许可的 io.github.whitemagic2014:tts-edge-java (1.3.4) 的 EdgeGec.java，
 * 原始项目: https://github.com/whitemagic2014/tts-edge-java
 * MIT License — Copyright (c) 2019 magic chen
 * 许可全文随 APK 打包于 assets/licenses/MIT-tts-edge-java.txt
 *
 * 该算法依赖微软在线接口，可能随时变更；合成失败时会回退到系统 TTS。
 */
object EdgeGec {
    private val INITIAL = hexInts(
        "6A09E667", "BB67AE85", "3C6EF372", "A54FF53A",
        "510E527F", "9B05688C", "1F83D9AB", "5BE0CD19"
    )

    private val RESUME_STATE = hexInts(
        "FD9FBEA2", "91243CE7", "BE499094", "CD2E1E0A",
        "6C006F49", "04BD35AB", "FEB0A7E4", "03EFFBD2"
    )

    private val SCHEDULE = hexInts(
        "EB24BF9E", "1558691F", "A0C09EE2", "0CFA32BA", "A622EE8C", "D1DD9491", "C0DD25A0",
        "F9E70AB6", "F0C31573", "7058CE4E", "7188E606", "00E5AB33", "D258B060", "72766564"
    )

    private val ROUNDS = hexInts(
        "428A2F98", "71374491", "B5C0FBCF", "E9B5DBA5", "3956C25B", "59F111F1", "923F82A4", "AB1C5ED5",
        "D807AA98", "12835B01", "243185BE", "550C7DC3", "72BE5D74", "80DEB1FE", "9BDC06A7", "C19BF174",
        "E49B69C1", "EFBE4786", "0FC19DC6", "240CA1CC", "2DE92C6F", "4A7484AA", "5CB0A9DC", "76F988DA",
        "983E5152", "A831C66D", "B00327C8", "BF597FC7", "C6E00BF3", "D5A79147", "06CA6351", "14292967",
        "27B70A85", "2E1B2138", "4D2C6DFC", "53380D13", "650A7354", "766A0ABB", "81C2C92E", "92722C85",
        "A2BFE8A1", "A81A664B", "C24B8B70", "C76C51A3", "D192E819", "D6990624", "F40E3585", "106AA070",
        "19A4C116", "1E376C08", "2748774C", "34B0BCB5", "391C0CB3", "4ED8AA4A", "5B9CCA4F", "682E6FF3",
        "748F82EE", "78A5636F", "84C87814", "8CC70208", "90BEFFFA", "A4506CEB", "BEF9A3F7", "C67178F2"
    )

    private val COEFFICIENTS = arrayOf(
        hexInts("E82E91B1", "B32700D0"), hexInts("44DE24C6", "88DFF51D"),
        hexInts("3BEB65BC", "29514038"), hexInts("C89C5933", "B328CBDF"),
        hexInts("8D1EC211", "D405B4D5"), hexInts("314EF5D5", "26E55F3C"),
        hexInts("E92491B1", "607801C6"), hexInts("F0A5B9D5", "82B2C1FB"),
        hexInts("06064CF3", "FA51A3DA"), hexInts("DA79FA60", "207CC464"),
        hexInts("BED20560", "3C3C74F3"), hexInts("89F9C9F8", "D2D14B61"),
        hexInts("35FA38C6", "BB04A2C1"), hexInts("CB49E3C6", "C5626167")
    )

    private fun hexInts(vararg values: String): IntArray =
        IntArray(values.size) { i -> values[i].toLong(16).toInt() }

    
    private fun ror(x: Int, n: Int): Int = (x ushr n) or (x shl (32 - n))

    private fun swap(x: Int): Int = ror(x, 16)

    private fun s0(x: Int): Int = ror(x, 7) xor ror(x, 18) xor (x ushr 3)

    private fun s1(x: Int): Int = ror(x, 17) xor ror(x, 19) xor (x ushr 10)

    private fun readBE(p: ByteArray, off: Int): Int =
        ((p[off].toInt() and 0xFF) shl 24) or
            ((p[off + 1].toInt() and 0xFF) shl 16) or
            ((p[off + 2].toInt() and 0xFF) shl 8) or
            (p[off + 3].toInt() and 0xFF)

    private fun readLE(p: ByteArray, off: Int): Int =
        ((p[off + 3].toInt() and 0xFF) shl 24) or
            ((p[off + 2].toInt() and 0xFF) shl 16) or
            ((p[off + 1].toInt() and 0xFF) shl 8) or
            (p[off].toInt() and 0xFF)

    private fun expand(w: IntArray, first: Int) {
        for (i in first until 64) {
            w[i] = s1(w[i - 2]) + w[i - 7] + s0(w[i - 15]) + w[i - 16]
        }
    }

    private fun compress(state: IntArray, w: IntArray, first: Int) {
        var a = state[0]
        var b = state[1]
        var c = state[2]
        var d = state[3]
        var e = state[4]
        var f = state[5]
        var g = state[6]
        var h = state[7]

        for (i in first until 64) {
            val k = if (first == 14 && i == 14) 0xC9DC06A7.toInt() else ROUNDS[i]
            val t1 = h + (ror(e, 6) xor ror(e, 11) xor ror(e, 25)) +
                (g xor (e and (f xor g))) + k + w[i]
            val t2 = (ror(a, 2) xor ror(a, 13) xor ror(a, 22)) +
                ((a and b) or (c and (a or b)))
            h = g
            g = f
            f = e
            e = d + t1
            d = c
            c = b
            b = a
            a = t1 + t2
        }

        val work = intArrayOf(a, b, c, d, e, f, g, h)
        for (i in 0 until 8) {
            state[i] = (if (first == 14) INITIAL[i] else state[i]) + work[i]
        }
    }

    fun generateToken(fileTime: Long): String {
        // 向下取整到 5 分钟块
        val time = fileTime - (fileTime % 3000000000L)
        val dataStr = time.toString() + "6A5AA1D4EAFF4E9FB37E23D68491D6F4"
        val bytes = dataStr.toByteArray(Charsets.US_ASCII)
        val len = bytes.size

        val w = IntArray(64)
        w[14] = ((bytes[0].toInt() and 0xFF) shl 16) or
            ((bytes[1].toInt() and 0xFF) shl 8) or
            (bytes[2].toInt() and 0xFF)
        w[15] = readBE(bytes, 3)

        for (i in 16 until 30) {
            var v = SCHEDULE[i - 16]
            if (i - 2 >= 14) v += s1(w[i - 2]) xor (if (i == 16) 0x000B92C0 else 0)
            if (i - 7 >= 14) v += w[i - 7]
            if (i - 15 >= 14) v += s0(w[i - 15]) xor (if (i == 29) 0x059C0B80 else 0)
            w[i] = v
        }
        w[30] = s1(w[28]) + w[23] + s0(w[15]) + w[14] + 0xC9DC06A7.toInt() - ROUNDS[14]
        expand(w, 31)

        val state = RESUME_STATE.copyOf()
        compress(state, w, 14)

        val padded = ByteArray(128)
        System.arraycopy(bytes, 7, padded, 0, len - 7)
        padded[len - 7] = 0x80.toByte()

        val total = ((len + 57 + 9 + 63) / 64) * 64 - 64
        val bits = (len + 57L) * 8L
        for (i in 0 until 8) {
            padded[total - 1 - i] = (bits ushr (i * 8)).toByte()
        }

        var off = 0
        while (off < total) {
            for (i in 0 until 16) {
                w[i] = readBE(padded, off + i * 4)
            }
            expand(w, 16)
            compress(state, w, 0)
            off += 64
        }

        val digest = ByteArray(32)
        for (i in 0 until 32) {
            digest[i] = (state[i / 4] ushr (24 - 8 * (i % 4))).toByte()
        }

        val ka = readLE(digest, 0) or 1
        val kb = readLE(digest, 4) or 1
        val factors = intArrayOf(ka * 0x82893933.toInt(), kb * 0x82893933.toInt())
        val terms = IntArray(32)
        val offsets = IntArray(32)
        var count = 14

        for (i in 0 until 14) {
            terms[i] = COEFFICIENTS[i][0] * factors[i % 2]
            offsets[i] = COEFFICIENTS[i][1]
        }

        val input = ByteArray(72)
        System.arraycopy(bytes, 0, input, 1, len)
        val words = ((len + 1 + 7) / 8) * 2

        for (i in 0 until words) {
            val word = readLE(input, i * 4)
            terms[count] = word * (if (i % 2 != 0) kb else ka)
            offsets[count] = swap(word) * (if (i % 2 != 0) 0xC31713DB.toInt() else 0xEF0569FB.toInt())
            if (i == 0) {
                terms[count] += 0xF2F90B1A.toInt() * factors[0]
                offsets[count] += 0x0B1A0000
            }
            count++
        }

        var swapAcc = 0
        var swapLast = 0
        var s = 0
        var acc = 0
        var i = 0
        while (i < count) {
            val x = terms[i]
            val y = terms[i + 1]

            val t1 = swap(offsets[i] + x)
            val q1 = t1 * 0x76F50F34
            swapAcc += swap(q1) * 0xC3EFEA97.toInt() + q1

            val t2 = swap(offsets[i + 1] + y)
            val q2 = t2 * 0x1881CE3C
            swapLast = swap(q2) * 0x35BD1EC9 + q2
            swapAcc += swapLast

            s = s * ka + x
            s = swap(s) * 0xCF98B111.toInt()
            s = swap(s) * 0x87085B9F.toInt()
            s = swap(s) * 0x12CEB96D
            s = swap(s) * 0x257E1D83
            acc += s

            var t = s * kb + y
            t = swap(t) * 0xA27416F5.toInt()
            t = swap(t) * 0xD38396FF.toInt()
            s = swap(swap(t) * 0x7C932B89) * 0xBFA49F69.toInt()
            acc += s
            i += 2
        }

        val cs = intArrayOf(swapLast xor s, swapAcc xor acc)
        val hexArray = "0123456789ABCDEF".toCharArray()
        val result = StringBuilder(81)
        for (j in 0 until 8) {
            val v = (cs[j / 4] ushr (8 * (j % 4))) and 0xFF
            result.append(hexArray[v ushr 4]).append(hexArray[v and 0x0F])
        }
        result.append('-')
        for (b in digest) {
            val v = b.toInt() and 0xFF
            result.append(hexArray[v ushr 4]).append(hexArray[v and 0x0F])
        }
        return result.toString()
    }
}