package com.keykey.config

/**
 * KeyKey USB 通訊協定（由原 Windows 版 KeyKey-USB.exe V1.0.0 還原）。
 *
 * 原程式用 hidapi 寫入 65 bytes 陣列，第 0 byte 是 report ID (0)，
 * 實際送上 USB 的是後面 64 bytes。本檔所有 build* 函式都直接回傳 64 bytes 的線上資料。
 */
object Protocol {
    const val VID = 0x5262          // 21090
    const val PID = 0x4B55          // 19285
    const val HID_INTERFACE = 1
    const val REPORT_LEN = 64

    const val CMD_TYPE_KEY = 1
    const val CMD_TYPE_RGB = 2
    const val CMD_TYPE_FUN = 3

    const val KEY_ONE_KEY = 1
    const val KEY_MACRO = 2

    const val TYPE_KEYBOARD = 1
    const val TYPE_CONSUMER = 2
    const val TYPE_MOUSE = 3

    const val LOOP_INFINITE = 255
    const val LOOP_WHILE_HELD = 254

    const val KEY_COUNT = 2
    const val MACRO_KEY_ROWS = 12
    const val MACRO_MOUSE_ROWS = 7

    /** 按鍵選擇器的結果，對應原程式 keyboardWin.keyCode[0..4]。 */
    data class KeyCode(
        val type: Int = 0,   // 1 鍵盤 / 2 多媒體 / 3 滑鼠
        val b1: Int = 0,     // 鍵盤: modifier；多媒體: usage 低位；滑鼠: 按鍵 bitmask
        val b2: Int = 0,     // 鍵盤: keycode；多媒體: usage 高位；滑鼠: X 位移
        val b3: Int = 0,     // 滑鼠: Y 位移
        val b4: Int = 0,     // 滑鼠: 滾輪
        val label: String = ""
    ) {
        val isEmpty get() = type == 0
    }

    data class MacroKeyStep(val mod: Int, val key: Int, val pressTicks: Int, val delayTicks: Int, val label: String = "")
    data class MacroMouseStep(val buttons: Int, val x: Int, val y: Int, val wheel: Int, val pressTicks: Int, val delayTicks: Int, val label: String = "")

    enum class RgbMode(val m1: Int, val m2: Int, val label: String) {
        PRESS_LUCKY1(1, 1, "按下亮・幸運色1"),
        PRESS_LUCKY2(1, 3, "按下亮・幸運色2"),
        PRESS_FIXED(1, 2, "按下亮・指定色"),
        NIGHT_RAINBOW(2, 3, "小夜燈・彩虹色"),
        NIGHT_FIXED(2, 1, "小夜燈・指定色"),
        NIGHT_BREATH(2, 2, "小夜燈・指定色呼吸燈"),
        OFF(4, 0, "關燈")
    }

    /** 65-byte 原始陣列 → 64-byte 線上資料 */
    private fun wire(raw: ByteArray): ByteArray {
        val out = ByteArray(REPORT_LEN)
        System.arraycopy(raw, 1, out, 0, minOf(raw.size - 1, REPORT_LEN))
        return out
    }

    private fun b(v: Int) = (v and 0xFF).toByte()

    /** 單鍵設定。keyIndex: 0 = 第 1 鍵, 1 = 第 2 鍵 */
    fun buildSingleKey(keyIndex: Int, k: KeyCode, layer: Int = 0): ByteArray {
        require(!k.isEmpty) { "未選擇按鍵" }
        val r = ByteArray(65)
        r[1] = b(CMD_TYPE_KEY); r[2] = b(layer); r[3] = b(keyIndex); r[4] = b(KEY_ONE_KEY)
        r[5] = b(k.type); r[6] = b(k.b1); r[7] = b(k.b2); r[8] = b(k.b3); r[9] = b(k.b4)
        return wire(r)
    }

    fun buildKeyboardMacro(keyIndex: Int, loop: Int, steps: List<MacroKeyStep?>, layer: Int = 0): ByteArray {
        require(steps.size <= MACRO_KEY_ROWS)
        val r = ByteArray(65)
        r[1] = b(CMD_TYPE_KEY); r[2] = b(layer); r[3] = b(keyIndex); r[4] = b(KEY_MACRO)
        r[5] = b(TYPE_KEYBOARD); r[6] = b(loop)
        steps.forEachIndexed { i, s ->
            if (s != null) {
                val o = 7 + i * 4
                r[o] = b(s.mod); r[o + 1] = b(s.key); r[o + 2] = b(s.pressTicks); r[o + 3] = b(s.delayTicks)
            }
        }
        return wire(r)
    }

