package com.cvempat.saudara.barcodepetshop

import android.app.Activity
import android.app.PendingIntent
import android.net.Uri
import android.provider.OpenableColumns
import android.content.*
import android.hardware.usb.*
import android.os.Bundle
import android.view.Gravity
import android.widget.*
import android.text.InputType
import android.text.TextWatcher
import android.text.Editable
import java.nio.charset.Charset

class MainActivity : Activity() {

    private lateinit var usbManager: UsbManager
    private lateinit var status: TextView
    private lateinit var printerSpinner: Spinner
    private lateinit var codeInput: EditText
    private lateinit var nameInput: EditText
    private lateinit var qtyInput: EditText
    private lateinit var productDb: ProductDatabase
    private lateinit var productCountView: TextView
    private lateinit var searchProductsInput: EditText
    private lateinit var productRows: LinearLayout
    private val selectedQuantities = linkedMapOf<String, String>()
    private val importRequestCode = 2401

    private val devices = mutableListOf<UsbDevice>()

    private val actionUsbPermission =
        "com.cvempat.saudara.barcodepetshop.USB_PERMISSION"

    // VID Argox dan PID printer utama serta cabang
    private val supportedVendorId = 5732
    private val supportedProductIds = setOf(2187, 2272)

    private val permissionReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action == actionUsbPermission) {
                val device = intent.getParcelableExtra<UsbDevice>(
                    UsbManager.EXTRA_DEVICE
                )

                val granted = intent.getBooleanExtra(
                    UsbManager.EXTRA_PERMISSION_GRANTED,
                    false
                )

                status.text = if (granted && device != null) {
                    "Izin USB diberikan. Silakan tekan CETAK BARCODE."
                } else {
                    "Izin USB tidak diberikan."
                }
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        usbManager = getSystemService(USB_SERVICE) as UsbManager
        productDb = ProductDatabase(this)

        registerReceiver(
            permissionReceiver,
            IntentFilter(actionUsbPermission)
        )

        buildUi()
        scanPrinters()
        refreshProductRows()
    }

    private fun buildUi() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(28, 24, 28, 24)
            setBackgroundColor(0xFFF5F7FA.toInt())
        }

        val title = TextView(this).apply {
            text = "BARCODE PET SHOP"
            textSize = 24f
            setTextColor(0xFF17324D.toInt())
            gravity = Gravity.CENTER
        }

        root.addView(title, lp())
        root.addView(label("Printer USB"), lp())

        printerSpinner = Spinner(this)
        root.addView(printerSpinner, lp())

        val scan = Button(this).apply {
            text = "DETEKSI ULANG PRINTER"
            setOnClickListener { scanPrinters() }
        }

        root.addView(scan, lp())

        status = TextView(this).apply {
            text = "Memeriksa USB..."
            textSize = 14f
            setTextColor(0xFF40566D.toInt())
        }

        root.addView(status, lp())

        val importButton = Button(this).apply {
            text = "IMPOR DATA PRODUK EXCEL (.XLSX)"
            setOnClickListener {
                val picker = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                    addCategory(Intent.CATEGORY_OPENABLE)
                    type = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
                }
                startActivityForResult(picker, importRequestCode)
            }
        }
        root.addView(importButton, lp())
        productCountView = label("Produk tersimpan: ${productDb.countProducts()}")
        root.addView(productCountView, lp())

        searchProductsInput = edit("Cari nama barang atau kode barcode")
        root.addView(label("Cari produk tersimpan"), lp())
        root.addView(searchProductsInput, lp())
        productRows = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        root.addView(productRows, lp())
        searchProductsInput.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) { refreshProductRows() }
            override fun afterTextChanged(s: Editable?) {}
        })
        val printSelected = Button(this).apply {
            text = "CETAK PRODUK TERPILIH"
            textSize = 17f
            setOnClickListener { printSelectedProducts() }
        }
        root.addView(printSelected, LinearLayout.LayoutParams(-1, 58).apply { topMargin = 8 })

        root.addView(label("Cetak manual"), lp())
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
            textSize = 17f
            setOnClickListener { validateAndPrint() }
        }

        root.addView(
            print,
            LinearLayout.LayoutParams(-1, 58).apply {
                topMargin = 18
            }
        )

        val note = TextView(this).apply {
            text = "3 label per baris • Ukuran 33,3 × 16 mm\nPPLB • USB"
            textSize = 12f
            setTextColor(0xFF667788.toInt())
            gravity = Gravity.CENTER
        }

        root.addView(note, lp())

        val scroll = ScrollView(this)
        scroll.addView(root)
        setContentView(scroll)
    }


    @Deprecated("Deprecated in Android API")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == importRequestCode && resultCode == RESULT_OK) {
            val uri = data?.data ?: return
            try {
                val input = contentResolver.openInputStream(uri)
                    ?: throw Exception("File tidak dapat dibuka.")
                val products = input.use { XlsxProductImporter.readProducts(it) }
                val saved = productDb.upsertProducts(products)
                productCountView.text = "Produk tersimpan: ${productDb.countProducts()}"
                status.text = "Impor selesai. ${products.size} baris dibaca; ${saved} data diproses."
            } catch (e: Exception) {
                status.text = "Impor gagal: ${e.message ?: "Format Excel tidak sesuai"}"
            }
        }
    }


    private fun refreshProductRows() {
        if (!::productRows.isInitialized) return
        val matches = productDb.search(searchProductsInput.text.toString(), 200)
        productRows.removeAllViews()
        matches.forEach { product ->
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(8, 4, 8, 4)
                setBackgroundColor(0xFFFFFFFF.toInt())
            }
            val check = CheckBox(this).apply {
                text = "\${product.name}\n\${product.code}"
                textSize = 13f
                isChecked = selectedQuantities.containsKey(product.code)
            }
            val qty = EditText(this).apply {
                hint = "Qty"
                inputType = InputType.TYPE_CLASS_NUMBER
                setSingleLine(true)
                setEms(3)
                textSize = 14f
                setText(selectedQuantities[product.code] ?: "1")
                isEnabled = check.isChecked
            }
            check.setOnCheckedChangeListener { _, checked ->
                qty.isEnabled = checked
                if (checked) {
                    selectedQuantities[product.code] = qty.text.toString().ifBlank { "1" }
                } else {
                    selectedQuantities.remove(product.code)
                }
            }
            qty.addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                    if (check.isChecked) selectedQuantities[product.code] = s?.toString().orEmpty()
                }
                override fun afterTextChanged(s: Editable?) {}
            })
            row.addView(check, LinearLayout.LayoutParams(0, -2, 1f))
            row.addView(qty, LinearLayout.LayoutParams(-2, -2))
            productRows.addView(row, lp())
        }
        productCountView.text = "Produk tersimpan: \${productDb.countProducts()} • Hasil pencarian: \${matches.size}"
    }

    private fun makePplbBatch(items: List<Pair<Product, Int>>): ByteArray {
        val columns = listOf(0, 282, 564)
        val commands = StringBuilder()
        val labels = items.flatMap { (product, quantity) -> List(quantity) { product } }
        labels.chunked(3).forEach { row ->
            commands.append("N\n")
            commands.append("q832\n")
            row.forEachIndexed { index, product ->
                val x = columns[index] + 8
                val safeName = product.name
                    .replace("\"", "'")
                    .replace("\n", " ")
                    .replace("\r", " ")
                    .filter { it.code in 32..126 }
                    .take(24)
                val safeCode = product.code.filter { it.isLetterOrDigit() || it in "-_./" }
                commands.append("A\${x},8,0,2,1,1,N,\"\${safeName}\"\n")
                commands.append("B\${x},35,0,1,3,7,55,B,\"\${safeCode}\"\n")
            }
            commands.append("P1\n")
        }
        return commands.toString().toByteArray(Charset.forName("US-ASCII"))
    }

    private fun printSelectedProducts() {
        if (selectedQuantities.isEmpty()) {
            status.text = "Centang minimal satu produk terlebih dahulu."
            return
        }
        val productsByCode = productDb.search("", 1000).associateBy { it.code }
        val items = mutableListOf<Pair<Product, Int>>()
        for ((code, rawQty) in selectedQuantities) {
            val product = productsByCode[code] ?: continue
            val quantity = rawQty.toIntOrNull()
            if (quantity == null || quantity !in 1..500) {
                status.text = "Jumlah label untuk ${product.name} harus 1 sampai 500."
                return
            }
            items.add(product to quantity)
        }
        val total = items.sumOf { it.second }
        if (items.isEmpty()) { status.text = "Produk terpilih tidak ditemukan."; return }
        if (total > 2000) { status.text = "Total cetak maksimal 2.000 label per proses."; return }
        val device = devices.getOrNull(printerSpinner.selectedItemPosition)
        if (device == null) { status.text = "Pilih printer USB."; return }
        if (!usbManager.hasPermission(device)) {
            requestUsbPermission(device)
            status.text = "Meminta izin USB. Tekan CETAK PRODUK TERPILIH lagi setelah izin diberikan."
            return
        }
        if (device.vendorId != supportedVendorId || device.productId !in supportedProductIds) {
            status.text = "Perangkat bukan Argox CP-2140 yang didukung."
            return
        }
        try {
            status.text = "Mengirim $total label dari ${items.size} produk..."
            sendToPrinter(device, makePplbBatch(items))
            status.text = "$total label dari ${items.size} produk berhasil dikirim. Periksa hasil cetak."
        } catch (e: Exception) {
            status.text = "GAGAL MENCETAK: ${e.message ?: "Kesalahan USB"}"
        }
    }

    private fun lp() =
        LinearLayout.LayoutParams(-1, -2).apply {
            bottomMargin = 8
        }

    private fun label(value: String) =
        TextView(this).apply {
            text = value
            textSize = 15f
            setTextColor(0xFF20364A.toInt())
        }

    private fun edit(
        hintText: String,
        numeric: Boolean = false
    ) = EditText(this).apply {
        hint = hintText
        textSize = 16f

        inputType = if (numeric) {
            InputType.TYPE_CLASS_NUMBER
        } else {
            InputType.TYPE_CLASS_TEXT
        }

        setSingleLine(true)
        setPadding(16, 12, 16, 12)
        setBackgroundColor(0xFFFFFFFF.toInt())
    }

    private fun scanPrinters() {
        devices.clear()
        devices.addAll(usbManager.deviceList.values)

        val names = if (devices.isEmpty()) {
            listOf("Tidak ada perangkat USB terdeteksi")
        } else {
            devices.map {
                "${it.productName ?: "USB device"} " +
                    "(VID ${it.vendorId}, PID ${it.productId})"
            }
        }

        printerSpinner.adapter = ArrayAdapter(
            this,
            android.R.layout.simple_spinner_dropdown_item,
            names
        )

        status.text = if (devices.isEmpty()) {
            "Printer USB belum terdeteksi. Periksa kabel dan daya."
        } else {
            "${devices.size} perangkat USB terdeteksi."
        }

        if (devices.isNotEmpty()) {
            requestUsbPermission(devices[0])
        }
    }

    private fun requestUsbPermission(device: UsbDevice) {
        val intent = PendingIntent.getBroadcast(
            this,
            0,
            Intent(actionUsbPermission).setPackage(packageName),
            PendingIntent.FLAG_UPDATE_CURRENT or
                PendingIntent.FLAG_MUTABLE
        )

        usbManager.requestPermission(device, intent)
    }

    private fun makePplb(
        code: String,
        name: String,
        qty: Int
    ): ByteArray {

        val safeCode = code.filter {
            it.isLetterOrDigit() || it in "-_./"
        }

        val safeName = name
            .replace("\"", "'")
            .replace("\n", " ")
            .replace("\r", " ")
            .filter { it.code in 32..126 }
            .take(24)

        val columns = listOf(0, 282, 564)
        val commands = StringBuilder()

        var remaining = qty

        while (remaining > 0) {

            commands.append("N\n")
            commands.append("q832\n")

            val labelsThisRow = minOf(remaining, 3)

            for (i in 0 until labelsThisRow) {

                val x = columns[i] + 8

                commands.append(
                    "A$x,8,0,2,1,1,N,\"$safeName\"\n"
                )

                commands.append(
                    "B$x,35,0,1,3,7,55,B,\"$safeCode\"\n"
                )
            }

            commands.append("P1\n")

            remaining -= labelsThisRow
        }

        return commands.toString().toByteArray(
            Charset.forName("US-ASCII")
        )
    }

    private fun sendToPrinter(
        device: UsbDevice,
        data: ByteArray
    ): Boolean {

        val connection = usbManager.openDevice(device)
            ?: throw Exception("Tidak dapat membuka koneksi USB.")

        try {
            var printerInterface: UsbInterface? = null
            var outEndpoint: UsbEndpoint? = null

            for (i in 0 until device.interfaceCount) {

                val intf = device.getInterface(i)

                if (
                    intf.interfaceClass ==
                    UsbConstants.USB_CLASS_PRINTER
                ) {
                    for (j in 0 until intf.endpointCount) {

                        val endpoint = intf.getEndpoint(j)

                        if (
                            endpoint.direction ==
                            UsbConstants.USB_DIR_OUT &&
                            endpoint.type ==
                            UsbConstants.USB_ENDPOINT_XFER_BULK
                        ) {
                            printerInterface = intf
                            outEndpoint = endpoint
                            break
                        }
                    }
                }

                if (outEndpoint != null) break
            }

            val intf = printerInterface
                ?: throw Exception("Interface printer tidak ditemukan.")

            val endpoint = outEndpoint
                ?: throw Exception("USB OUT endpoint tidak ditemukan.")

            if (!connection.claimInterface(intf, true)) {
                throw Exception("Gagal mengakses interface printer.")
            }

            try {
                var offset = 0

                while (offset < data.size) {

                    val length = minOf(
                        16384,
                        data.size - offset
                    )

                    val sent = connection.bulkTransfer(
                        endpoint,
                        data,
                        offset,
                        length,
                        5000
                    )

                    if (sent <= 0) {
                        throw Exception(
                            "Pengiriman data USB gagal pada posisi $offset."
                        )
                    }

                    offset += sent
                }

            } finally {
                connection.releaseInterface(intf)
            }

            return true

        } finally {
            connection.close()
        }
    }

    private fun validateAndPrint() {

        val code = codeInput.text.toString().trim()
        val name = nameInput.text.toString().trim()
        val qty = qtyInput.text.toString().toIntOrNull()

        if (
            code.isEmpty() ||
            name.isEmpty() ||
            qty == null ||
            qty < 1 ||
            qty > 500
        ) {
            status.text =
                "Lengkapi data. Jumlah cetak harus 1 sampai 500."
            return
        }

        if (devices.isEmpty()) {
            status.text = "Printer USB belum terdeteksi."
            return
        }

        val device = devices.getOrNull(
            printerSpinner.selectedItemPosition
        )

        if (device == null) {
            status.text = "Pilih perangkat printer."
            return
        }

        if (!usbManager.hasPermission(device)) {
            requestUsbPermission(device)

            status.text =
                "Meminta izin USB. Tekan cetak lagi setelah izin diberikan."

            return
        }

        // Menerima Argox CP-2140 utama dan printer cabang
        if (
            device.vendorId != supportedVendorId ||
            device.productId !in supportedProductIds
        ) {
            status.text =
                "Perangkat bukan Argox CP-2140 yang didukung. " +
                "VID ${device.vendorId}, PID ${device.productId}."
            return
        }

        try {
            status.text = "Mengirim $qty label ke printer..."

            val data = makePplb(code, name, qty)

            sendToPrinter(device, data)

            status.text =
                "$qty label berhasil dikirim. Periksa hasil cetak."

            Toast.makeText(
                this,
                "$qty label dikirim ke printer.",
                Toast.LENGTH_LONG
            ).show()

        } catch (e: Exception) {

            status.text =
                "GAGAL MENCETAK: ${e.message ?: "Kesalahan USB"}"
        }
    }

    override fun onDestroy() {
        try {
            unregisterReceiver(permissionReceiver)
        } catch (_: Exception) {
        }

        super.onDestroy()
    }
}
