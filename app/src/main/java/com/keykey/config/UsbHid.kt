package com.keykey.config

import android.hardware.usb.UsbConstants
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbDeviceConnection
import android.hardware.usb.UsbEndpoint
import android.hardware.usb.UsbInterface
import android.hardware.usb.UsbManager

/**
 * 以 Android USB Host API 存取 KeyKey 的 HID 介面 (interface 1)。
 * 有 interrupt OUT 端點就走端點；沒有則改用 HID SET_REPORT 控制傳輸（與 hidapi 行為一致）。
 */
class UsbHid private constructor(
    private val conn: UsbDeviceConnection,
    private val intf: UsbInterface,
    private val epIn: UsbEndpoint?,
    private val epOut: UsbEndpoint?
) {
    companion object {
        private const val TIMEOUT = 1000

        fun find(manager: UsbManager): UsbDevice? =
            manager.deviceList.values.firstOrNull { it.vendorId == Protocol.VID && it.productId == Protocol.PID }

        fun open(manager: UsbManager, device: UsbDevice): UsbHid? {
            var intf: UsbInterface? = null
            for (i in 0 until device.interfaceCount) {
                val f = device.getInterface(i)
                if (f.id == Protocol.HID_INTERFACE) { intf = f; break }
            }
            if (intf == null) return null
            val conn = manager.openDevice(device) ?: return null
            if (!conn.claimInterface(intf, true)) { conn.close(); return null }
            var epIn: UsbEndpoint? = null
            var epOut: UsbEndpoint? = null
            for (i in 0 until intf.endpointCount) {
                val ep = intf.getEndpoint(i)
                if (ep.type != UsbConstants.USB_ENDPOINT_XFER_INT) continue
                if (ep.direction == UsbConstants.USB_DIR_IN) epIn = ep else epOut = ep
            }
            return UsbHid(conn, intf, epIn, epOut)
        }
    }

    /** data: 64 bytes（不含 report ID） */
    @Synchronized
    fun write(data: ByteArray): Boolean {
        val out = epOut
        return if (out != null) {
            val buf = ByteArray(maxOf(out.maxPacketSize, data.size))
            System.arraycopy(data, 0, buf, 0, data.size)
            conn.bulkTransfer(out, buf, buf.size, TIMEOUT) >= data.size.coerceAtMost(buf.size)
        } else {
            // HID SET_REPORT: bmRequestType=0x21, bRequest=0x09, wValue=(Output<<8)|reportId(0)
            conn.controlTransfer(0x21, 0x09, 0x0200, intf.id, data, data.size, TIMEOUT) >= 0
        }
    }

    @Synchronized
    fun read(timeoutMs: Int = 500): ByteArray? {
        val ep = epIn ?: return null
        val buf = ByteArray(maxOf(ep.maxPacketSize, Protocol.REPORT_LEN))
        val n = conn.bulkTransfer(ep, buf, buf.size, timeoutMs)
        return if (n > 0) buf.copyOf(n) else null
    }

    /** 送出查詢版本指令並讀回，會丟棄非版本回應的封包 */
    fun queryVersion(): String? {
        if (!write(Protocol.buildGetVersion())) return null
        repeat(5) {
            val v = Protocol.parseVersion(read(300))
            if (v != null) return v
        }
        return null
    }

    fun close() {
        try { conn.releaseInterface(intf) } catch (_: Exception) {}
        conn.close()
    }
}
