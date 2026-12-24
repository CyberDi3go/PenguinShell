// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.desktop

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.usb.UsbConstants
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbDeviceConnection
import android.hardware.usb.UsbEndpoint
import android.hardware.usb.UsbInterface
import android.hardware.usb.UsbManager
import android.os.Build
import android.os.Handler
import android.os.SystemClock

/**
 * Steam Controllers on a cable or on their own receiver, for the phones whose
 * Android does not know them. Android asks the user before it lends the device.
 * Any other USB device is ignored without opening it.
 */
internal class SteamPads(private val context: Context, private val handler: Handler, private val listener: Listener) {
    interface Listener {
        fun steamState(id: Int, state: PadState)
        fun steamGone(id: Int)
        /** Android already offers this model as a controller. */
        fun handled(product: Int): Boolean
    }

    private val usb: UsbManager? = context.getSystemService(UsbManager::class.java)
    private val open = HashMap<String, List<Reader>>()
    private val asked = HashSet<String>()
    private var running = false
    private val permission = context.packageName + ".STEAM_CONTROLLER"

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, intent: Intent) {
            when (intent.action) {
                // Give Android time to present it by itself first.
                UsbManager.ACTION_USB_DEVICE_ATTACHED -> handler.postDelayed(::look, SETTLE_MS)
                UsbManager.ACTION_USB_DEVICE_DETACHED -> look()
                permission -> look()
            }
        }
    }

    @SuppressLint("UnspecifiedRegisterReceiverFlag") // The flag does not exist before Android 13.
    fun start() {
        if (usb == null || running) return
        running = true
        val filter = IntentFilter(permission).apply {
            addAction(UsbManager.ACTION_USB_DEVICE_ATTACHED)
            addAction(UsbManager.ACTION_USB_DEVICE_DETACHED)
        }
        // Not exported: only Android itself and the question below can use it.
        if (Build.VERSION.SDK_INT >= 33) context.registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED)
        else context.registerReceiver(receiver, filter)
        handler.postDelayed(::look, SETTLE_MS)
    }

    fun stop() {
        if (!running) return
        running = false
        runCatching { context.unregisterReceiver(receiver) }
        open.values.flatten().forEach { it.finish() }
        open.clear()
    }

    private fun look() {
        val usb = usb ?: return
        if (!running) return
        val present = runCatching { usb.deviceList }.getOrNull().orEmpty()
            .filterValues { it.vendorId == SteamReport.VENDOR && SteamReport.known(it.productId) }
        for (gone in open.keys - present.keys) open.remove(gone)?.forEach { it.finish() }
        asked.retainAll(present.keys)
        for ((path, device) in present) {
            if (path in open || listener.handled(device.productId)) continue
            if (usb.hasPermission(device)) open[path] = connect(usb, device)
            else if (asked.add(path)) runCatching { usb.requestPermission(device, question()) }
        }
    }

    // Android adds the answer to this message, so it has to be mutable. It can only reach this app.
    private fun question() = PendingIntent.getBroadcast(context, 0, Intent(permission).setPackage(context.packageName),
        if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0)

    private fun connect(usb: UsbManager, device: UsbDevice): List<Reader> {
        val readers = ArrayList<Reader>()
        for (i in 0 until device.interfaceCount) {
            val part = device.getInterface(i)
            if (part.interfaceClass != UsbConstants.USB_CLASS_HID || part.interfaceProtocol != 0 ||
                !SteamReport.speaks(device.productId, part.id)) continue
            val source = (0 until part.endpointCount).map(part::getEndpoint).firstOrNull {
                it.type == UsbConstants.USB_ENDPOINT_XFER_INT && it.direction == UsbConstants.USB_DIR_IN } ?: continue
            val link = runCatching { usb.openDevice(device) }.getOrNull() ?: continue
            if (!link.claimInterface(part, true)) { link.close(); continue }
            readers += Reader(next--, device.productId, link, part, source).also { it.start() }
        }
        return readers
    }
    private var next = -1 // Android numbers its own devices from zero up.

    private inner class Reader(val id: Int, val product: Int, val link: UsbDeviceConnection,
                               val part: UsbInterface, val source: UsbEndpoint) : Thread("Steam-pad") {
        @Volatile private var stopped = false
        fun finish() { stopped = true }

        override fun run() {
            val data = ByteArray(source.maxPacketSize.coerceIn(64, 1024))
            val state = PadState()
            val sent = PadState()
            var here = false
            var since = 0L
            var broken = 0
            try {
                setup(SteamReport.setup(product))
                while (!stopped) {
                    val n = link.bulkTransfer(source, data, data.size, WAIT_MS)
                    val now = SystemClock.uptimeMillis()
                    if (SteamReport.insist(product) && now - since >= INSIST_MS) { since = now; setup(SteamReport.setup(product)) }
                    if (n <= 0) {
                        // Nothing to say, or unplugged. The second one answers at once, again and again.
                        if (SystemClock.uptimeMillis() - now < 5 && ++broken > 50) sleep(WAIT_MS.toLong())
                        continue
                    }
                    broken = 0
                    when (SteamReport.read(product, data, n, state)) {
                        SteamReport.News.STATE -> if (!here || !state.same(sent)) {
                            here = true
                            sent.copyFrom(state)
                            val copy = PadState().also { it.copyFrom(state) }
                            handler.post { if (!stopped) listener.steamState(id, copy) }
                        }
                        SteamReport.News.GONE -> if (here) { here = false; state.clear(); handler.post { listener.steamGone(id) } }
                        SteamReport.News.BACK -> setup(SteamReport.setup(product))
                        SteamReport.News.NONE -> Unit
                    }
                }
                setup(SteamReport.restore(product))
            } catch (_: Exception) {
                // The cable came out in the middle of a message.
            } finally {
                runCatching { link.releaseInterface(part) }
                runCatching { link.close() }
                handler.post { listener.steamGone(id) }
            }
        }
        fun setup(reports: List<ByteArray>) {
            for (r in reports) link.controlTransfer(0x21, 0x09, 0x0300 or SteamReport.number(product), part.id, r, r.size, WAIT_MS)
        }
    }

    private companion object {
        const val SETTLE_MS = 1500L
        const val WAIT_MS = 500
        const val INSIST_MS = 2000L
    }
}
