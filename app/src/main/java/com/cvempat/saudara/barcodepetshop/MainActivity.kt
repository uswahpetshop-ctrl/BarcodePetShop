package com.cvempat.saudara.barcodepetshop

import android.app.Activity
import android.app.PendingIntent
import android.content.*
import android.hardware.usb.*
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.*
import java.nio.charset.Charset

class MainActivity : Activity() {
    private lateinit var usbManager: UsbManager
    private lateinit var status: TextView
    private lateinit var printerSpinner: Spinner
    private lateinit var codeInput: EditText
    private lateinit var nameInput: EditText
    private lateinit var qtyInput: EditText
    private val devices = mutableListOf<UsbDevice>()
    private val actionUsbPermission = "com.cvempat.saudara.barcodepetshop.USB_PERMISSION"

    private val permissionReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action == actionUsbPermission) {
                val device = intent.getParcelableExtra<UsbDevice>(UsbManager.EXTRA_DEVICE)
                if (intent.getBooleanExtra(UsbManager.EXTRA_PERMISSION_GRANTED, false) && device != null) {
                    status.text = "Izin USB diberikan: ${device.deviceName}. Pilih Tes Koneksi untuk melanjutkan."
                } else status.text = "Izin USB tidak diberikan."
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        usbManager = getSystemService(USB_SERVICE) as UsbManager
        registerReceiver(permissionReceiver, IntentFilter(actionUsbPermission))
        buildUi()
        scanPrinters()
    }

    private fun buildUi() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(28, 24, 28, 24)
            setBackgroundColor(0xFFF5F7FA.toInt())
        }
        val title = TextView(this).apply {
            text = "BARCODE PET SHOP"
            textSize = 24f; setTextColor(0xFF17324D.toInt()); gravity = Gravity.CENTER
        }
        root.addView(title, lp())
        root.addView(label("Printer USB"), lp())
        printerSpinner = Spinner(this)
        root.addView(printerSpinner, lp())
        val scan = Button(this).apply { text = "DETEKSI ULANG PRINTER"; setOnClickListener { scanPrinters() } }
        root.addView(scan, lp())
        status = TextView(this).apply {
            text = "Memeriksa USB..."; textSize = 14f; setTextColor(0xFF40566D.toInt())
        }
        root.addView(status, lp())
        root.addView(label("Nomor Barcode"), lp())
        codeInput = edit("Masukkan nomor barcode")
        root.addView(codeInput, lp())
        root.addView(label("Nama Barang"), lp())
        nameInput = edit("Masukkan nama barang")
        root.addView(nameInput, lp())
        root.addView(label("Jumlah Cetak"), lp())
        qtyInput = edit("Contoh: 10", true)
        root.addView(qtyInput, lp())
        val print = Button(this).apply {
            text = "CETAK BARCODE"
            textSize = 18f
            setOnClickListener { validateAndPrint() }
        }
        root.addView(print, LinearLayout.LayoutParams(-1, 58).apply { topMargin = 18 })
        val note = TextView(this).apply {
            text = "Layout target: 108 × 16 mm • 3 kolom • label 33,8 × 16 mm • PPLB"
            textSize = 12f; setTextColor(0xFF667788.toInt()); gravity = Gravity.CENTER
        }
        root.addView(note, lp())
        val scroll = ScrollView(this); scroll.addView(root)
        setContentView(scroll)
    }

    private fun lp() = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = 8 }
    private fun label(s: String) = TextView(this).apply {
        text = s; textSize = 15f; setTextColor(0xFF20364A.toInt())
    }
    private fun edit(hintText: String, numeric: Boolean = false) = EditText(this).apply {
        hint = hintText; textSize = 16f
        if (numeric) inputType = android.text.InputType.TYPE_CLASS_NUMBER
        else inputType = android.text.InputType.TYPE_CLASS_TEXT
        setSingleLine(true)
        setPadding(16, 12, 16, 12)
        setBackgroundColor(0xFFFFFFFF.toInt())
    }

    private fun scanPrinters() {
        devices.clear()
        devices.addAll(usbManager.deviceList.values)
        val names = if (devices.isEmpty()) listOf("Tidak ada perangkat USB terdeteksi")
                    else devices.map { "${it.productName ?: "USB device"}  (VID ${it.vendorId}, PID ${it.productId})" }
        printerSpinner.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, names)
        status.text = if (devices.isEmpty()) "Belum ada perangkat USB. Periksa kabel, port, dan daya printer."
                      else "${devices.size} perangkat USB terdeteksi. Pilih perangkat printer."
        if (devices.isNotEmpty()) requestUsbPermission(devices[0])
    }
private fun inspectUsbInterface(device: UsbDevice): String {
    val result = StringBuilder()

    for (i in 0 until device.interfaceCount) {
        val usbInterface = device.getInterface(i)

        result.append("Interface $i")
            .append(" | Class: ${usbInterface.interfaceClass}")
            .append(" | Subclass: ${usbInterface.interfaceSubclass}")
            .append(" | Protocol: ${usbInterface.interfaceProtocol}")
            .append(" | Endpoints: ${usbInterface.endpointCount}")
            .append("\n")

        for (j in 0 until usbInterface.endpointCount) {
            val endpoint = usbInterface.getEndpoint(j)
            result.append("  Endpoint $j")
                .append(" | Address: ${endpoint.address}")
                .append(" | Direction: ${endpoint.direction}")
                .append(" | Type: ${endpoint.type}")
                .append("\n")
        }
    }

    return result.toString()
}
    private fun requestUsbPermission(device: UsbDevice) {
        val intent = PendingIntent.getBroadcast(
            this, 0, Intent(actionUsbPermission),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
        )
        usbManager.requestPermission(device, intent)
    }

    private fun validateAndPrint() {
        val code = codeInput.text.toString().trim()
        val name = nameInput.text.toString().trim()
        val qty = qtyInput.text.toString().toIntOrNull()
        if (code.isEmpty() || name.isEmpty() || qty == null || qty < 1) {
            status.text = "Lengkapi nomor barcode, nama barang, dan jumlah cetak."
            return
        }
        if (devices.isEmpty()) {
            status.text = "Printer USB belum terdeteksi."
            return
        }
        val device = devices.getOrNull(printerSpinner.selectedItemPosition)
        if (device == null) { status.text = "Pilih perangkat USB."; return }
        if (!usbManager.hasPermission(device)) {
            requestUsbPermission(device)
            status.text = "Meminta izin USB. Tekan CETAK BARCODE lagi setelah izin diberikan."
            return
        }
        val usbInfo = inspectUsbInterface(device)
status.text = "USB PRINTER INFO\nVID: ${device.vendorId}\nPID: ${device.productId}\n\n$usbInfo"
        Toast.makeText(this, "Koneksi USB terdeteksi. Pengujian cetak fisik masih perlu dilakukan.", Toast.LENGTH_LONG).show()
    }

    override fun onDestroy() {
        try { unregisterReceiver(permissionReceiver) } catch (_: Exception) {}
        super.onDestroy()
    }
}