    fun buildMouseMacro(keyIndex: Int, loop: Int, steps: List<MacroMouseStep?>, layer: Int = 0): ByteArray {
        require(steps.size <= MACRO_MOUSE_ROWS)
        val r = ByteArray(65)
        r[1] = b(CMD_TYPE_KEY); r[2] = b(layer); r[3] = b(keyIndex); r[4] = b(KEY_MACRO)
        r[5] = b(TYPE_MOUSE); r[6] = b(loop)
        steps.forEachIndexed { i, s ->
            if (s != null) {
                val o = 7 + i * 6
                r[o] = b(s.buttons); r[o + 1] = b(s.x); r[o + 2] = b(s.y); r[o + 3] = b(s.wheel)
                r[o + 4] = b(s.pressTicks); r[o + 5] = b(s.delayTicks)
            }
        }
        return wire(r)
    }

    /** hue 0..359（-1 = 無色相）, sat/light 0..255（同 Qt QColor HSL） */
    fun buildRgb(ledIndex: Int, hue: Int, sat: Int, light: Int, mode: RgbMode): ByteArray {
        val r = ByteArray(65)
        val h = if (hue < 0) 0 else hue
        r[1] = b(CMD_TYPE_RGB); r[2] = b(ledIndex)
        r[3] = b(h shr 8); r[4] = b(h)
        r[5] = b(sat); r[6] = b(light)
        r[7] = b(mode.m1); r[8] = b(mode.m2)
        return wire(r)
    }

    fun buildGetVersion(): ByteArray = wire(byteArrayOf(0, CMD_TYPE_FUN.toByte(), 4, 0, 0, 0, 0, 0, 0))

    /** 回傳 "Vx.y.z"，格式不符回傳 null */
    fun parseVersion(resp: ByteArray?): String? {
        if (resp == null || resp.size < 5) return null
        if (resp[0].toInt() != CMD_TYPE_FUN || resp[1].toInt() != 4) return null
        return "V${resp[2].toInt() and 0xFF}.${resp[3].toInt() and 0xFF}.${resp[4].toInt() and 0xFF}"
    }

    /** 帶正負號位移 → 原程式的二補數 byte */
    fun signed(v: Int): Int = v and 0xFF

    // ---------- 顏色：與 Qt QColor 的 HSL 定義一致 ----------
    data class Hsl(val h: Int, val s: Int, val l: Int)

    fun rgbToQtHsl(r: Int, g: Int, bl: Int): Hsl {
        val rf = r / 255.0; val gf = g / 255.0; val bf = bl / 255.0
        val max = maxOf(rf, gf, bf); val min = minOf(rf, gf, bf)
        val l = (max + min) / 2
        val d = max - min
        if (d == 0.0) return Hsl(-1, 0, Math.round(l * 255).toInt())
        val s = if (l < 0.5) d / (max + min) else d / (2 - max - min)
        var h = when (max) {
            rf -> (gf - bf) / d
            gf -> 2 + (bf - rf) / d
            else -> 4 + (rf - gf) / d
        } * 60
        if (h < 0) h += 360
        return Hsl(h.toInt() % 360, Math.round(s * 255).toInt(), Math.round(l * 255).toInt())
    }

    fun qtHslToRgb(h: Int, s: Int, l: Int): Int {
        val sf = s / 255.0; val lf = l / 255.0
        val c = (1 - Math.abs(2 * lf - 1)) * sf
        val hh = (if (h < 0) 0 else h) / 60.0
        val x = c * (1 - Math.abs(hh % 2 - 1))
        val (r1, g1, b1) = when {
            hh < 1 -> Triple(c, x, 0.0)
            hh < 2 -> Triple(x, c, 0.0)
            hh < 3 -> Triple(0.0, c, x)
            hh < 4 -> Triple(0.0, x, c)
            hh < 5 -> Triple(x, 0.0, c)
            else -> Triple(c, 0.0, x)
        }
        val m = lf - c / 2
        fun ch(v: Double) = Math.round((v + m) * 255).toInt().coerceIn(0, 255)
        return (0xFF shl 24) or (ch(r1) shl 16) or (ch(g1) shl 8) or ch(b1)
    }
}
