package com.sampahku.app.data.local

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

/**
 * Database SQLite lokal Sampahku (penyimpanan persisten).
 * Tabel `setoran` menyimpan data utama; kolom `uid` memisahkan data tiap akun.
 */
class SampahkuDb private constructor(context: Context) :
    SQLiteOpenHelper(context, DB_NAME, null, DB_VERSION) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE $TABLE (
                id TEXT PRIMARY KEY NOT NULL,
                uid TEXT NOT NULL,
                nama TEXT NOT NULL,
                jenis TEXT NOT NULL,
                berat REAL NOT NULL,
                berat_detail TEXT NOT NULL DEFAULT '',
                tanggal INTEGER NOT NULL,
                status TEXT NOT NULL,
                catatan TEXT NOT NULL DEFAULT '',
                alamat TEXT NOT NULL DEFAULT '',
                foto TEXT NOT NULL DEFAULT ''
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX idx_setoran_uid_tanggal ON $TABLE(uid, tanggal DESC)")
    }

    override fun onDowngrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        // File database bernama sama dengan versi lebih tinggi (mis. sisa instalasi lama) tidak boleh
        // membuat aplikasi gagal menyimpan: bangun ulang tabelnya.
        db.execSQL("DROP INDEX IF EXISTS idx_setoran_uid_tanggal")
        db.execSQL("DROP TABLE IF EXISTS $TABLE")
        onCreate(db)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        // Versi 1: belum ada migrasi skema. Tambahkan ALTER TABLE di sini saat DB_VERSION dinaikkan.
    }

    companion object {
        const val TABLE = "setoran"
        private const val DB_NAME = "sampahku.db"
        private const val DB_VERSION = 1

        @Volatile private var instance: SampahkuDb? = null

        fun get(context: Context): SampahkuDb =
            instance ?: synchronized(this) {
                instance ?: SampahkuDb(context.applicationContext).also { instance = it }
            }
    }
}
