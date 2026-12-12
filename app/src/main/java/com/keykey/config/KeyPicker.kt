package com.keykey.config

import android.app.AlertDialog
import android.content.Context
import android.text.InputType
import android.view.View
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.TextView

/** 對應原程式的「選擇按鍵」視窗。allowed: 可選的類型（鍵盤/多媒體/滑鼠） */
class KeyPicker(
    private val ctx: Context,
    private val allowed: Set<Int>,
    private val onPicked: (Protocol.KeyCode) -> Unit
) {
    private val ui = Ui(ctx)

    fun show() {
        val root = ui.vertical(pad = 16)

        val typeGroup = RadioGroup(ctx).apply { orientation = RadioGroup.HORIZONTAL }
        val types = listOf(Protocol.TYPE_KEYBOARD to "鍵盤", Protocol.TYPE_CONSUMER to "多媒體", Protocol.TYPE_MOUSE to "滑鼠")
            .filter { it.first in allowed }
        types.forEach { (id, label) -> typeGroup.addView(RadioButton(ctx).apply { this.id = id; text = label }) }
        root.addView(typeGroup)

        // ---- 鍵盤 ----
        val kbd = ui.vertical()
        kbd.addView(ui.label("修飾鍵"))
        val modRow = ui.flow()
        val modChecks = KeyTables.modifiers.map { m -> CheckBox(ctx).apply { text = m.label; tag = m.bit }.also { modRow.addView(it) } }
        kbd.addView(modRow)
        kbd.addView(ui.label("按鍵"))
        val groupSpin = Spinner(ctx)
        val keySpin = Spinner(ctx)
        val groupNames = listOf("（無，只用修飾鍵）") + KeyTables.keyGroups.map { it.first }
        groupSpin.adapter = ArrayAdapter(ctx, android.R.layout.simple_spinner_dropdown_item, groupNames)
        groupSpin.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(p: AdapterView<*>?, v: View?, pos: Int, id: Long) {
                val keys = if (pos == 0) emptyList() else KeyTables.keyGroups[pos - 1].second
                keySpin.adapter = ArrayAdapter(ctx, android.R.layout.simple_spinner_dropdown_item, keys.map { it.label })
                keySpin.visibility = if (pos == 0) View.GONE else View.VISIBLE
            }
            override fun onNothingSelected(p: AdapterView<*>?) {}
        }
        groupSpin.setSelection(1)
        kbd.addView(groupSpin)
        kbd.addView(keySpin)

        // ---- 多媒體 ----
        val cons = ui.vertical()
        val consSpin = Spinner(ctx).apply {
            adapter = ArrayAdapter(ctx, android.R.layout.simple_spinner_dropdown_item, KeyTables.consumer.map { it.label })
        }
        cons.addView(ui.label("多媒體鍵"))
        cons.addView(consSpin)

        // ---- 滑鼠 ----
        val mouse = ui.vertical()
        mouse.addView(ui.label("滑鼠按鍵"))
        val btnRow = ui.flow()
        val btnChecks = KeyTables.mouseButtons.map { m -> CheckBox(ctx).apply { text = m.label; tag = m.bit }.also { btnRow.addView(it) } }
        mouse.addView(btnRow)
        fun num(hint: String): EditText = EditText(ctx).apply {
            this.hint = hint
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_SIGNED
        }
        val xEdit = num("水平移動 X（-127~127，正數向右）")
        val yEdit = num("垂直移動 Y（-127~127，正數向下）")
        val wEdit = num("滾輪（-127~127，正數向上）")
        mouse.addView(xEdit); mouse.addView(yEdit); mouse.addView(wEdit)

        val panels = mapOf(Protocol.TYPE_KEYBOARD to kbd, Protocol.TYPE_CONSUMER to cons, Protocol.TYPE_MOUSE to mouse)
        panels.forEach { (id, v) -> if (id in allowed) root.addView(v) }
        typeGroup.setOnCheckedChangeListener { _, id -> panels.forEach { (k, v) -> v.visibility = if (k == id) View.VISIBLE else View.GONE } }
        typeGroup.check(types.first().first)

        AlertDialog.Builder(ctx)
            .setTitle("選擇按鍵")
            .setView(ScrollView(ctx).apply { addView(root) })
            .setNegativeButton("取消", null)
            .setPositiveButton("確定") { _, _ ->
                val code = when (typeGroup.checkedRadioButtonId) {
                    Protocol.TYPE_KEYBOARD -> {
                        val mod = modChecks.filter { it.isChecked }.sumOf { it.tag as Int }
                        val gp = groupSpin.selectedItemPosition
                        val key = if (gp == 0) null else KeyTables.keyGroups[gp - 1].second.getOrNull(keySpin.selectedItemPosition)
                        val label = if (key == null) KeyTables.modLabel(mod).trimEnd('+')
                                    else KeyTables.modLabel(mod) + key.label
                        if (mod == 0 && key == null) null
                        else Protocol.KeyCode(Protocol.TYPE_KEYBOARD, mod, key?.code ?: 0, 0, 0, label)
                    }
                    Protocol.TYPE_CONSUMER -> KeyTables.consumer[consSpin.selectedItemPosition].let {
                        Protocol.KeyCode(Protocol.TYPE_CONSUMER, it.lo, it.hi, 0, 0, it.label)
                    }
                    else -> {
                        val bits = btnChecks.filter { it.isChecked }
                        fun v(e: EditText) = (e.text.toString().toIntOrNull() ?: 0).coerceIn(-127, 127)
                        val x = v(xEdit); val y = v(yEdit); val w = v(wEdit)
                        val parts = bits.map { it.text.toString() }.toMutableList()
                        if (x != 0) parts += if (x > 0) "右移$x" else "左移${-x}"
                        if (y != 0) parts += if (y > 0) "下移$y" else "上移${-y}"
                        if (w != 0) parts += if (w > 0) "上滾$w" else "下滾${-w}"
                        if (parts.isEmpty()) null
                        else Protocol.KeyCode(Protocol.TYPE_MOUSE, bits.sumOf { it.tag as Int },
                            Protocol.signed(x), Protocol.signed(y), Protocol.signed(w), parts.joinToString(" "))
                    }
                }
                if (code != null) onPicked(code)
            }
            .show()
    }
}

/** 少量程式化 UI 小工具 */
class Ui(private val ctx: Context) {
    fun dp(v: Int) = (v * ctx.resources.displayMetrics.density).toInt()
    fun vertical(pad: Int = 0) = LinearLayout(ctx).apply {
        orientation = LinearLayout.VERTICAL; setPadding(dp(pad), dp(pad), dp(pad), dp(pad))
    }
    fun horizontal() = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
    /** 簡易換行容器：每列放 4 個 */
    fun flow(): LinearLayout = FlowLayout(ctx)
    fun label(t: String, size: Float = 15f) = TextView(ctx).apply {
        text = t; textSize = size; setPadding(0, dp(10), 0, dp(4))
    }
}

/** 子元件超過一列寬度就自動換行的 LinearLayout（垂直排列多個水平列） */
private class FlowLayout(ctx: Context) : LinearLayout(ctx) {
    private var row: LinearLayout? = null
    private var count = 0
    init { orientation = VERTICAL }
    override fun addView(child: View?) {
        if (row == null || count % 4 == 0) {
            row = LinearLayout(context).apply { orientation = HORIZONTAL }
            super.addView(row)
        }
        row!!.addView(child, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))
        count++
    }
}
