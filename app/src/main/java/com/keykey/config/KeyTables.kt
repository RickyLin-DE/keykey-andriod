package com.keykey.config

/** 按鍵代碼表（取自原程式 keyboard.ui 的按鈕 objectName） */
object KeyTables {
    data class Key(val label: String, val code: Int)
    data class Consumer(val label: String, val lo: Int, val hi: Int)
    data class Bit(val label: String, val bit: Int)

    val modifiers = listOf(
        Bit("LCtrl", 0x01), Bit("LShift", 0x02), Bit("LAlt", 0x04), Bit("LWin", 0x08),
        Bit("RCtrl", 0x10), Bit("RShift", 0x20), Bit("RAlt", 0x40)
        // 原程式的右 Win 按鈕沒有作用，這裡不提供
    )

    fun modLabel(mod: Int): String = modifiers.filter { mod and it.bit != 0 }.joinToString("") { it.label + "+" }

    val keyGroups: List<Pair<String, List<Key>>> = listOf(
        "字母" to "ABCDEFGHIJKLMNOPQRSTUVWXYZ".mapIndexed { i, c -> Key(c.toString(), 4 + i) },
        "數字" to listOf(
            Key("1", 30), Key("2", 31), Key("3", 32), Key("4", 33), Key("5", 34),
            Key("6", 35), Key("7", 36), Key("8", 37), Key("9", 38), Key("0", 39)
        ),
        "F 鍵" to (1..12).map { Key("F$it", 57 + it) },
        "控制" to listOf(
            Key("Esc", 41), Key("Tab", 43), Key("Caps", 57), Key("Space", 44), Key("Enter", 40),
            Key("Backspace", 42), Key("Menu", 118), Key("PrtSc", 70), Key("ScrLk", 71), Key("Pause", 72)
        ),
        "符號" to listOf(
            Key("` ~", 53), Key("- _", 45), Key("= +", 46), Key("[ {", 47), Key("] }", 48),
            Key("\\ |", 49), Key("; :", 51), Key("' \"", 52), Key(", <", 54), Key(". >", 55), Key("/ ?", 56)
        ),
        "導航" to listOf(
            Key("Insert", 73), Key("Delete", 76), Key("Home", 74), Key("End", 77),
            Key("PgUp", 75), Key("PgDn", 78), Key("↑", 82), Key("↓", 81), Key("←", 80), Key("→", 79)
        ),
        "數字鍵盤" to listOf(
            Key("NumLk", 83), Key("Num /", 84), Key("Num *", 85), Key("Num -", 86), Key("Num +", 87),
            Key("Num Enter", 88), Key("Num 1", 89), Key("Num 2", 90), Key("Num 3", 91), Key("Num 4", 92),
            Key("Num 5", 93), Key("Num 6", 94), Key("Num 7", 95), Key("Num 8", 96), Key("Num 9", 97),
            Key("Num 0", 98), Key("Num .", 99)
        )
    )

    private val keyByCode by lazy { keyGroups.flatMap { it.second }.associateBy { it.code } }
    fun keyLabel(code: Int) = keyByCode[code]?.label ?: if (code == 0) "" else "0x%02X".format(code)

    val consumer = listOf(
        Consumer("靜音", 226, 0), Consumer("音量-", 234, 0), Consumer("音量+", 233, 0),
        Consumer("上一曲", 182, 0), Consumer("播放/暫停", 205, 0), Consumer("下一曲", 181, 0),
        Consumer("螢幕亮度-", 112, 0), Consumer("螢幕亮度+", 111, 0), Consumer("計算機", 146, 1),
        Consumer("首頁", 35, 2), Consumer("選單", 64, 0), Consumer("返回", 36, 2)
    )

    val mouseButtons = listOf(
        Bit("左鍵", 0x01), Bit("右鍵", 0x02), Bit("中鍵", 0x04), Bit("下側鍵", 0x08), Bit("上側鍵", 0x10)
    )
}
