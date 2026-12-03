package com.cvempat.saudara.barcodepetshop

import android.util.Xml
import org.xmlpull.v1.XmlPullParser
import java.io.InputStream
import java.util.zip.ZipInputStream

/**
 * Minimal offline XLSX reader for the two-column product template:
 * "Kode Barang" and "Nama Barang". Reads the first worksheet.
 */
object XlsxProductImporter {

    fun readProducts(input: InputStream): List<Pair<String, String>> {
        val entries = linkedMapOf<String, ByteArray>()
        ZipInputStream(input).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                if (!entry.isDirectory) {
                    entries[entry.name] = zip.readBytes()
                }
                zip.closeEntry()
            }
        }

        val sharedStrings = entries["xl/sharedStrings.xml"]
            ?.let(::parseSharedStrings)
            ?: emptyList()

        val sheetPath = findFirstSheetPath(entries)
        val sheetBytes = entries[sheetPath]
            ?: throw IllegalArgumentException("Sheet pertama tidak ditemukan di file Excel.")

        return parseSheet(sheetBytes, sharedStrings)
    }

    private fun findFirstSheetPath(entries: Map<String, ByteArray>): String {
        val workbook = entries["xl/workbook.xml"]
            ?: return "xl/worksheets/sheet1.xml"

        val workbookParser = parser(workbook)
        var relationshipId: String? = null
        var foundSheet = false

        while (workbookParser.eventType != XmlPullParser.END_DOCUMENT) {
            if (workbookParser.eventType == XmlPullParser.START_TAG &&
                workbookParser.name == "sheet"
            ) {
                relationshipId = workbookParser.getAttributeValue(
                    "http://schemas.openxmlformats.org/officeDocument/2006/relationships",
                    "id"
                )
                foundSheet = true
                break
            }
            workbookParser.next()
        }
        workbookParser.close()

        if (!foundSheet || relationshipId == null) {
            return "xl/worksheets/sheet1.xml"
        }

        val rels = entries["xl/_rels/workbook.xml.rels"]
            ?: return "xl/worksheets/sheet1.xml"
        val relParser = parser(rels)
        var target: String? = null

        while (relParser.eventType != XmlPullParser.END_DOCUMENT) {
            if (relParser.eventType == XmlPullParser.START_TAG &&
                relParser.name == "Relationship" &&
                relParser.getAttributeValue(null, "Id") == relationshipId
            ) {
                target = relParser.getAttributeValue(null, "Target")
                break
            }
            relParser.next()
        }
        relParser.close()

        val resolved = target ?: return "xl/worksheets/sheet1.xml"
        return when {
            resolved.startsWith("/") -> resolved.removePrefix("/")
            resolved.startsWith("xl/") -> resolved
            else -> "xl/$resolved"
        }
    }

    private fun parseSharedStrings(bytes: ByteArray): List<String> {
        val p = parser(bytes)
        val values = mutableListOf<String>()
        var inString = false
        val current = StringBuilder()

        while (p.eventType != XmlPullParser.END_DOCUMENT) {
            when (p.eventType) {
                XmlPullParser.START_TAG -> if (p.name == "si") {
                    inString = true
                    current.setLength(0)
                }
                XmlPullParser.TEXT -> if (inString) current.append(p.text)
                XmlPullParser.END_TAG -> if (p.name == "si") {
                    values.add(current.toString())
                    inString = false
                }
            }
            p.next()
        }
        p.close()
        return values
    }

    private fun parseSheet(
        bytes: ByteArray,
        sharedStrings: List<String>
    ): List<Pair<String, String>> {
        val p = parser(bytes)
        val rows = mutableListOf<Map<Int, String>>()
        var row = linkedMapOf<Int, String>()
        var cellType: String? = null
        var cellColumn = 0
        var cellValue = StringBuilder()
        var inValue = false
        var inInlineText = false

        while (p.eventType != XmlPullParser.END_DOCUMENT) {
            when (p.eventType) {
                XmlPullParser.START_TAG -> when (p.name) {
                    "row" -> row = linkedMapOf()
                    "c" -> {
                        val ref = p.getAttributeValue(null, "r") ?: ""
                        cellColumn = columnIndex(ref)
                        cellType = p.getAttributeValue(null, "t")
                        cellValue = StringBuilder()
                    }
                    "v" -> inValue = true
                    "t" -> if (cellType == "inlineStr") inInlineText = true
                }
                XmlPullParser.TEXT -> if (inValue || inInlineText) {
                    cellValue.append(p.text)
                }
                XmlPullParser.END_TAG -> when (p.name) {
                    "v" -> inValue = false
                    "t" -> inInlineText = false
                    "c" -> {
                        val raw = cellValue.toString()
                        val value = if (cellType == "s") {
                            sharedStrings.getOrNull(raw.toIntOrNull() ?: -1).orEmpty()
                        } else raw
                        row[cellColumn] = value
                    }
                    "row" -> rows.add(row)
                }
            }
            p.next()
        }
        p.close()

        if (rows.isEmpty()) return emptyList()

        val header = rows.first()
        val codeColumn = header.entries.firstOrNull {
            normalizeHeader(it.value) == "kodebarang"
        }?.key ?: throw IllegalArgumentException("Kolom 'Kode Barang' tidak ditemukan.")

        val nameColumn = header.entries.firstOrNull {
            normalizeHeader(it.value) == "namabarang"
        }?.key ?: throw IllegalArgumentException("Kolom 'Nama Barang' tidak ditemukan.")

        return rows.drop(1).mapNotNull { cells ->
            val code = cells[codeColumn]?.trim().orEmpty()
            val name = cells[nameColumn]?.trim().orEmpty()
            if (code.isBlank() || name.isBlank()) null else code to name
        }
    }

    private fun normalizeHeader(value: String): String =
        value.trim().lowercase().replace(Regex("[\\s_]+"), "")

    private fun columnIndex(reference: String): Int {
        val letters = reference.takeWhile { it.isLetter() }.uppercase()
        var result = 0
        for (char in letters) result = result * 26 + (char - 'A' + 1)
        return (result - 1).coerceAtLeast(0)
    }

    private fun parser(bytes: ByteArray): XmlPullParser =
        Xml.newPullParser().apply {
            setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
            setInput(bytes.inputStream(), "UTF-8")
        }
}
