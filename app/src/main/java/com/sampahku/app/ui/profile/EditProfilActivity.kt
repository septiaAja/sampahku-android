package com.sampahku.app.ui.profile

import android.Manifest
import android.annotation.SuppressLint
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
import android.location.Geocoder
import android.net.Uri
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.util.Patterns
import android.view.MotionEvent
import android.view.View
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.sampahku.app.R
import com.sampahku.app.data.repository.AuthRepository
import com.sampahku.app.databinding.ActivityEditProfilBinding
import com.sampahku.app.ui.auth.LoginActivity
import com.sampahku.app.utils.PermissionRequester
import org.osmdroid.events.MapEventsReceiver
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.overlay.CopyrightOverlay
import org.osmdroid.views.overlay.MapEventsOverlay
import org.osmdroid.views.overlay.Marker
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
    private val locPerm = PermissionRequester(this, Manifest.permission.ACCESS_FINE_LOCATION, R.string.perm_location_rationale, R.string.perm_location_denied) { fetchCurrentLocation() }
    private var mapMarker: Marker? = null
    private var alamatTerverifikasi = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        b = ActivityEditProfilBinding.inflate(layoutInflater)
        setContentView(b.root)

        val p = auth.getProfile()
        fotoPath = p.foto
        jenisKelamin = p.jenisKelamin.ifBlank { "Laki-laki" }
        tanggalLahir = p.tanggalLahir
        val alamatAwal = p.alamat

        if (savedInstanceState == null) {
            b.etNama.setText(p.nama)
            b.etEmail.setText(p.email)
            b.etEmail.isEnabled = false // email = identitas akun Firebase, tidak diubah di sini
            b.etHp.setText(p.hp)
            b.etAlamat.setText(alamatAwal)
            alamatTerverifikasi = alamatAwal
        } else {
            fotoPath = savedInstanceState.getString("fotoPath", fotoPath) ?: fotoPath
            jenisKelamin = savedInstanceState.getString("jenisKelamin", jenisKelamin) ?: jenisKelamin
            tanggalLahir = savedInstanceState.getString("tanggalLahir", tanggalLahir) ?: tanggalLahir
            alamatTerverifikasi = savedInstanceState.getString("alamatTerverifikasi", alamatTerverifikasi) ?: alamatTerverifikasi
        }

        b.tvJenisKelamin.text = jenisKelamin
        b.tvTanggalLahir.text = tanggalLahir.ifEmpty { getString(R.string.hint_tanggal_lahir) }
        renderAvatar(p.nama)

        b.btnBack.setOnClickListener { finish() }
        b.btnAvatar.setOnClickListener { showPhotoDialog() }
        b.tvEditFoto.setOnClickListener { showPhotoDialog() }
        b.rowJenisKelamin.setOnClickListener { dialogJenisKelamin() }
        b.rowTanggalLahir.setOnClickListener { dialogTanggalLahir() }

        // Alamat: lokasi saat ini, lihat di Google Maps, dan reset status saat teks diubah
        b.btnLokasiSaatIni.setOnClickListener { locPerm.run() }
        b.btnLihatPeta.setOnClickListener { bukaGoogleMaps() }
        b.etAlamat.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                if (s?.toString()?.trim() != alamatTerverifikasi) setAlamatStatus(null)
            }
        })

        setupMap()
        b.etAlamat.post { // setelah teks alamat dipulihkan (edit / rotasi)
            val a = b.etAlamat.text.toString().trim()
            if (a.length >= 5) locateOnMap(a)
        }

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
        val bmp = if (fotoPath.isNotEmpty()) com.sampahku.app.utils.ImageUtils.decodeSampledBitmapFromFile(fotoPath, 400, 400) else null
        val circleBmp = bmp?.let { com.sampahku.app.utils.ImageUtils.getCircularBitmap(it) }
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
            val bmp = com.sampahku.app.utils.ImageUtils.decodeSampledBitmapFromUri(this, uri, 800, 800)
            if (bmp != null) {
                val f = File(filesDir, "avatar_${UUID.randomUUID()}.jpg")
                f.outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 85, it) }
                fotoPath = f.absolutePath
                renderAvatar(b.etNama.text.toString())
            } else {
                Toast.makeText(this, getString(R.string.err_gambar_buka), Toast.LENGTH_LONG).show()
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

    // ---------- Alamat: lokasi saat ini, verifikasi alamat Google, lihat di Google Maps ----------
    private fun setAlamatStatus(text: String?) {
        b.tvAlamatStatus.text = text.orEmpty()
        b.tvAlamatStatus.visibility = if (text.isNullOrEmpty()) View.GONE else View.VISIBLE
    }

    @SuppressLint("MissingPermission")
    private fun fetchCurrentLocation() {
        setAlamatStatus(getString(R.string.status_lokasi_cari))
        b.btnLokasiSaatIni.isEnabled = false
        try {
            LocationServices.getFusedLocationProviderClient(this)
                .getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, CancellationTokenSource().token)
                .addOnSuccessListener { loc ->
                    if (loc == null) onLocationFailed(R.string.err_lokasi_tidak_tersedia)
                    else {
                        showOnMap(loc.latitude, loc.longitude)
                        reverseGeocode(loc.latitude, loc.longitude)
                    }
                }
                .addOnFailureListener { onLocationFailed(R.string.err_lokasi_tidak_tersedia) }
        } catch (e: SecurityException) {
            onLocationFailed(R.string.perm_location_denied)
        } catch (e: Exception) {
            onLocationFailed(R.string.err_lokasi_tidak_tersedia)
        }
    }

    private fun onLocationFailed(msgRes: Int) {
        b.btnLokasiSaatIni.isEnabled = true
        setAlamatStatus(null)
        Toast.makeText(this, getString(msgRes), Toast.LENGTH_LONG).show()
    }

    @Suppress("DEPRECATION")
    private fun reverseGeocode(lat: Double, lng: Double) {
        Thread {
            val text: String? = try {
                if (!Geocoder.isPresent()) null
                else Geocoder(this, Locale("id", "ID")).getFromLocation(lat, lng, 1)?.firstOrNull()?.getAddressLine(0)?.let { bersihkanAlamat(it) }
            } catch (e: Exception) {
                null
            }
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                b.btnLokasiSaatIni.isEnabled = true
                if (text.isNullOrBlank()) {
                    setAlamatStatus(null)
                    Toast.makeText(this, getString(R.string.err_alamat_dari_lokasi_gagal), Toast.LENGTH_LONG).show()
                } else {
                    alamatTerverifikasi = text
                    b.etAlamat.setText(text)
                    b.etAlamat.setSelection(text.length)
                    b.etAlamat.error = null
                    setAlamatStatus(getString(R.string.status_alamat_ok))
                }
            }
        }.start()
    }

    @Suppress("DEPRECATION")
    private fun geocodeAsync(alamat: String, done: (hasil: Int, lat: Double, lng: Double) -> Unit) {
        Thread {
            var hasil = -1
            var lat = 0.0
            var lng = 0.0
            try {
                if (Geocoder.isPresent()) {
                    val a = Geocoder(this, Locale("id", "ID")).getFromLocationName(alamat, 1)?.firstOrNull()
                    if (a != null) { hasil = 1; lat = a.latitude; lng = a.longitude } else hasil = 0
                }
            } catch (e: Exception) {
                hasil = -1
            }
            runOnUiThread { if (!isFinishing && !isDestroyed) done(hasil, lat, lng) }
        }.start()
    }

    private fun verifikasiAlamat(alamat: String, lanjut: () -> Unit) {
        if (alamat == alamatTerverifikasi) { lanjut(); return }
        b.btnSimpan.isEnabled = false
        setAlamatStatus(getString(R.string.status_alamat_cek))
        geocodeAsync(alamat) { hasil, lat, lng ->
            b.btnSimpan.isEnabled = true
            when (hasil) {
                1 -> {
                    alamatTerverifikasi = alamat
                    setAlamatStatus(getString(R.string.status_alamat_ok))
                    showOnMap(lat, lng)
                    lanjut()
                }
                else -> {
                    alamatTerverifikasi = alamat
                    setAlamatStatus(null)
                    lanjut()
                }
            }
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun setupMap() {
        val map = b.mapAlamat
        map.setTileSource(TileSourceFactory.MAPNIK)
        map.setMultiTouchControls(true)
        map.minZoomLevel = 3.0
        map.controller.setZoom(4.5)
        map.controller.setCenter(GeoPoint(-2.5, 118.0))
        map.overlays.add(CopyrightOverlay(this))
        map.overlays.add(MapEventsOverlay(object : MapEventsReceiver {
            override fun singleTapConfirmedHelper(p: GeoPoint): Boolean { pickOnMap(p); return true }
            override fun longPressHelper(p: GeoPoint): Boolean = false
        }))
        map.setOnTouchListener { v, ev ->
            when (ev.action) {
                MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE -> v.parent.requestDisallowInterceptTouchEvent(true)
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> v.parent.requestDisallowInterceptTouchEvent(false)
            }
            false
        }
    }

    private fun showOnMap(lat: Double, lng: Double, zoom: Double = 17.0) {
        val map = b.mapAlamat
        val p = GeoPoint(lat, lng)
        val marker = mapMarker ?: Marker(map).apply {
            icon = ContextCompat.getDrawable(this@EditProfilActivity, R.drawable.ic_map_marker)
            setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
            setOnMarkerClickListener { _, _ -> true }
        }.also {
            mapMarker = it
            map.overlays.add(it)
        }
        marker.position = p
        map.controller.animateTo(p, zoom, 600L)
        map.invalidate()
    }

    private fun pickOnMap(p: GeoPoint) {
        showOnMap(p.latitude, p.longitude, maxOf(b.mapAlamat.zoomLevelDouble, 16.0))
        setAlamatStatus(getString(R.string.status_lokasi_cari))
        reverseGeocode(p.latitude, p.longitude)
    }

    private fun locateOnMap(alamat: String) {
        geocodeAsync(alamat) { hasil, lat, lng -> if (hasil == 1) showOnMap(lat, lng) }
    }

    private fun bersihkanAlamat(raw: String): String =
        raw.replace(Regex("^[23456789CFGHJMPQRVWX]{2,8}\\+[23456789CFGHJMPQRVWX]{2,3}[\\s,]*"), "").trim().ifEmpty { raw }

    override fun onResume() { super.onResume(); b.mapAlamat.onResume() }
    override fun onPause() { b.mapAlamat.onPause(); super.onPause() }
    override fun onDestroy() { b.mapAlamat.onDetach(); super.onDestroy() }

    private fun bukaGoogleMaps() {
        val alamat = b.etAlamat.text.toString().trim()
        if (alamat.isEmpty()) {
            Toast.makeText(this, getString(R.string.err_alamat_kosong_peta), Toast.LENGTH_SHORT).show()
            return
        }
        try {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/maps/search/?api=1&query=" + Uri.encode(alamat))))
        } catch (_: Exception) {
            Toast.makeText(this, getString(R.string.err_gallery_unavailable), Toast.LENGTH_SHORT).show()
        }
    }

    private fun simpan() {
        val nama = b.etNama.text.toString().trim()
        val email = b.etEmail.text.toString().trim()
        val hp = b.etHp.text.toString().trim()
        val alamat = b.etAlamat.text.toString().trim()

        if (nama.isEmpty()) { b.etNama.error = getString(R.string.err_nama_required); b.etNama.requestFocus(); return }
        if (nama.length < 2 || nama.length > 50) {
            b.etNama.error = getString(if (nama.length < 2) R.string.err_nama_min else R.string.err_nama_max)
            b.etNama.requestFocus()
            return
        }
        if (alamat.isEmpty()) {
            b.etAlamat.error = getString(R.string.err_alamat_required)
            b.etAlamat.requestFocus()
            Toast.makeText(this, getString(R.string.warn_alamat), Toast.LENGTH_LONG).show()
            return
        }
        if (alamat.length < 5) {
            b.etAlamat.error = getString(R.string.err_alamat_min)
            b.etAlamat.requestFocus()
            return
        }
        if (!Patterns.EMAIL_ADDRESS.matcher(email).matches()) { b.etEmail.error = getString(R.string.err_email_invalid); b.etEmail.requestFocus(); return }
        if (hp.isNotEmpty() && !hp.matches(Regex("^\\+?[0-9]{9,15}$"))) { b.etHp.error = getString(R.string.err_hp_invalid); b.etHp.requestFocus(); return }

        verifikasiAlamat(alamat) {
            auth.updateProfile(nama, email, hp, alamat, jenisKelamin, tanggalLahir, fotoPath) { err ->
                if (err == null) {
                    Toast.makeText(this, getString(R.string.toast_profil_updated), Toast.LENGTH_SHORT).show()
                    finish()
                } else {
                    Toast.makeText(this, err, Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString("fotoPath", fotoPath)
        outState.putString("jenisKelamin", jenisKelamin)
        outState.putString("tanggalLahir", tanggalLahir)
        outState.putString("alamatTerverifikasi", alamatTerverifikasi)
    }
}
