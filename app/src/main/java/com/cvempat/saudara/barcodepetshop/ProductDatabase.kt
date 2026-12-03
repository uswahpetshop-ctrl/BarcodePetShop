package com.cvempat.saudara.barcodepetshop

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

data class Product(
    val id: Long,
    val code: String,
    val name: String
)

class ProductDatabase(context: Context) :
    SQLiteOpenHelper(context, DATABASE_NAME, null, DATABASE_VERSION) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE products (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                code TEXT NOT NULL UNIQUE,
                name TEXT NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX idx_products_name ON products(name)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        // Keep existing product data when the schema is extended in future versions.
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
                    "products",
                    null,
                    values,
                    SQLiteDatabase.CONFLICT_REPLACE
                )
                if (result != -1L) changed++
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        return changed
    }

    fun search(query: String, limit: Int = 200): List<Product> {
        val term = query.trim()
        val cursor = readableDatabase.query(
            "products",
            arrayOf("id", "code", "name"),
            if (term.isEmpty()) null else "code LIKE ? OR name LIKE ?",
            if (term.isEmpty()) null else arrayOf("%$term%", "%$term%"),
            null,
            null,
            "name COLLATE NOCASE ASC",
            limit.coerceIn(1, 1000).toString()
        )

        return cursor.use {
            buildList {
                while (it.moveToNext()) {
                    add(
                        Product(
                            id = it.getLong(0),
                            code = it.getString(1),
                            name = it.getString(2)
                        )
                    )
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
        private const val DATABASE_VERSION = 1
    }
}
