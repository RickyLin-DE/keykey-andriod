package com.keykey.config

import android.app.Activity
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbManager
import android.os.Build
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import java.util.concurrent.Executors

class MainActivity : Activity() {
    companion object {
        private const val ACTION_USB_PERMISSION = "com.keykey.config.USB_PERMISSION"
        private const val APP_VERSION = "1.0.0-android"
    }

    private lateinit var usb: UsbManager
    private val io = Executors.newSingleThreadExecutor()
    @Volatile private var hid: UsbHid? = null

    private lateinit var ui: Ui
    private lateinit var statusText: TextView
    private lateinit var content: FrameLayout
    private lateinit var fwVersionText: TextView

    // 單鍵頁狀態
    private var singleKey: Protocol.KeyCode? = null

    // ---------------- 生命週期 ----------------
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        usb = getSystemService(Context.USB_SERVICE) as UsbManager
        ui = Ui(this)
        setContentView(buildRoot())

        val filter = IntentFilter().apply {
            addAction(ACTION_USB_PERMISSION)
            addAction(UsbManager.ACTION_USB_DEVICE_DETACHED)
        }
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(usbReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
        else registerReceiver(usbReceiver, filter)
        connect()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        connect()   // 由插入裝置事件喚醒
    }

    override fun onResume() {
        super.onResume()
        if (hid == null) connect()
    }

    override fun onDestroy() {
        unregisterReceiver(usbReceiver)
        hid?.close(); hid = null
        io.shutdown()
        super.onDestroy()
    }

