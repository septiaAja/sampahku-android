package com.sampahku.app.data.repository

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import android.util.Log
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.FirebaseTooManyRequestsException
import com.google.firebase.auth.EmailAuthProvider
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.FirebaseAuthRecentLoginRequiredException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.FirebaseAuthWeakPasswordException
import com.google.firebase.auth.UserProfileChangeRequest
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import com.sampahku.app.R
import com.sampahku.app.SampahkuApp
import com.sampahku.app.data.model.Profile
import com.sampahku.app.utils.SecureStore
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File

/**
 * Autentikasi memakai Firebase Authentication (email + password).
 * - Sesi disimpan otomatis oleh Firebase, jadi pengguna tidak perlu login ulang.
 * - Data profil tambahan (hp, alamat, foto, jenis kelamin) disinkronkan dengan Cloud Firestore.
 */
class AuthRepository {
    private val auth: FirebaseAuth get() = FirebaseAuth.getInstance()
    private val sp get() = SampahkuApp.instance.getSharedPreferences("sampahku_profile", Context.MODE_PRIVATE)

    private fun msg(id: Int) = SampahkuApp.instance.getString(id)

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
                Log.e("AuthRepo", "Gagal konversi file ke Base64", e)
            }
        }
        val sanitized = (if (path.contains(",")) path.substringAfter(",") else path).replace("\n", "").replace("\r", "").trim()
        return if (sanitized.length > 50) path else ""
    }

    fun base64ToFile(context: Context, base64: String): String {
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
            val f = File(context.filesDir, "cloud_avatar_${sanitized.hashCode()}.jpg")
            if (!f.exists() || f.length() == 0L || f.length() != bytes.size.toLong()) {
                f.writeBytes(bytes)
            }
            return if (f.exists() && f.length() > 0L) f.absolutePath else ""
        } catch (e: Exception) {
            Log.e("AuthRepo", "Gagal decode Base64 avatar", e)
        }
        return ""
    }

    // ---------- profil lokal & cloud per akun ----------
    private fun readProfile(uid: String): JSONObject = try {
        JSONObject(sp.getString("profile_$uid", "{}") ?: "{}")
    } catch (e: Exception) {
        JSONObject()
    }

    private fun writeProfile(uid: String, p: JSONObject) {
        sp.edit().putString("profile_$uid", p.toString()).apply()
    }

    private fun editProfile(block: (JSONObject) -> Unit) {
        val uid = currentUid() ?: return
        val p = readProfile(uid)
        block(p)
        writeProfile(uid, p)
    }

    /** Ambil profil terbaru dari Cloud Firestore dan sinkronkan ke cache lokal. */
    fun fetchProfileFromCloud(onReady: (Profile) -> Unit = {}) {
        val user = auth.currentUser ?: return onReady(Profile())
        FirebaseFirestore.getInstance().collection("users").document(user.uid)
            .get()
            .addOnSuccessListener { doc ->
                if (doc != null && doc.exists()) {
                    val p = readProfile(user.uid)
                    doc.getString("nama")?.let { p.put("nama", it) }
                    doc.getString("hp")?.let { p.put("hp", it) }
                    doc.getString("alamat")?.let { p.put("alamat", it) }
                    doc.getString("jenisKelamin")?.let { p.put("jenisKelamin", it) }
                    doc.getString("tanggalLahir")?.let { p.put("tanggalLahir", it) }
                    val cloudFoto = doc.getString("foto")
                    if (!cloudFoto.isNullOrBlank()) {
                        val localPath = base64ToFile(SampahkuApp.instance, cloudFoto)
                        if (localPath.isNotEmpty()) {
                            p.put("foto", localPath)
                        }
                    }
                    writeProfile(user.uid, p)
                }
                onReady(getProfile())
            }
            .addOnFailureListener {
                onReady(getProfile())
            }
    }

    // ---------- kredensial terenkripsi (untuk reset sandi tanpa email; hanya di perangkat ini) ----------
    private val credSp get() = SampahkuApp.instance.getSharedPreferences("sampahku_cred", Context.MODE_PRIVATE)

    private fun saveCred(email: String, password: String) {
        val enc = SecureStore.encrypt(password) ?: return
        credSp.edit().putString("cred_" + email.trim().lowercase(), enc).apply()
    }

    private fun loadCred(email: String): String? =
        credSp.getString("cred_" + email.trim().lowercase(), null)?.let { SecureStore.decrypt(it) }

    /** Ubah exception Firebase menjadi pesan Indonesia yang jelas untuk pengguna. */
    private fun errorMessage(e: Exception?, credentialMsg: Int = R.string.err_login_failed): String = msg(
        when (e) {
            is FirebaseNetworkException -> R.string.err_no_internet
            is FirebaseTooManyRequestsException -> R.string.err_too_many_requests
            is FirebaseAuthUserCollisionException -> R.string.err_email_exists
            is FirebaseAuthWeakPasswordException -> R.string.err_password_weak
            is FirebaseAuthRecentLoginRequiredException -> R.string.err_session_expired
            is FirebaseAuthInvalidUserException ->
                if (e.errorCode == "ERROR_USER_DISABLED") R.string.err_account_disabled else credentialMsg
            is FirebaseAuthInvalidCredentialsException ->
                if (e.errorCode == "ERROR_INVALID_EMAIL") R.string.err_email_invalid else credentialMsg
            else -> R.string.err_auth_generic
        }
    )

    // ---------- autentikasi ----------
    fun login(email: String, password: String, cb: (String?) -> Unit) {
        try {
            auth.signInWithEmailAndPassword(email.trim(), password).addOnCompleteListener { t ->
                if (t.isSuccessful) {
                    saveCred(email, password)
                    fetchProfileFromCloud {
                        cb(null)
                    }
                } else {
                    cb(errorMessage(t.exception))
                }
            }
        } catch (e: Exception) {
            cb(msg(R.string.err_auth_generic))
        }
    }

    /** Daftar akun baru. Setelah berhasil, pengguna diarahkan login (sesi daftar ditutup). */
    fun register(
        nama: String,
        email: String,
        password: String,
        hp: String = "",
        jenisKelamin: String = "Laki-laki",
        tanggalLahir: String = "",
        cb: (String?) -> Unit
    ) {
        try {
            auth.createUserWithEmailAndPassword(email.trim(), password).addOnCompleteListener { t ->
                val user = if (t.isSuccessful) t.result?.user else null
                if (user == null) {
                    cb(errorMessage(t.exception))
                    return@addOnCompleteListener
                }
                val p = readProfile(user.uid)
                    .put("nama", nama)
                    .put("hp", hp)
                    .put("jenisKelamin", jenisKelamin)
                    .put("tanggalLahir", tanggalLahir)
                    .put("alamat", "")
                    .put("foto", "")
                writeProfile(user.uid, p)
                saveCred(email, password)

                // Simpan ke Firestore
                val map = mapOf(
                    "nama" to nama,
                    "email" to email,
                    "hp" to hp,
                    "jenisKelamin" to jenisKelamin,
                    "tanggalLahir" to tanggalLahir,
                    "alamat" to "",
                    "foto" to ""
                )
                FirebaseFirestore.getInstance().collection("users").document(user.uid)
                    .set(map)

                val req = UserProfileChangeRequest.Builder().setDisplayName(nama).build()
                user.updateProfile(req).addOnCompleteListener {
                    auth.signOut()
                    cb(null)
                }
            }
        } catch (e: Exception) {
            cb(msg(R.string.err_auth_generic))
        }
    }

    /** Kirim email berisi tautan reset kata sandi (dikelola Firebase). */
    fun resetPassword(email: String, cb: (String?) -> Unit) {
        try {
            auth.sendPasswordResetEmail(email.trim()).addOnCompleteListener { t ->
                cb(if (t.isSuccessful) null else errorMessage(t.exception, R.string.err_email_not_found))
            }
        } catch (e: Exception) {
            cb(msg(R.string.err_auth_generic))
        }
    }

    /**
     * Reset sandi TANPA email (untuk keperluan tugas/demo). Hanya berhasil di perangkat yang pernah
     * dipakai login/daftar dengan akun tersebut, karena kata sandi lama dibaca dari penyimpanan
     * terenkripsi di perangkat. Kelemahan: siapa pun yang memegang perangkat bisa mereset akun itu.
     */
    fun resetPasswordLocal(email: String, newPassword: String, cb: (String?) -> Unit) {
        val e = email.trim()
        val old = loadCred(e) ?: return cb(msg(R.string.err_reset_device_only))
        try {
            auth.signInWithEmailAndPassword(e, old).addOnCompleteListener { t ->
                val user = if (t.isSuccessful) t.result?.user else null
                if (user == null) {
                    cb(errorMessage(t.exception, R.string.err_reset_device_only))
                    return@addOnCompleteListener
                }
                user.updatePassword(newPassword).addOnCompleteListener { u ->
                    if (u.isSuccessful) saveCred(e, newPassword)
                    auth.signOut()
                    cb(if (u.isSuccessful) null else errorMessage(u.exception))
                }
            }
        } catch (x: Exception) {
            cb(msg(R.string.err_auth_generic))
        }
    }

    /** Ganti kata sandi: verifikasi ulang dengan password lama, lalu perbarui. */
    fun changePassword(lama: String, baru: String, cb: (String?) -> Unit) {
        val user = auth.currentUser
        val email = user?.email
        if (user == null || email == null) return cb(msg(R.string.err_session_expired))
        try {
            user.reauthenticate(EmailAuthProvider.getCredential(email, lama)).addOnCompleteListener { r ->
                if (!r.isSuccessful) {
                    cb(errorMessage(r.exception, R.string.err_old_password_wrong))
                    return@addOnCompleteListener
                }
                user.updatePassword(baru).addOnCompleteListener { u ->
                    if (u.isSuccessful) saveCred(email, baru)
                    cb(if (u.isSuccessful) null else errorMessage(u.exception))
                }
            }
        } catch (e: Exception) {
            cb(msg(R.string.err_auth_generic))
        }
    }

    /** Hapus akun secara permanen dari Firebase Authentication beserta data profil lokal dan setoran. */
    fun deleteAccount(cb: (String?) -> Unit) {
        val user = auth.currentUser
        if (user == null) {
            cb(msg(R.string.err_session_expired))
            return
        }
        val uid = user.uid
        val email = user.email.orEmpty()

        user.delete().addOnCompleteListener { t ->
            if (t.isSuccessful) {
                try {
                    sp.edit().remove("profile_$uid").apply()
                    credSp.edit().remove("cred_" + email.trim().lowercase()).apply()
                    FirebaseFirestore.getInstance().collection("users").document(uid).delete()
                } catch (_: Exception) {}
                auth.signOut()
                cb(null)
            } else {
                cb(errorMessage(t.exception))
            }
        }
    }

    // ---------- sesi ----------
    fun currentUid(): String? = auth.currentUser?.uid
    fun isLoggedIn() = auth.currentUser != null
    fun logout() { auth.signOut() }
    fun getEmail(): String = auth.currentUser?.email.orEmpty()
    fun getNama(cb: (String) -> Unit) = cb(getProfile().nama.ifEmpty { "-" })

    // ---------- profil ----------
    fun getProfile(): Profile {
        val user = auth.currentUser ?: return Profile()
        val p = readProfile(user.uid)
        return Profile(
            p.optString("nama").ifEmpty { user.displayName.orEmpty() },
            user.email.orEmpty(),
            p.optString("hp"),
            p.optString("alamat"),
            p.optString("foto"),
            p.optString("jenisKelamin", "Laki-laki"),
            p.optString("tanggalLahir")
        )
    }

    /** Email adalah identitas akun Firebase sehingga tidak diubah di sini (parameter dipertahankan untuk kompatibilitas). */
    fun updateProfile(
        nama: String,
        email: String,
        hp: String,
        alamat: String = "",
        jenisKelamin: String = "Laki-laki",
        tanggalLahir: String = "",
        fotoPath: String = "",
        cb: (String?) -> Unit
    ) {
        val uid = currentUid() ?: return cb(msg(R.string.err_session_expired))
        val fotoBase64 = if (fotoPath.isNotEmpty()) fileToBase64(fotoPath) else ""
        val localAvatarPath = if (fotoPath.isNotEmpty() && File(fotoPath).exists()) {
            fotoPath
        } else if (fotoBase64.isNotEmpty()) {
            base64ToFile(SampahkuApp.instance, fotoBase64)
        } else {
            ""
        }

        editProfile {
            it.put("nama", nama)
                .put("hp", hp)
                .put("alamat", alamat)
                .put("jenisKelamin", jenisKelamin)
                .put("tanggalLahir", tanggalLahir)
                .put("foto", localAvatarPath)
        }

        val map = mutableMapOf<String, Any>(
            "nama" to nama,
            "email" to email,
            "hp" to hp,
            "alamat" to alamat,
            "jenisKelamin" to jenisKelamin,
            "tanggalLahir" to tanggalLahir,
            "foto" to fotoBase64
        )

        FirebaseFirestore.getInstance().collection("users").document(uid)
            .set(map, SetOptions.merge())
            .addOnCompleteListener { task ->
                cb(if (task.isSuccessful) null else errorMessage(task.exception))
            }
    }

    fun setAlamat(alamat: String) {
        editProfile { it.put("alamat", alamat) }
        val uid = currentUid() ?: return
        FirebaseFirestore.getInstance().collection("users").document(uid)
            .set(mapOf("alamat" to alamat), SetOptions.merge())
    }

    fun setFoto(path: String) {
        val fotoBase64 = if (path.isNotEmpty()) fileToBase64(path) else ""
        val localPath = if (fotoBase64.isNotEmpty()) base64ToFile(SampahkuApp.instance, fotoBase64) else path
        editProfile { it.put("foto", localPath) }
        val uid = currentUid() ?: return
        FirebaseFirestore.getInstance().collection("users").document(uid)
            .set(mapOf("foto" to fotoBase64), SetOptions.merge())
    }
}
