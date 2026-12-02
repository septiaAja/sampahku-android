package com.sampahku.app.data.repository

import android.content.Context
import android.content.pm.ApplicationInfo
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import android.util.Log
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.sampahku.app.R
import com.sampahku.app.SampahkuApp
import com.sampahku.app.data.model.Setoran
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.UUID

class Registration(private val onRemove: () -> Unit) { fun remove() = onRemove() }

/**
 * Repository data setoran berbasis Cloud Firestore (tersimpan di cloud dengan sinkronisasi foto via Base64, sinkron otomatis antar HP).
 */
class SetoranRepository {
    private val ctx get() = SampahkuApp.instance
    private val firestore get() = FirebaseFirestore.getInstance()
    private val uid get() = AuthRepository().currentUid().orEmpty()
    private fun msg(id: Int) = ctx.getString(id)

    private fun fail(id: Int, e: Exception?): String {
        Log.e(TAG, "Operasi Firestore gagal", e)
        val debuggable = (ctx.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0
        return if (debuggable && e != null) "${msg(id)} [${e.javaClass.simpleName}: ${e.message}]" else msg(id)
    }

    fun fileToBase64(path: String): String {
        if (path.isBlank()) return ""
        val f = File(path)
        if (f.exists() && f.isFile && f.length() > 0L) {
            try {
                val bmp = com.sampahku.app.utils.ImageUtils.decodeSampledBitmapFromFile(f.absolutePath, 600, 600)
                if (bmp != null) {
                    val stream = ByteArrayOutputStream()
                    bmp.compress(Bitmap.CompressFormat.JPEG, 70, stream)
                    return Base64.encodeToString(stream.toByteArray(), Base64.NO_WRAP)
                }
            } catch (e: Exception) {
                Log.e(TAG, "Gagal konversi file ke Base64", e)
            }
        }
        val sanitized = (if (path.contains(",")) path.substringAfter(",") else path).replace("\n", "").replace("\r", "").trim()
        return if (sanitized.length > 50) path else ""
    }

    fun base64ToFile(context: Context, base64: String, id: String = ""): String {
        if (base64.isBlank()) return ""
        val fileOnDisk = File(base64)
        if (fileOnDisk.exists() && fileOnDisk.isFile) {
            return fileOnDisk.absolutePath
        }
        try {
            val cleanBase64 = if (base64.contains(",")) base64.substringAfter(",") else base64
            val sanitized = cleanBase64.replace("\n", "").replace("\r", "").trim()
            if (sanitized.isBlank()) return ""
            val bytes = try {
                Base64.decode(sanitized, Base64.NO_WRAP)
            } catch (_: Exception) {
                Base64.decode(sanitized, Base64.DEFAULT)
            }
            if (bytes.isEmpty()) return ""
            val fileName = if (id.isNotEmpty()) "cloud_setoran_$id.jpg" else "cloud_setoran_${sanitized.hashCode()}.jpg"
            val f = File(context.filesDir, fileName)
            if (!f.exists() || f.length() == 0L || f.length() != bytes.size.toLong()) {
                f.writeBytes(bytes)
            }
            return if (f.exists() && f.length() > 0L) f.absolutePath else ""
        } catch (e: Exception) {
            Log.e(TAG, "Gagal decode Base64 foto setoran", e)
        }
        return ""
    }

    /** Memuat data secara real-time dari Cloud Firestore; sinkron otomatis antar perangkat. */
    fun listen(onData: (List<Setoran>) -> Unit, onError: (String) -> Unit): Registration {
        val u = uid
        if (u.isEmpty()) {
            onData(emptyList())
            return Registration {}
        }
        val listener = firestore.collection("users").document(u).collection("setoran")
            .orderBy("tanggal", Query.Direction.DESCENDING)
            .addSnapshotListener { snapshot, e ->
                if (e != null) {
                    Log.e(TAG, "Gagal mendengar data setoran dari Firestore", e)
                    onError(msg(R.string.err_load_failed))
                    return@addSnapshotListener
                }
                val list = snapshot?.documents?.mapNotNull { doc ->
                    try {
                        val rawFoto = doc.getString("foto") ?: ""
                        val docId = doc.getString("id") ?: doc.id
                        val localFoto = if (rawFoto.isNotEmpty()) base64ToFile(ctx, rawFoto, docId) else ""
                        Setoran(
                            id = docId,
                            namaPenyetor = doc.getString("namaPenyetor") ?: "",
                            idJenis = doc.getString("idJenis") ?: "Plastik",
                            berat = doc.getDouble("berat") ?: 0.0,
                            beratDetail = doc.getString("beratDetail") ?: "",
                            tanggal = doc.getLong("tanggal") ?: System.currentTimeMillis(),
                            status = doc.getString("status") ?: "Diterima",
                            catatan = doc.getString("catatan") ?: "",
                            alamat = doc.getString("alamat") ?: "",
                            foto = localFoto
                        )
                    } catch (_: Exception) {
                        null
                    }
                } ?: emptyList()
                onData(list)
            }
        return Registration { listener.remove() }
    }

    /** Simpan (Create / Update) data setoran ke Cloud Firestore. */
    fun save(s: Setoran, cb: (String?) -> Unit) {
        val u = uid
        if (u.isEmpty()) return cb(msg(R.string.err_session_expired))
        val id = s.id.ifEmpty { UUID.randomUUID().toString() }
        val fotoBase64 = if (s.foto.isNotEmpty()) fileToBase64(s.foto) else ""
        val map = mapOf(
            "id" to id,
            "uid" to u,
            "namaPenyetor" to s.namaPenyetor,
            "idJenis" to s.idJenis,
            "berat" to s.berat,
            "beratDetail" to s.beratDetail,
            "tanggal" to s.tanggal,
            "status" to s.status,
            "catatan" to s.catatan,
            "alamat" to s.alamat,
            "foto" to fotoBase64
        )
        firestore.collection("users").document(u).collection("setoran").document(id)
            .set(map)
            .addOnCompleteListener { task ->
                cb(if (task.isSuccessful) null else fail(R.string.err_save_failed, task.exception))
            }
    }

    /** Hapus data setoran dari Cloud Firestore. */
    fun delete(id: String, cb: (String?) -> Unit) {
        val u = uid
        if (u.isEmpty()) return cb(msg(R.string.err_session_expired))
        firestore.collection("users").document(u).collection("setoran").document(id)
            .delete()
            .addOnCompleteListener { task ->
                cb(if (task.isSuccessful) null else fail(R.string.err_delete_failed, task.exception))
            }
    }

    private companion object {
        const val TAG = "SetoranRepo"
    }
}
