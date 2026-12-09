package com.zulhanpedia.lacisandi.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.zulhanpedia.lacisandi.model.VaultEntry
import java.time.Instant

class VaultDatabaseHelper(
    context: Context,
    private val crypto: KeystoreCrypto
) : SQLiteOpenHelper(context, DB_NAME, null, DB_VERSION) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE $TABLE_ENTRIES (
                id TEXT PRIMARY KEY,
                app_name TEXT NOT NULL,
                app_url TEXT NOT NULL,
                group_key TEXT NOT NULL,
                category TEXT NOT NULL,
                username TEXT NOT NULL,
                password_enc TEXT NOT NULL,
                notes_enc TEXT NOT NULL,
                created_at TEXT NOT NULL,
                updated_at TEXT NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX idx_vault_group_key ON $TABLE_ENTRIES(group_key)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit

    fun getAllEntries(): List<VaultEntry> {
        val db = readableDatabase
        val list = mutableListOf<VaultEntry>()
        db.rawQuery(
            "SELECT id, app_name, app_url, group_key, category, username, password_enc, notes_enc, created_at, updated_at FROM $TABLE_ENTRIES ORDER BY updated_at DESC",
            null
        ).use { cursor ->
            while (cursor.moveToNext()) {
                list.add(
                    VaultEntry(
                        id = cursor.getString(0),
                        appName = cursor.getString(1),
                        appUrl = cursor.getString(2),
                        groupKey = cursor.getString(3),
                        category = cursor.getString(4),
                        username = cursor.getString(5),
                        password = crypto.decryptField(cursor.getString(6)),
                        notes = crypto.decryptField(cursor.getString(7)),
                        createdAt = cursor.getString(8),
                        updatedAt = cursor.getString(9)
                    )
                )
            }
        }
        return list
    }

    fun upsertEntry(entry: VaultEntry) {
        writableDatabase.insertWithOnConflict(
            TABLE_ENTRIES,
            null,
            toContentValues(entry),
            SQLiteDatabase.CONFLICT_REPLACE
        )
    }

    fun deleteEntry(id: String) {
        writableDatabase.delete(TABLE_ENTRIES, "id = ?", arrayOf(id))
    }

    fun restoreEntries(restored: List<VaultEntry>, replaceExisting: Boolean) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            if (replaceExisting) {
                db.delete(TABLE_ENTRIES, null, null)
            }
            for (item in restored) {
                val conflictMode = if (replaceExisting) {
                    SQLiteDatabase.CONFLICT_REPLACE
                } else {
                    SQLiteDatabase.CONFLICT_IGNORE
                }
                db.insertWithOnConflict(TABLE_ENTRIES, null, toContentValues(item), conflictMode)
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    private fun toContentValues(entry: VaultEntry): ContentValues {
        return ContentValues().apply {
            put("id", entry.id)
            put("app_name", entry.appName)
            put("app_url", entry.appUrl)
            put("group_key", entry.groupKey)
            put("category", entry.category)
            put("username", entry.username)
            put("password_enc", crypto.encryptField(entry.password))
            put("notes_enc", crypto.encryptField(entry.notes))
            put("created_at", entry.createdAt)
            put("updated_at", entry.updatedAt)
        }
    }

    companion object {
        private const val DB_NAME = "lacisandi_vault.db"
        private const val DB_VERSION = 1
        private const val TABLE_ENTRIES = "vault_entries"
    }
}
