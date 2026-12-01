package com.sampahku.app.ui.profile

import android.Manifest
import android.app.DatePickerDialog
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Rect
import android.graphics.RectF
import android.net.Uri
import android.os.Bundle
import android.util.Patterns
import android.view.View
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.sampahku.app.R
import com.sampahku.app.data.repository.AuthRepository
import com.sampahku.app.databinding.ActivityEditProfilBinding
import com.sampahku.app.ui.auth.LoginActivity
import com.sampahku.app.utils.PermissionRequester
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.UUID

class EditProfilActivity : AppCompatActivity() {
    private lateinit var b: ActivityEditProfilBinding
    private val auth = AuthRepository()
    private var fotoPath = ""
    private var jenisKelamin = "Laki-laki"
    private var tanggalLahir = ""

    private val pickPhoto = registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        uri?.let { loadUri(it) }
    }

    private val takePhoto = registerForActivityResult(ActivityResultContracts.TakePicturePreview()) { bmp ->
        bmp?.let { setFotoFromBitmap(it) }
    }

    private val camPerm = PermissionRequester(this, Manifest.permission.CAMERA, R.string.perm_camera_rationale, R.string.perm_camera_denied) { launchCamera() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        b = ActivityEditProfilBinding.inflate(layoutInflater)
        setContentView(b.root)

        val p = auth.getProfile()
        fotoPath = p.foto
        jenisKelamin = p.jenisKelamin.ifBlank { "Laki-laki" }
        tanggalLahir = p.tanggalLahir

        if (savedInstanceState == null) {
            b.etNama.setText(p.nama)
            b.etEmail.setText(p.email)
            b.etEmail.isEnabled = false // email = identitas akun Firebase, tidak diubah di sini
            b.etHp.setText(p.hp)
        } else {
            fotoPath = savedInstanceState.getString("fotoPath", fotoPath) ?: fotoPath
            jenisKelamin = savedInstanceState.getString("jenisKelamin", jenisKelamin) ?: jenisKelamin
            tanggalLahir = savedInstanceState.getString("tanggalLahir", tanggalLahir) ?: tanggalLahir
        }

        b.tvJenisKelamin.text = jenisKelamin
        b.tvTanggalLahir.text = tanggalLahir.ifEmpty { getString(R.string.hint_tanggal_lahir) }
        renderAvatar(p.nama)

        b.btnBack.setOnClickListener { finish() }
        b.btnAvatar.setOnClickListener { showPhotoDialog() }
        b.tvEditFoto.setOnClickListener { showPhotoDialog() }
        b.rowJenisKelamin.setOnClickListener { dialogJenisKelamin() }
        b.rowTanggalLahir.setOnClickListener { dialogTanggalLahir() }
        b.btnSimpan.setOnClickListener { simpan() }
        b.btnHapusAkun.setOnClickListener { dialogHapusAkun() }
    }

    private fun showPhotoDialog() {
        val dlg = BottomSheetDialog(this)
        val view = layoutInflater.inflate(R.layout.sheet_edit_foto, null)
        dlg.setContentView(view)

        val btnKamera = view.findViewById<View>(R.id.btnKamera)
        val btnGaleri = view.findViewById<View>(R.id.btnGaleri)
        val layoutHapus = view.findViewById<View>(R.id.layoutHapusFoto)
        val btnHapus = view.findViewById<View>(R.id.btnHapusFoto)

        val hasPhoto = fotoPath.isNotEmpty() && File(fotoPath).exists()
        layoutHapus.visibility = if (hasPhoto) View.VISIBLE else View.GONE

        btnKamera.setOnClickListener {
            dlg.dismiss()
            camPerm.run()
        }

        btnGaleri.setOnClickListener {
            dlg.dismiss()
            openGallery()
        }

        btnHapus.setOnClickListener {
            dlg.dismiss()
            if (fotoPath.isNotEmpty()) {
                val f = File(fotoPath)
                if (f.exists()) f.delete()
            }
            fotoPath = ""
            auth.setFoto("")
            renderAvatar(b.etNama.text.toString())
            Toast.makeText(this, getString(R.string.toast_foto_dihapus), Toast.LENGTH_SHORT).show()
        }

        dlg.show()
    }

    private fun getCircularBitmap(bitmap: Bitmap): Bitmap {
        val size = minOf(bitmap.width, bitmap.height)
        val output = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val rect = RectF(0f, 0f, size.toFloat(), size.toFloat())

        canvas.drawARGB(0, 0, 0, 0)
        canvas.drawRoundRect(rect, size / 2f, size / 2f, paint)

        paint.xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_IN)
        val left = (bitmap.width - size) / 2f
        val top = (bitmap.height - size) / 2f
        val srcRect = Rect(left.toInt(), top.toInt(), (left + size).toInt(), (top + size).toInt())
        val dstRect = Rect(0, 0, size, size)
        canvas.drawBitmap(bitmap, srcRect, dstRect, paint)

        return output
    }

    private fun renderAvatar(nama: String) {
        b.tvInitial.text = nama.take(1).uppercase()
        val bmp = if (fotoPath.isNotEmpty() && File(fotoPath).exists()) BitmapFactory.decodeFile(fotoPath) else null
        val circleBmp = bmp?.let { getCircularBitmap(it) }
        if (circleBmp != null) {
            b.imgAvatar.setImageBitmap(circleBmp)
            b.tvInitial.visibility = View.GONE
        } else {
            b.imgAvatar.setImageBitmap(null)
            b.tvInitial.visibility = View.VISIBLE
        }
    }

    private fun setFotoFromBitmap(bmp: Bitmap) {
        try {
            val f = File(filesDir, "avatar_${UUID.randomUUID()}.jpg")
            f.outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 85, it) }
            fotoPath = f.absolutePath
            renderAvatar(b.etNama.text.toString())
        } catch (_: Exception) {
            Toast.makeText(this, getString(R.string.err_foto_ambil), Toast.LENGTH_LONG).show()
        }
    }

    private fun launchCamera() {
        try {
            takePhoto.launch(null)
        } catch (e: Exception) {
            Toast.makeText(this, getString(R.string.toast_kamera_unavailable), Toast.LENGTH_LONG).show()
        }
    }

    private fun openGallery() {
        try {
            pickPhoto.launch("image/*")
        } catch (e: Exception) {
            Toast.makeText(this, getString(R.string.err_gallery_unavailable), Toast.LENGTH_LONG).show()
        }
    }

    private fun loadUri(uri: Uri) {
        try {
            val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, o) }
            var s = 1; while (o.outWidth / s > 1280) s *= 2
            val bmp = contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = s }) }
            if (bmp != null) {
                val f = File(filesDir, "avatar_${UUID.randomUUID()}.jpg")
                f.outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 85, it) }
                fotoPath = f.absolutePath
                renderAvatar(b.etNama.text.toString())
            }
        } catch (_: Exception) {
            Toast.makeText(this, getString(R.string.err_gambar_buka), Toast.LENGTH_LONG).show()
        }
    }

    private fun dialogJenisKelamin() {
        val options = arrayOf(getString(R.string.laki_laki), "Perempuan")
        val selectedIndex = if (jenisKelamin == "Perempuan") 1 else 0
        AlertDialog.Builder(this)
            .setTitle(getString(R.string.dlg_pilih_jk))
            .setSingleChoiceItems(options, selectedIndex) { dialog, which ->
                jenisKelamin = options[which]
                b.tvJenisKelamin.text = jenisKelamin
                dialog.dismiss()
            }
            .setNegativeButton(getString(R.string.btn_batal), null)
            .show()
    }

    private fun dialogTanggalLahir() {
        val cal = Calendar.getInstance()
        if (tanggalLahir.isNotEmpty()) {
            try {
                val fmt = SimpleDateFormat("dd/MM/yyyy", Locale("id", "ID"))
                fmt.parse(tanggalLahir)?.let { cal.time = it }
            } catch (_: Exception) {}
        }
        val dpd = DatePickerDialog(
            this,
            { _, y, m, d ->
                val c = Calendar.getInstance().apply { set(y, m, d) }
                val fmt = SimpleDateFormat("dd/MM/yyyy", Locale("id", "ID"))
                tanggalLahir = fmt.format(c.time)
                b.tvTanggalLahir.text = tanggalLahir
            },
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH),
            cal.get(Calendar.DAY_OF_MONTH)
        )
        dpd.datePicker.maxDate = System.currentTimeMillis()
        dpd.show()
    }

    private fun dialogHapusAkun() {
        AlertDialog.Builder(this)
            .setTitle(getString(R.string.dlg_hapus_akun_title))
            .setMessage(getString(R.string.dlg_hapus_akun_msg))
            .setPositiveButton(getString(R.string.btn_hapus_akun)) { _, _ ->
                auth.deleteAccount { err ->
                    if (err == null) {
                        Toast.makeText(this, getString(R.string.toast_akun_dihapus), Toast.LENGTH_LONG).show()
                        val intent = Intent(this, LoginActivity::class.java).apply {
                            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
                        }
                        startActivity(intent)
                        finishAffinity()
                    } else {
                        Toast.makeText(this, err, Toast.LENGTH_LONG).show()
                    }
                }
            }
            .setNegativeButton(getString(R.string.btn_batal), null)
            .show()
    }

    private fun simpan() {
        val nama = b.etNama.text.toString().trim()
        val email = b.etEmail.text.toString().trim()
        val hp = b.etHp.text.toString().trim()

        if (nama.isEmpty()) { b.etNama.error = getString(R.string.err_nama_required); b.etNama.requestFocus(); return }
        if (nama.length < 2 || nama.length > 50) {
            b.etNama.error = getString(if (nama.length < 2) R.string.err_nama_min else R.string.err_nama_max)
            b.etNama.requestFocus()
            return
        }
        if (!Patterns.EMAIL_ADDRESS.matcher(email).matches()) { b.etEmail.error = getString(R.string.err_email_invalid); b.etEmail.requestFocus(); return }
        if (hp.isNotEmpty() && !hp.matches(Regex("^\\+?[0-9]{9,15}$"))) { b.etHp.error = getString(R.string.err_hp_invalid); b.etHp.requestFocus(); return }

        auth.setFoto(fotoPath)

        auth.updateProfile(nama, email, hp, auth.getProfile().alamat, jenisKelamin, tanggalLahir) { err ->
            if (err == null) {
                Toast.makeText(this, getString(R.string.toast_profil_updated), Toast.LENGTH_SHORT).show()
                finish()
            } else {
                Toast.makeText(this, err, Toast.LENGTH_LONG).show()
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString("fotoPath", fotoPath)
        outState.putString("jenisKelamin", jenisKelamin)
        outState.putString("tanggalLahir", tanggalLahir)
    }
}
