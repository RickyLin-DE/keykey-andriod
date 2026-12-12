package com.keykey.config

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

/** 預期值依原 Windows 版 KeyKey.py 的陣列寫法推得（去掉 report ID 後的 64 bytes） */
class ProtocolTest {
    private fun exp(vararg v: Int) = ByteArray(64).also { a -> v.forEachIndexed { i, x -> a[i] = x.toByte() } }

    @Test fun singleKeyboard() = assertArrayEquals(exp(1, 0, 1, 1, 1, 0x01, 4),
        Protocol.buildSingleKey(1, Protocol.KeyCode(1, 0x01, 4)))

    @Test fun singleConsumer() = assertArrayEquals(exp(1, 0, 0, 1, 2, 146, 1),
        Protocol.buildSingleKey(0, Protocol.KeyCode(2, 146, 1)))

    @Test fun singleMouse() = assertArrayEquals(exp(1, 0, 0, 1, 3, 1, 246, 5, 3),
        Protocol.buildSingleKey(0, Protocol.KeyCode(3, 1, Protocol.signed(-10), 5, 3)))

    @Test fun keyboardMacro() = assertArrayEquals(
        exp(1, 0, 0, 2, 1, 254, 2, 4, 3, 5, 0, 0, 0, 0, 0, 30, 1, 1),
        Protocol.buildKeyboardMacro(0, Protocol.LOOP_WHILE_HELD, listOf(
            Protocol.MacroKeyStep(2, 4, 3, 5), null, Protocol.MacroKeyStep(0, 30, 1, 1))))

    @Test fun keyboardMacroLastRow() {
        val steps = MutableList<Protocol.MacroKeyStep?>(12) { null }
        steps[11] = Protocol.MacroKeyStep(1, 2, 3, 4)
        val w = Protocol.buildKeyboardMacro(1, 5, steps)
        assertEquals(listOf(1, 2, 3, 4), (50..53).map { w[it].toInt() })   // raw 7+44 = 51 → wire 50
    }

    @Test fun mouseMacro() = assertArrayEquals(
        exp(1, 0, 1, 2, 3, 3, 1, 246, 5, 0, 2, 3),
        Protocol.buildMouseMacro(1, 3, listOf(Protocol.MacroMouseStep(1, Protocol.signed(-10), 5, 0, 2, 3))))

    @Test fun rgb() = assertArrayEquals(exp(2, 1, 0x01, 0x2C, 200, 100, 2, 2),
        Protocol.buildRgb(1, 300, 200, 100, Protocol.RgbMode.NIGHT_BREATH))

    @Test fun rgbOffAchromatic() = assertArrayEquals(exp(2, 0, 0, 0, 0, 255, 4, 0),
        Protocol.buildRgb(0, -1, 0, 255, Protocol.RgbMode.OFF))

    @Test fun version() {
        assertArrayEquals(exp(3, 4), Protocol.buildGetVersion())
        assertEquals("V1.2.3", Protocol.parseVersion(byteArrayOf(3, 4, 1, 2, 3)))
        assertEquals(null, Protocol.parseVersion(byteArrayOf(1, 4, 1, 2, 3)))
    }

    @Test fun qtHsl() {
        assertEquals(Protocol.Hsl(0, 255, 128), Protocol.rgbToQtHsl(255, 0, 0))
        assertEquals(Protocol.Hsl(240, 255, 128), Protocol.rgbToQtHsl(0, 0, 255))
        assertEquals(-1, Protocol.rgbToQtHsl(128, 128, 128).h)
        val c = Protocol.qtHslToRgb(120, 255, 128)
        assertEquals(0, (c shr 16) and 0xFF, 2.0)
    }

    private fun assertEquals(e: Int, a: Int, tol: Double) = org.junit.Assert.assertEquals(e.toDouble(), a.toDouble(), tol)
}