    private val usbReceiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, intent: Intent) {
            when (intent.action) {
                ACTION_USB_PERMISSION -> {
                    if (intent.getBooleanExtra(UsbManager.EXTRA_PERMISSION_GRANTED, false)) connect()
                    else setStatus("未取得 USB 權限", false)
                }
                UsbManager.ACTION_USB_DEVICE_DETACHED -> {
                    hid?.close(); hid = null
                    setStatus("KeyKey 未連接", false)
                    fwVersionText.text = "—"
                }
            }
        }
    }

    // ---------------- 連線 ----------------
    private fun connect() {
        if (hid != null) return
        val dev: UsbDevice = UsbHid.find(usb) ?: run { setStatus("KeyKey 未連接（請以 OTG 接上手機）", false); return }
        if (!usb.hasPermission(dev)) {
            val flags = if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0
            val pi = PendingIntent.getBroadcast(this, 0, Intent(ACTION_USB_PERMISSION).setPackage(packageName), flags)
            usb.requestPermission(dev, pi)
            setStatus("等待 USB 權限…", false)
            return
        }
        val h = UsbHid.open(usb, dev)
        if (h == null) { setStatus("開啟裝置失敗", false); return }
        hid = h
        setStatus("KeyKey 已連接", true)
        refreshVersion()
    }

    private fun refreshVersion() {
        val h = hid ?: return
        io.execute {
            val v = try { h.queryVersion() } catch (e: Exception) { null }
            runOnUiThread { fwVersionText.text = v ?: "讀取失敗" }
        }
    }

    private fun send(data: ByteArray) {
        val h = hid
        if (h == null) { toast("裝置未連接"); return }
        io.execute {
            val ok = try { h.write(data) } catch (e: Exception) { false }
            runOnUiThread {
                setStatus(if (ok) "設定成功" else "設定失敗", true)
                toast(if (ok) "設定成功" else "設定失敗")
            }
        }
    }

    private fun setStatus(s: String, ok: Boolean) = runOnUiThread {
        statusText.text = s
        statusText.setBackgroundColor(if (ok) Color.parseColor("#2E7D32") else Color.parseColor("#9E9E9E"))
    }

    private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_SHORT).show()

    // ---------------- 介面 ----------------
    private fun buildRoot(): View {
        val root = ui.vertical()
        statusText = TextView(this).apply {
            setTextColor(Color.WHITE); textSize = 14f; gravity = Gravity.CENTER
            setPadding(0, ui.dp(8), 0, ui.dp(8))
            setOnClickListener { connect() }
        }
        root.addView(statusText)

        val tabs = ui.horizontal()
        content = FrameLayout(this)
        val pages = listOf("按鍵" to ::buildKeyPage, "巨集" to ::buildMacroPage, "RGB" to ::buildRgbPage, "更多" to ::buildMorePage)
            .map { (name, builder) -> name to ScrollView(this).apply { addView(builder()) } }
        val tabButtons = pages.map { (name, _) -> Button(this).apply { text = name; isAllCaps = false } }
        tabButtons.forEachIndexed { i, b ->
            tabs.addView(b, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            b.setOnClickListener { selectTab(i, pages.map { it.second }, tabButtons) }
        }
        pages.forEach { content.addView(it.second) }
        root.addView(tabs)
        root.addView(content, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
        selectTab(0, pages.map { it.second }, tabButtons)
        return root
    }

    private fun selectTab(i: Int, pages: List<View>, buttons: List<Button>) {
        pages.forEachIndexed { j, v -> v.visibility = if (i == j) View.VISIBLE else View.GONE }
        buttons.forEachIndexed { j, b -> b.alpha = if (i == j) 1f else 0.55f }
    }

    private fun keyTargetSpinner() = Spinner(this).apply {
        adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item,
            (1..Protocol.KEY_COUNT).map { "第 $it 鍵" })
    }

    private fun primaryButton(t: String, onClick: () -> Unit) = Button(this).apply {
        text = t; isAllCaps = false; setOnClickListener { onClick() }
    }

    // ---- 按鍵頁 ----
    private fun buildKeyPage(): View {
        val p = ui.vertical(pad = 16)
        p.addView(ui.label("1. 選擇功能"))
        val pick = Button(this).apply { text = "選擇按鍵"; isAllCaps = false }
        pick.setOnClickListener {
            KeyPicker(this, setOf(Protocol.TYPE_KEYBOARD, Protocol.TYPE_CONSUMER, Protocol.TYPE_MOUSE)) {
                singleKey = it; pick.text = it.label
            }.show()
        }
        p.addView(pick)
        p.addView(ui.label("2. 要寫入哪一個實體鍵"))
        val target = keyTargetSpinner()
        p.addView(target)
        p.addView(primaryButton("保存設定") {
            val k = singleKey ?: run { toast("請先選擇按鍵"); return@primaryButton }
            send(Protocol.buildSingleKey(target.selectedItemPosition, k))
        })
        return p
    }

    // ---- 巨集頁 ----
    private class Row(val pick: Button, val press: EditText, val delay: EditText) { var code: Protocol.KeyCode? = null }

    private fun buildMacroPage(): View {
        val p = ui.vertical(pad = 16)
        val modeGroup = RadioGroup(this).apply { orientation = RadioGroup.HORIZONTAL }
        modeGroup.addView(RadioButton(this).apply { id = 1; text = "鍵盤巨集（12 步）" })
        modeGroup.addView(RadioButton(this).apply { id = 2; text = "滑鼠巨集（7 步）" })
        p.addView(modeGroup)

        fun table(rows: Int, type: Int): Pair<LinearLayout, List<Row>> {
            val box = ui.vertical()
            val head = ui.horizontal()
            listOf("#" to 0.4f, "按鍵" to 2.2f, "按下ms" to 1.2f, "延時ms" to 1.2f).forEach { (t, w) ->
                head.addView(TextView(this).apply { text = t; gravity = Gravity.CENTER },
                    LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, w))
            }
            box.addView(head)
            val list = (1..rows).map { i ->
                val line = ui.horizontal()
                val btn = Button(this).apply { text = "—"; isAllCaps = false; textSize = 12f }
                fun ms() = EditText(this).apply {
                    inputType = InputType.TYPE_CLASS_NUMBER; setText("10"); textSize = 13f; gravity = Gravity.CENTER
                }
                val row = Row(btn, ms(), ms())
                btn.setOnClickListener {
                    KeyPicker(this, setOf(type)) { row.code = it; btn.text = it.label }.show()
                }
                btn.setOnLongClickListener { row.code = null; btn.text = "—"; toast("已清除第 $i 步"); true }
                line.addView(TextView(this).apply { text = "$i"; gravity = Gravity.CENTER },
                    LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 0.4f))
                line.addView(btn, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 2.2f))
                line.addView(row.press, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.2f))
                line.addView(row.delay, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.2f))
                box.addView(line)
                row
            }
            return box to list
        }

        val (kTable, kRows) = table(Protocol.MACRO_KEY_ROWS, Protocol.TYPE_KEYBOARD)
        val (mTable, mRows) = table(Protocol.MACRO_MOUSE_ROWS, Protocol.TYPE_MOUSE)
        p.addView(kTable); p.addView(mTable)
        p.addView(TextView(this).apply { text = "提示：時間以 10ms 為單位（10~2500ms）；長按按鍵欄可清除該步。"; textSize = 12f })
        modeGroup.setOnCheckedChangeListener { _, id ->
            kTable.visibility = if (id == 1) View.VISIBLE else View.GONE
            mTable.visibility = if (id == 2) View.VISIBLE else View.GONE
        }
        modeGroup.check(1)

        p.addView(ui.label("循環"))
        val loopGroup = RadioGroup(this)
        loopGroup.addView(RadioButton(this).apply { id = 10; text = "指定次數" })
        loopGroup.addView(RadioButton(this).apply { id = 11; text = "無限循環" })
        loopGroup.addView(RadioButton(this).apply { id = 12; text = "按住循環" })
        loopGroup.check(10)
        p.addView(loopGroup)
        val loopCount = EditText(this).apply { inputType = InputType.TYPE_CLASS_NUMBER; hint = "循環次數 0~250"; setText("0") }
        p.addView(loopCount)

        p.addView(ui.label("寫入到"))
        val target = keyTargetSpinner()
        p.addView(target)

        fun ticks(e: EditText) = (((e.text.toString().toIntOrNull() ?: 10) + 5) / 10).coerceIn(1, 250)

        p.addView(primaryButton("保存設定") {
            val loop = when (loopGroup.checkedRadioButtonId) {
                11 -> Protocol.LOOP_INFINITE
                12 -> Protocol.LOOP_WHILE_HELD
                else -> (loopCount.text.toString().toIntOrNull() ?: 0).coerceIn(0, 250)
            }
            val idx = target.selectedItemPosition
            if (modeGroup.checkedRadioButtonId == 1) {
                if (kRows.all { it.code == null }) { toast("請至少設定一步"); return@primaryButton }
                send(Protocol.buildKeyboardMacro(idx, loop, kRows.map { r ->
                    r.code?.let { Protocol.MacroKeyStep(it.b1, it.b2, ticks(r.press), ticks(r.delay)) }
                }))
            } else {
                if (mRows.all { it.code == null }) { toast("請至少設定一步"); return@primaryButton }
                send(Protocol.buildMouseMacro(idx, loop, mRows.map { r ->
                    r.code?.let { Protocol.MacroMouseStep(it.b1, it.b2, it.b3, it.b4, ticks(r.press), ticks(r.delay)) }
                }))
            }
        })
        return p
    }

    // ---- RGB 頁 ----
    private fun buildRgbPage(): View {
        val p = ui.vertical(pad = 16)
        p.addView(ui.label("燈光模式"))
        val modes = RadioGroup(this)
        Protocol.RgbMode.values().forEachIndexed { i, m -> modes.addView(RadioButton(this).apply { id = 100 + i; text = m.label }) }
        p.addView(modes)

        p.addView(ui.label("指定色"))
        val swatch = View(this)
        val shape = GradientDrawable().apply { cornerRadius = ui.dp(8).toFloat() }
        swatch.background = shape
        p.addView(swatch, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, ui.dp(48)))

        var h = 0; var s = 255; var l = 128
        val info = TextView(this)
        fun refresh() {
            shape.setColor(Protocol.qtHslToRgb(h, s, l))
            info.text = "H $h° / S $s / L $l"
        }
        fun slider(name: String, max: Int, init: Int, set: (Int) -> Unit): View {
            val box = ui.vertical()
            box.addView(TextView(this).apply { text = name })
            box.addView(SeekBar(this).apply {
                this.max = max; progress = init
                setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                    override fun onProgressChanged(sb: SeekBar?, v: Int, fromUser: Boolean) { set(v); refresh() }
                    override fun onStartTrackingTouch(sb: SeekBar?) {}
                    override fun onStopTrackingTouch(sb: SeekBar?) {}
                })
            })
            return box
        }
        p.addView(slider("色相", 359, h) { h = it })
        p.addView(slider("飽和度", 255, s) { s = it })
        p.addView(slider("亮度", 255, l) { l = it })
        p.addView(info)
        refresh()

        p.addView(ui.label("寫入到"))
        val led = Spinner(this).apply {
            adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item,
                (1..Protocol.KEY_COUNT).map { "第 $it 鍵的燈" })
        }
        p.addView(led)
        p.addView(primaryButton("保存設定") {
            val id = modes.checkedRadioButtonId
            if (id < 100) { toast("請選擇 RGB 模式"); return@primaryButton }
            val mode = Protocol.RgbMode.values()[id - 100]
            send(Protocol.buildRgb(led.selectedItemPosition, if (s == 0) -1 else h, s, l, mode))
        })
        return p
    }

    // ---- 更多頁 ----
    private fun buildMorePage(): View {
        val p = ui.vertical(pad = 16)
        p.addView(ui.label("設定軟體版本：$APP_VERSION"))
        val row = ui.horizontal()
        row.addView(TextView(this).apply { text = "裝置韌體版本：" })
        fwVersionText = TextView(this).apply { text = "—" }
        row.addView(fwVersionText)
        p.addView(row)
        p.addView(primaryButton("重新讀取版本") { refreshVersion() })
        p.addView(primaryButton("重新連線") { hid?.close(); hid = null; connect() })
        p.addView(TextView(this).apply {
            textSize = 12f; setPadding(0, ui.dp(16), 0, 0)
            text = "韌體更新（CH55x DFU 燒錄）在 Android 版未提供，請使用原 Windows 版軟體進行。"
        })
        return p
    }
}
