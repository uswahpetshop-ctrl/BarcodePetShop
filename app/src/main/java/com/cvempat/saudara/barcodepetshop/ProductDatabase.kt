package com.cvempat.saudara.barcodepetshop

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import java.io.File

data class Product(
    val id: Long,
    val code: String,
    val name: String
)

class ProductDatabase(context: Context) :
    SQLiteOpenHelper(context, DATABASE_NAME, null, DATABASE_VERSION) {

    init {
        installBundledDatabase(context.applicationContext)
    }

    private fun installBundledDatabase(context: Context) {
        val target = context.getDatabasePath(DATABASE_NAME)
        var needsInstall = !target.exists() || target.length() == 0L

        if (!needsInstall) {
            try {
                SQLiteDatabase.openDatabase(
                    target.absolutePath,
                    null,
                    SQLiteDatabase.OPEN_READONLY
                ).use { existing ->
                    val count = existing.rawQuery("SELECT COUNT(*) FROM products", null).use {
                        if (it.moveToFirst()) it.getInt(0) else 0
                    }
                    needsInstall = count == 0
                }
            } catch (_: Exception) {
                needsInstall = true
            }
        }

        if (!needsInstall) return

        target.parentFile?.mkdirs()
        val temp = File(target.parentFile, "$DATABASE_NAME.new")
        context.assets.open(ASSET_DATABASE_NAME).use { input ->
            temp.outputStream().use { output -> input.copyTo(output) }
        }
        if (target.exists()) target.delete()
        if (!temp.renameTo(target)) {
            temp.copyTo(target, overwrite = true)
            temp.delete()
        }
    }

    override fun onCreate(db: SQLiteDatabase) {
        // The bundled SQLite database is copied into place before it is opened.
        // This fallback keeps the helper valid if the asset is unavailable.
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS products (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                code TEXT NOT NULL UNIQUE,
                name TEXT NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_products_name ON products(name)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        // Product schema is unchanged.
    }

    fun upsertProducts(products: List<Pair<String, String>>): Int {
        val db = writableDatabase
        var changed = 0
        db.beginTransaction()
        try {
            for ((rawCode, rawName) in products) {
                val code = rawCode.trim()
                val name = rawName.trim()
                if (code.isEmpty() || name.isEmpty()) continue
                val values = ContentValues().apply {
                    put("code", code)
                    put("name", name)
                }
                val result = db.insertWithOnConflict(
                    "products", null, values, SQLiteDatabase.CONFLICT_REPLACE
                )
                if (result != -1L) changed++
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        return changed
    }

    fun search(query: String, limit: Int = 1500): List<Product> {
        val term = query.trim()
        val cursor = readableDatabase.query(
            "products",
            arrayOf("id", "code", "name"),
            if (term.isEmpty()) null else "code LIKE ? OR name LIKE ?",
            if (term.isEmpty()) null else arrayOf("%$term%", "%$term%"),
            null,
            null,
            "name COLLATE NOCASE ASC",
            limit.coerceIn(1, 1500).toString()
        )
        return cursor.use {
            buildList {
                while (it.moveToNext()) {
                    add(Product(it.getLong(0), it.getString(1), it.getString(2)))
                }
            }
        }
    }

    fun countProducts(): Int {
        readableDatabase.rawQuery("SELECT COUNT(*) FROM products", null).use {
            return if (it.moveToFirst()) it.getInt(0) else 0
        }
    }

    companion object {
        private const val DATABASE_NAME = "barcode_pet_shop.db"
        private const val ASSET_DATABASE_NAME = "barcode_pet_shop.db"
        private const val DATABASE_VERSION = 1
    }
}
