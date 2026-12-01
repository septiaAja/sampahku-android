package com.sampahku.app.data.repository

import android.content.ContentValues
import android.content.Context
import android.content.pm.ApplicationInfo
import android.database.sqlite.SQLiteDatabase
import android.os.Handler
import android.os.Looper
import android.util.Log
import com.sampahku.app.R
import com.sampahku.app.SampahkuApp
import com.sampahku.app.data.local.SampahkuDb
import com.sampahku.app.data.model.Setoran
import org.json.JSONArray
import java.util.UUID

class Registration(private val onRemove: () -> Unit) { fun remove() = onRemove() }

/**
 * Repository data setoran berbasis SQLite (persisten, dipisah per akun lewat kolom uid).
 * Data versi lama (SharedPreferences/JSON) dimigrasikan otomatis satu kali agar tidak hilang.
 */
class SetoranRepository {
    private val ctx get() = SampahkuApp.instance
    private val helper get() = SampahkuDb.get(ctx)
    private val legacy get() = ctx.getSharedPreferences("sampahku_data", Context.MODE_PRIVATE)
    private val uid get() = AuthRepository().currentUid().orEmpty()
    private fun msg(id: Int) = ctx.getString(id)

    /** Pesan error untuk pengguna. Pada build debug, detail penyebab ikut ditampilkan untuk memudahkan pelacakan. */
    private fun fail(id: Int, e: Exception): String {
        Log.e(TAG, "Operasi database gagal", e)
        val debuggable = (ctx.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0
        return if (debuggable) "${msg(id)} [${e.javaClass.simpleName}: ${e.message}]" else msg(id)
    }

    /** Pindahkan data lama dari SharedPreferences ke SQLite (idempoten; data rusak dilewati tanpa crash). */
    private fun migrateLegacy(u: String) {
        synchronized(LOCK) {
            val key = "setoran_$u"
            val json = legacy.getString(key, null) ?: return
            try {
                val arr = JSONArray(json)
                val w = helper.writableDatabase
                w.beginTransaction()
                try {
                    for (i in 0 until arr.length()) {
                        val o = arr.getJSONObject(i)
                        val cv = ContentValues().apply {
                            put("id", o.getString("id"))
                            put("uid", u)
                            put("nama", o.optString("nama"))
                            put("jenis", o.optString("jenis"))
                            put("berat", o.optDouble("berat", 0.0))
                            put("berat_detail", o.optString("beratDetail", ""))
                            put("tanggal", o.optLong("tgl", System.currentTimeMillis()))
                            put("status", o.optString("status", "Diterima"))
                            put("catatan", o.optString("catatan"))
                            put("alamat", o.optString("alamat"))
                            put("foto", o.optString("foto"))
                        }
                        w.insertWithOnConflict(SampahkuDb.TABLE, null, cv, SQLiteDatabase.CONFLICT_IGNORE)
                    }
                    w.setTransactionSuccessful()
                } finally {
                    w.endTransaction()
                }
                legacy.edit().remove(key).apply()
            } catch (_: Exception) {
                // data lama tidak terbaca: dilewati agar aplikasi tetap berjalan
            }
        }
    }

    private fun load(u: String): List<Setoran> {
        migrateLegacy(u)
        return helper.readableDatabase
            .query(SampahkuDb.TABLE, null, "uid = ?", arrayOf(u), null, null, "tanggal DESC")
            .use { c ->
                val iId = c.getColumnIndexOrThrow("id")
                val iNama = c.getColumnIndexOrThrow("nama")
                val iJenis = c.getColumnIndexOrThrow("jenis")
                val iBerat = c.getColumnIndexOrThrow("berat")
                val iDetail = c.getColumnIndexOrThrow("berat_detail")
                val iTgl = c.getColumnIndexOrThrow("tanggal")
                val iStatus = c.getColumnIndexOrThrow("status")
                val iCatatan = c.getColumnIndexOrThrow("catatan")
                val iAlamat = c.getColumnIndexOrThrow("alamat")
                val iFoto = c.getColumnIndexOrThrow("foto")
                val out = ArrayList<Setoran>(c.count)
                while (c.moveToNext()) {
                    out.add(
                        Setoran(
                            c.getString(iId), c.getString(iNama), c.getString(iJenis), c.getDouble(iBerat),
                            c.getString(iDetail), c.getLong(iTgl), c.getString(iStatus),
                            c.getString(iCatatan), c.getString(iAlamat), c.getString(iFoto)
                        )
                    )
                }
                out
            }
    }

    /** Memuat data di thread latar; hasil dikirim ke main thread. Kegagalan membaca dilaporkan lewat onError. */
    fun listen(onData: (List<Setoran>) -> Unit, onError: (String) -> Unit): Registration {
        val u = uid
        var active = true
        IO.execute {
            val result = try { Result.success(load(u)) } catch (e: Exception) { Result.failure<List<Setoran>>(e) }
            MAIN.post {
                if (active) {
                    result.onSuccess { onData(it) }
                    result.onFailure { e ->
                        Log.e(TAG, "Gagal memuat data", e)
                        onError(msg(R.string.err_load_failed))
                    }
                }
            }
        }
        return Registration { active = false }
    }

    /** Create (id kosong) atau Update (id terisi). */
    fun save(s: Setoran, cb: (String?) -> Unit) {
        val u = uid
        if (u.isEmpty()) return cb(msg(R.string.err_session_expired))
        val error: String? = try {
            migrateLegacy(u)
            val cv = ContentValues().apply {
                put("id", s.id.ifEmpty { UUID.randomUUID().toString() })
                put("uid", u)
                put("nama", s.namaPenyetor)
                put("jenis", s.idJenis)
                put("berat", s.berat)
                put("berat_detail", s.beratDetail)
                put("tanggal", s.tanggal)
                put("status", s.status)
                put("catatan", s.catatan)
                put("alamat", s.alamat)
                put("foto", s.foto)
            }
            // replaceOrThrow: insert/update (REPLACE) dan melempar exception beserta penyebabnya bila gagal
            helper.writableDatabase.replaceOrThrow(SampahkuDb.TABLE, null, cv)
            null
        } catch (e: Exception) {
            fail(R.string.err_save_failed, e)
        }
        cb(error)
    }

    fun delete(id: String, cb: (String?) -> Unit) {
        val u = uid
        val error: String? = try {
            helper.writableDatabase.delete(SampahkuDb.TABLE, "id = ? AND uid = ?", arrayOf(id, u))
            null
        } catch (e: Exception) {
            fail(R.string.err_delete_failed, e)
        }
        cb(error)
    }

    private companion object {
        const val TAG = "SetoranRepo"
        val IO: java.util.concurrent.ExecutorService = java.util.concurrent.Executors.newSingleThreadExecutor()
        val MAIN = Handler(Looper.getMainLooper())
        val LOCK = Any()
    }
}
