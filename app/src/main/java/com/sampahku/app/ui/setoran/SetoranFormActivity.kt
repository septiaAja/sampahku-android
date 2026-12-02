package com.sampahku.app.ui.setoran

import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.MapEventsOverlay
import org.osmdroid.views.overlay.CopyrightOverlay
import org.osmdroid.util.GeoPoint
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.events.MapEventsReceiver
import androidx.core.content.ContextCompat
import android.view.MotionEvent
import com.google.android.gms.tasks.CancellationTokenSource
import com.google.android.gms.location.Priority
import com.google.android.gms.location.LocationServices
import android.location.Geocoder
import android.annotation.SuppressLint
import com.sampahku.app.utils.PermissionRequester
import android.Manifest
import android.app.DatePickerDialog
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.CheckBox
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.card.MaterialCardView
import com.sampahku.app.R
import com.sampahku.app.data.model.Setoran
import com.sampahku.app.data.repository.SetoranRepository
import com.sampahku.app.databinding.ActivitySetoranFormBinding
import java.io.File
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.UUID

class SetoranFormActivity : AppCompatActivity() {
    private lateinit var b: ActivitySetoranFormBinding
    private val repo = SetoranRepository()
    private val jenis = listOf(
        "Plastik" to R.drawable.img_sampah_plastik,
        "Kertas" to R.drawable.img_sampah_kertas,
        "Kardus" to R.drawable.ic_jenis_kardus,
        "Logam" to R.drawable.img_sampah_logam,
        "Kaca" to R.drawable.img_sampah_kaca,
        "Sampah Rumah Tangga" to R.drawable.img_sampah_rumah_tangga
    )
    private val fmt = SimpleDateFormat("d MMM yyyy", Locale("id", "ID"))
    private val numFmt = DecimalFormat("0.##", DecimalFormatSymbols(Locale("id", "ID")))
    private val selected = LinkedHashSet<String>()
    private val chipViews = HashMap<String, View>()
    private val weightValues = HashMap<String, String>()
    private val weightEditTexts = HashMap<String, EditText>()
    private var tvTotalSummary: TextView? = null

    private var tanggal = System.currentTimeMillis()
    private var id = ""
    private var foto = ""
    private var fotoAsli = ""
    private var existingStatus = "Diterima"

    private val takePhoto = registerForActivityResult(ActivityResultContracts.TakePicturePreview()) { bmp -> bmp?.let { setFoto(it) } }
    private val pickPhoto = registerForActivityResult(ActivityResultContracts.GetContent()) { uri -> uri?.let { loadUri(it) } }
    private val camPerm = PermissionRequester(this, Manifest.permission.CAMERA, R.string.perm_camera_rationale, R.string.perm_camera_denied) { launchCamera() }
    private val locPerm = PermissionRequester(this, Manifest.permission.ACCESS_FINE_LOCATION, R.string.perm_location_rationale, R.string.perm_location_denied) { fetchCurrentLocation() }
    private var mapMarker: Marker? = null
    private var alamatTerverifikasi = "" // teks alamat yang sudah diverifikasi / berasal dari lokasi saat ini

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        b = ActivitySetoranFormBinding.inflate(layoutInflater)
        setContentView(b.root)

        id = intent.getStringExtra("id") ?: ""
        fotoAsli = intent.getStringExtra("foto") ?: ""
        existingStatus = intent.getStringExtra("status") ?: "Diterima"

        if (savedInstanceState == null) {
            foto = fotoAsli
            if (id.isNotEmpty()) {
                b.etNama.setText(intent.getStringExtra("nama"))
                val alamatAwal = intent.getStringExtra("alamat") ?: ""
                b.etAlamat.setText(alamatAwal)
                alamatTerverifikasi = alamatAwal // alamat lama tidak diperiksa ulang bila tidak diubah
                b.etCatatan.setText(intent.getStringExtra("catatan") ?: "")
                selected.addAll((intent.getStringExtra("jenis") ?: "").split(",").map { it.trim() }.filter { it.isNotEmpty() })
                tanggal = intent.getLongExtra("tgl", tanggal)

                val bDetail = intent.getStringExtra("beratDetail") ?: ""
                parseBeratDetail(bDetail, intent.getDoubleExtra("berat", 0.0))
            }
        } else {
            selected.addAll(savedInstanceState.getStringArrayList("jenis") ?: emptyList())
            tanggal = savedInstanceState.getLong("tgl", tanggal)
            foto = savedInstanceState.getString("foto") ?: ""
            existingStatus = savedInstanceState.getString("status", "Diterima")
            savedInstanceState.getBundle("weightValues")?.let { bundle ->
                for (k in bundle.keySet()) {
                    bundle.getString(k)?.let { weightValues[k] = it }
                }
            }
        }

        buildChips()

        if (id.isNotEmpty()) {
            b.tvJudul.text = getString(R.string.title_detail_setoran)
            b.btnHapus.visibility = View.VISIBLE
        }

        refreshJenis()
        refreshFoto()
        b.tvTanggal.text = fmt.format(Date(tanggal))

        b.btnBack.setOnClickListener { finish() }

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
        b.btnAmbil.setOnClickListener {
            camPerm.run()
        }
        b.btnGaleri.setOnClickListener { openGallery() }
        b.tvHapusFoto.setOnClickListener { hapusFoto() }
        b.cardJenis.setOnClickListener { dialogJenis() }
        b.cardTanggal.setOnClickListener {
            val c = Calendar.getInstance().apply { timeInMillis = tanggal }
            DatePickerDialog(this, { _, y, m, d ->
                tanggal = Calendar.getInstance().apply { set(y, m, d, 12, 0, 0) }.timeInMillis
                b.tvTanggal.text = fmt.format(Date(tanggal))
            }, c.get(Calendar.YEAR), c.get(Calendar.MONTH), c.get(Calendar.DAY_OF_MONTH)).show()
        }
        b.btnSimpan.setOnClickListener { simpan() }
        b.btnHapus.setOnClickListener {
            AlertDialog.Builder(this).setTitle(getString(R.string.dlg_hapus_setoran_q_title)).setMessage(getString(R.string.dlg_hapus_setoran_q_msg))
                .setPositiveButton(getString(R.string.btn_hapus)) { _, _ ->
                    repo.delete(id) { err ->
                        if (err == null) {
                            if (fotoAsli.isNotEmpty()) File(fotoAsli).delete()
                            val namaPenyetor = b.etNama.text.toString().ifBlank { getString(R.string.default_penyetor) }
                            com.sampahku.app.data.repository.NotifRepository().add(
                                com.sampahku.app.data.model.NotifItem(
                                    id = UUID.randomUUID().toString(),
                                    title = "Setoran Dihapus",
                                    message = "Data setoran dari $namaPenyetor berhasil dihapus.",
                                    timestamp = System.currentTimeMillis()
                                )
                            )
                            Toast.makeText(this, getString(R.string.toast_setoran_dihapus), Toast.LENGTH_SHORT).show()
                            finish()
                        } else Toast.makeText(this, err, Toast.LENGTH_LONG).show()
                    }
                }.setNegativeButton(getString(R.string.btn_batal), null).show()
        }
    }

    private fun parseBeratDetail(bDetail: String, totalBerat: Double) {
        if (bDetail.isNotBlank()) {
            val parts = bDetail.split(",")
            for (p in parts) {
                val kv = p.split(":")
                if (kv.size == 2) {
                    val k = kv[0].trim()
                    val v = kv[1].replace("kg", "").replace("Kg", "").trim()
                    weightValues[k] = v
                }
            }
        } else if (totalBerat > 0 && selected.isNotEmpty()) {
            if (selected.size == 1) {
                weightValues[selected.first()] = numFmt.format(totalBerat)
            } else {
                val perType = totalBerat / selected.size
                selected.forEach { weightValues[it] = numFmt.format(perType) }
            }
        }
    }

    private fun buildChips() {
        b.jenisRow.removeAllViews()
        chipViews.clear()
        val d = resources.displayMetrics.density
        val presetNames = jenis.map { it.first }.toSet()

        // 1. Preset chips
        jenis.forEach { (name, iconRes) ->
            val card = createChipCard(name, name.replace("Sampah Rumah Tangga", "Rumah Tangga"), iconRes, d)
            chipViews[name] = card
            b.jenisRow.addView(card)
        }

        // 2. Custom chips for selected custom types
        val customTypes = selected.filter { it !in presetNames }
        customTypes.forEach { name ->
            val card = createChipCard(name, name, R.drawable.ic_recycle_green, d)
            chipViews[name] = card
            b.jenisRow.addView(card)
        }

        // 3. "+ Lainnya" chip button at the end
        val addCard = MaterialCardView(this).apply {
            radius = 20 * d
            cardElevation = 2 * d
            strokeWidth = (2 * d).toInt()
            strokeColor = Color.parseColor("#16A36A")
            setCardBackgroundColor(Color.parseColor("#F4FBF7"))
            layoutParams = LinearLayout.LayoutParams((108 * d).toInt(), (114 * d).toInt()).apply { marginEnd = (10 * d).toInt() }
            setOnClickListener { showAddCustomJenisDialog() }
        }
        val addContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding((8 * d).toInt(), (8 * d).toInt(), (8 * d).toInt(), (8 * d).toInt())
        }
        val addImg = ImageView(this).apply {
            setImageResource(R.drawable.ic_add)
            scaleType = ImageView.ScaleType.FIT_CENTER
            layoutParams = LinearLayout.LayoutParams((44 * d).toInt(), (44 * d).toInt()).apply {
                bottomMargin = (8 * d).toInt()
            }
        }
        val addTxt = TextView(this).apply {
            text = "+ Lainnya"
            gravity = Gravity.CENTER
            textSize = 12f
            setTextColor(Color.parseColor("#16A36A"))
            setTypeface(typeface, android.graphics.Typeface.BOLD)
        }
        addContainer.addView(addImg)
        addContainer.addView(addTxt)
        addCard.addView(addContainer)
        b.jenisRow.addView(addCard)
    }

    private fun createChipCard(fullName: String, displayTitle: String, iconRes: Int, d: Float): MaterialCardView {
        val card = MaterialCardView(this).apply {
            radius = 20 * d
            cardElevation = 2 * d
            strokeWidth = (2 * d).toInt()
            layoutParams = LinearLayout.LayoutParams((108 * d).toInt(), (114 * d).toInt()).apply { marginEnd = (10 * d).toInt() }
            setOnClickListener {
                if (!selected.add(fullName)) selected.remove(fullName)
                refreshJenis()
            }
        }

        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding((8 * d).toInt(), (8 * d).toInt(), (8 * d).toInt(), (8 * d).toInt())
        }

        val img = ImageView(this).apply {
            setImageResource(iconRes)
            scaleType = ImageView.ScaleType.FIT_CENTER
            layoutParams = LinearLayout.LayoutParams((56 * d).toInt(), (56 * d).toInt()).apply {
                bottomMargin = (4 * d).toInt()
            }
        }

        val txt = TextView(this).apply {
            text = displayTitle
            gravity = Gravity.CENTER
            textSize = 11f
            setTextColor(0xFF1F2933.toInt())
            setTypeface(typeface, android.graphics.Typeface.BOLD)
        }

        container.addView(img)
        container.addView(txt)
        card.addView(container)
        return card
    }

    private fun refreshJenis() {
        chipViews.forEach { (n, v) ->
            val card = v as MaterialCardView
            if (n in selected) {
                card.setCardBackgroundColor(Color.parseColor("#DDF3E5"))
                card.strokeColor = Color.parseColor("#16A36A")
            } else {
                card.setCardBackgroundColor(Color.WHITE)
                card.strokeColor = Color.parseColor("#E3E9EE")
            }
        }
        b.tvJenis.text = if (selected.isEmpty()) getString(R.string.pilih_jenis_sampah) else selected.joinToString(", ")
        b.tvJenis.setTextColor(if (selected.isEmpty()) 0xFF9AA5B1.toInt() else 0xFF1F2933.toInt())

        buildWeightInputs()
    }

    private fun buildWeightInputs() {
        b.layoutBeratContainer.removeAllViews()
        weightEditTexts.clear()

        val d = resources.displayMetrics.density

        if (selected.isEmpty()) {
            val emptyCard = MaterialCardView(this).apply {
                radius = 18 * d
                cardElevation = 1 * d
                setCardBackgroundColor(Color.WHITE)
                strokeWidth = 0
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    topMargin = (12 * d).toInt()
                }
            }
            val tvEmpty = TextView(this).apply {
                text = getString(R.string.msg_pilih_jenis_dulu)
                setTextColor(Color.parseColor("#7B8794"))
                textSize = 13f
                setPadding((16 * d).toInt(), (16 * d).toInt(), (16 * d).toInt(), (16 * d).toInt())
            }
            emptyCard.addView(tvEmpty)
            b.layoutBeratContainer.addView(emptyCard)
            return
        }

        selected.forEach { name ->
            val iconRes = jenis.find { it.first == name }?.second ?: R.drawable.ic_recycle

            val card = MaterialCardView(this).apply {
                radius = 20 * d
                cardElevation = 1 * d
                setCardBackgroundColor(Color.WHITE)
                strokeWidth = 0
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    topMargin = (12 * d).toInt()
                }
            }

            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding((16 * d).toInt(), (14 * d).toInt(), (16 * d).toInt(), (14 * d).toInt())
            }

            val img = ImageView(this).apply {
                setImageResource(iconRes)
                layoutParams = LinearLayout.LayoutParams((36 * d).toInt(), (36 * d).toInt())
            }

            val col = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginStart = (14 * d).toInt()
                }
            }

            val tvLabel = TextView(this).apply {
                text = getString(R.string.fmt_berat_label, name)
                setTextColor(Color.parseColor("#1F2933"))
                textSize = 13f
                setTypeface(typeface, android.graphics.Typeface.BOLD)
            }

            val et = EditText(this).apply {
                hint = getString(R.string.hint_contoh_berat)
                inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
                textSize = 15f
                setTextColor(Color.parseColor("#1F2933"))
                setHintTextColor(Color.parseColor("#9AA5B1"))
                setBackgroundResource(0)
                setPadding(0, (4 * d).toInt(), 0, 0)
                setText(weightValues[name] ?: "")
                addTextChangedListener(object : TextWatcher {
                    override fun afterTextChanged(s: Editable?) {
                        weightValues[name] = s.toString().trim()
                        updateTotalWeightSummary()
                    }
                    override fun beforeTextChanged(s: CharSequence?, a: Int, c: Int, d: Int) {}
                    override fun onTextChanged(s: CharSequence?, a: Int, c: Int, d: Int) {}
                })
            }

            weightEditTexts[name] = et
            col.addView(tvLabel)
            col.addView(et)

            row.addView(img)
            row.addView(col)
            card.addView(row)

            b.layoutBeratContainer.addView(card)
        }

        // Summary Card
        val summaryCard = MaterialCardView(this).apply {
            radius = 18 * d
            cardElevation = 1 * d
            setCardBackgroundColor(Color.parseColor("#EAF7EF"))
            strokeWidth = 0
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = (12 * d).toInt()
            }
        }

        val tvSum = TextView(this).apply {
            textSize = 14f
            setTextColor(Color.parseColor("#14684A"))
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            setPadding((16 * d).toInt(), (14 * d).toInt(), (16 * d).toInt(), (14 * d).toInt())
        }

        tvTotalSummary = tvSum
        summaryCard.addView(tvSum)
        b.layoutBeratContainer.addView(summaryCard)

        updateTotalWeightSummary()
    }

    private fun updateTotalWeightSummary() {
        var total = 0.0
        selected.forEach { name ->
            val v = weightValues[name]?.replace(',', '.')?.toDoubleOrNull() ?: 0.0
            total += v
        }
        tvTotalSummary?.text = String.format(Locale.US, getString(R.string.fmt_total_berat), total)
    }

    private fun dialogJenis() {
        val d = resources.displayMetrics.density
        val presetNames = jenis.map { it.first }

        val rootLayout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding((20 * d).toInt(), (16 * d).toInt(), (20 * d).toInt(), (8 * d).toInt())
        }

        val scrollContainer = androidx.core.widget.NestedScrollView(this).apply {
            addView(rootLayout)
        }

        val checkBoxes = ArrayList<Pair<String, CheckBox>>()
        presetNames.forEach { name ->
            val cb = CheckBox(this).apply {
                text = name
                textSize = 15f
                setTextColor(Color.parseColor("#1F2933"))
                isChecked = name in selected
                setPadding((8 * d).toInt(), (8 * d).toInt(), (8 * d).toInt(), (8 * d).toInt())
            }
            checkBoxes.add(name to cb)
            rootLayout.addView(cb)
        }

        val divider = View(this).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, (1 * d).toInt()).apply {
                setMargins(0, (12 * d).toInt(), 0, (12 * d).toInt())
            }
            setBackgroundColor(Color.parseColor("#E4E7EB"))
        }
        rootLayout.addView(divider)

        val tvCustomLabel = TextView(this).apply {
            text = "Jenis Sampah Lainnya:"
            textSize = 14f
            setTextColor(Color.parseColor("#1F2933"))
            setTypeface(typeface, android.graphics.Typeface.BOLD)
        }
        rootLayout.addView(tvCustomLabel)

        val tvCustomHint = TextView(this).apply {
            text = "Ketik jenis sampah jika tidak ada pada pilihan di atas (pisahkan dengan koma bila lebih dari satu)."
            textSize = 12f
            setTextColor(Color.parseColor("#7B8794"))
            setPadding(0, (4 * d).toInt(), 0, (8 * d).toInt())
        }
        rootLayout.addView(tvCustomHint)

        val existingCustom = selected.filter { it !in presetNames }.joinToString(", ")
        val etCustom = EditText(this).apply {
            hint = "Contoh: Kayu, Karet, Elektronik"
            textSize = 14f
            setTextColor(Color.parseColor("#1F2933"))
            setHintTextColor(Color.parseColor("#9AA5B1"))
            setPadding((12 * d).toInt(), (10 * d).toInt(), (12 * d).toInt(), (10 * d).toInt())
            setBackgroundResource(R.drawable.bg_pill_gray)
            setText(existingCustom)
        }
        rootLayout.addView(etCustom)

        AlertDialog.Builder(this)
            .setTitle(getString(R.string.pilih_jenis_sampah))
            .setView(scrollContainer)
            .setPositiveButton(getString(R.string.btn_ok)) { _, _ ->
                val newSelected = LinkedHashSet<String>()
                checkBoxes.forEach { (name, cb) ->
                    if (cb.isChecked) newSelected.add(name)
                }

                val customText = etCustom.text.toString().trim()
                if (customText.isNotEmpty()) {
                    customText.split(",").map { it.trim() }.filter { it.isNotEmpty() }.forEach { customName ->
                        newSelected.add(customName)
                    }
                }

                selected.clear()
                selected.addAll(newSelected)
                buildChips()
                refreshJenis()
            }
            .setNegativeButton(getString(R.string.btn_batal), null)
            .show()
    }

    private fun showAddCustomJenisDialog() {
        val d = resources.displayMetrics.density
        val et = EditText(this).apply {
            hint = "Contoh: Kayu, Karet, Elektronik"
            textSize = 14f
            setTextColor(Color.parseColor("#1F2933"))
            setHintTextColor(Color.parseColor("#9AA5B1"))
            setPadding((16 * d).toInt(), (12 * d).toInt(), (16 * d).toInt(), (12 * d).toInt())
            setBackgroundResource(R.drawable.bg_pill_gray)
        }
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding((20 * d).toInt(), (12 * d).toInt(), (20 * d).toInt(), (8 * d).toInt())
            addView(et)
        }

        AlertDialog.Builder(this)
            .setTitle("Tambah Jenis Sampah Lainnya")
            .setMessage("Masukkan nama jenis sampah (pisahkan dengan koma jika lebih dari satu):")
            .setView(container)
            .setPositiveButton("Tambah") { _, _ ->
                val input = et.text.toString().trim()
                if (input.isNotEmpty()) {
                    val added = input.split(",").map { it.trim() }.filter { it.isNotEmpty() }
                    added.forEach { selected.add(it) }
                    buildChips()
                    refreshJenis()
                }
            }
            .setNegativeButton(getString(R.string.btn_batal), null)
            .show()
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
                setFoto(bmp)
            } else {
                Toast.makeText(this, getString(R.string.err_gambar_buka), Toast.LENGTH_LONG).show()
            }
        } catch (e: Exception) { Toast.makeText(this, getString(R.string.err_gambar_buka), Toast.LENGTH_LONG).show() }
    }

    private fun setFoto(bmp: Bitmap) {
        try {
            val f = File(filesDir, "foto_${UUID.randomUUID()}.jpg")
            f.outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 85, it) }
            if (foto.isNotEmpty() && foto != fotoAsli) File(foto).delete()
            foto = f.absolutePath; refreshFoto()
        } catch (e: Exception) {
            Toast.makeText(this, getString(R.string.err_foto_ambil), Toast.LENGTH_LONG).show()
        }
    }

    private fun hapusFoto() {
        if (foto.isNotEmpty() && foto != fotoAsli) File(foto).delete()
        foto = ""; refreshFoto()
    }

    private fun refreshFoto() {
        val photoPath = if (foto.isNotEmpty()) repo.base64ToFile(this, foto, id) else ""
        val bmp = if (photoPath.isNotEmpty()) com.sampahku.app.utils.ImageUtils.decodeSampledBitmapFromFile(photoPath, 600, 600) else null
        if (bmp != null) { b.imgFoto.setPadding(0, 0, 0, 0); b.imgFoto.setImageBitmap(bmp); b.tvHapusFoto.visibility = View.VISIBLE }
        else { val p = (26 * resources.displayMetrics.density).toInt(); b.imgFoto.setPadding(p, p, p, p)
            b.imgFoto.setImageResource(R.drawable.ic_camera_gray); b.tvHapusFoto.visibility = View.GONE }
    }

    private fun simpan() {
        val nama = b.etNama.text.toString().trim()
        val alamat = b.etAlamat.text.toString().trim()
        b.etNama.error = null
        b.etAlamat.error = null

        if (nama.isEmpty()) { b.etNama.error = getString(R.string.err_nama_required); b.etNama.requestFocus(); Toast.makeText(this, getString(R.string.warn_nama_penyetor), Toast.LENGTH_SHORT).show(); return }
        if (nama.length < 2 || nama.length > 50) {
            b.etNama.error = getString(if (nama.length < 2) R.string.err_nama_min else R.string.err_nama_max)
            b.etNama.requestFocus()
            return
        }
        if (selected.isEmpty()) { Toast.makeText(this, getString(R.string.warn_pilih_jenis), Toast.LENGTH_SHORT).show(); return }

        var totalBerat = 0.0
        val detailList = mutableListOf<String>()

        for (name in selected) {
            val valStr = weightValues[name]?.replace(',', '.')?.trim().orEmpty()
            val valDouble = valStr.toDoubleOrNull()
            val et = weightEditTexts[name]

            if (valDouble == null || !valDouble.isFinite() || valDouble <= 0) {
                et?.error = getString(R.string.err_berat_positif, name)
                et?.requestFocus()
                Toast.makeText(this, getString(R.string.warn_berat_invalid, name), Toast.LENGTH_SHORT).show()
                return
            }
            if (valDouble < MIN_BERAT) {
                et?.error = getString(R.string.err_berat_min, name)
                et?.requestFocus()
                return
            }
            if (valDouble > MAX_BERAT) {
                et?.error = getString(R.string.err_berat_max, name)
                et?.requestFocus()
                return
            }
            totalBerat += valDouble
            detailList.add("$name: $valDouble kg")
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

        val total = totalBerat
        verifikasiAlamat(alamat) { lanjutSimpan(nama, alamat, total, detailList) }
    }

    private fun lanjutSimpan(nama: String, alamat: String, totalBerat: Double, detailList: List<String>) {
        val beratDetail = detailList.joinToString(", ")

        b.btnSimpan.isEnabled = false
        val s = Setoran(id, nama, selected.joinToString(","), totalBerat, beratDetail, tanggal, existingStatus,
            b.etCatatan.text.toString().trim(), alamat, foto)

        repo.save(s) { err ->
            b.btnSimpan.isEnabled = true
            if (err == null) {
                if (fotoAsli.isNotEmpty() && fotoAsli != foto) File(fotoAsli).delete()
                val isEdit = id.isNotEmpty()
                val notifMsg = if (isEdit) {
                    "Setoran ${s.idJenis} (${String.format(Locale.US, "%.1f", s.berat)} Kg) dari ${s.namaPenyetor} berhasil diperbarui."
                } else {
                    "Setoran ${s.idJenis} (${String.format(Locale.US, "%.1f", s.berat)} Kg) dari ${s.namaPenyetor} berhasil ditambahkan."
                }
                com.sampahku.app.data.repository.NotifRepository().add(
                    com.sampahku.app.data.model.NotifItem(
                        id = UUID.randomUUID().toString(),
                        title = if (isEdit) "Setoran Diperbarui" else "Setoran Berhasil",
                        message = notifMsg,
                        timestamp = System.currentTimeMillis()
                    )
                )
                Toast.makeText(this, getString(R.string.toast_setoran_saved), Toast.LENGTH_SHORT).show()
                finish()
            } else Toast.makeText(this, err, Toast.LENGTH_LONG).show()
        }
    }



    // ---------- Alamat: lokasi saat ini, verifikasi alamat Google, lihat di Google Maps ----------
    private fun setAlamatStatus(text: String?) {
        b.tvAlamatStatus.text = text.orEmpty()
        b.tvAlamatStatus.visibility = if (text.isNullOrEmpty()) View.GONE else View.VISIBLE
    }

    @SuppressLint("MissingPermission") // dipanggil hanya setelah izin lokasi diberikan (PermissionRequester)
    private fun fetchCurrentLocation() {
        setAlamatStatus(getString(R.string.status_lokasi_cari))
        b.btnLokasiSaatIni.isEnabled = false
        try {
            LocationServices.getFusedLocationProviderClient(this)
                .getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, CancellationTokenSource().token)
                .addOnSuccessListener { loc ->
                    if (loc == null) onLocationFailed(R.string.err_lokasi_tidak_tersedia)
                    else {
                        showOnMap(loc.latitude, loc.longitude) // peta langsung pindah ke lokasimu
                        reverseGeocode(loc.latitude, loc.longitude) // alamat otomatis tertulis di kolom atas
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

    /** Koordinat -> alamat teks lewat layanan alamat Google bawaan perangkat (di thread latar). */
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
                    alamatTerverifikasi = text // diset sebelum setText agar TextWatcher tidak menghapus status
                    b.etAlamat.setText(text)
                    b.etAlamat.setSelection(text.length)
                    b.etAlamat.error = null
                    setAlamatStatus(getString(R.string.status_alamat_ok))
                }
            }
        }.start()
    }

    /** Geocoding alamat teks -> koordinat (thread latar). hasil: 1 = ditemukan, 0 = tidak ditemukan, -1 = tidak dapat diverifikasi. */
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

    /**
     * Cek alamat yang diketik ke layanan alamat Google sebelum disimpan.
     * Ditemukan -> lanjut (peta pindah ke lokasinya); tidak ditemukan -> ditolak;
     * layanan/jaringan tidak tersedia -> tetap lanjut dengan peringatan.
     */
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

    // ---------- Peta OpenStreetMap di kartu alamat ----------
    @SuppressLint("ClickableViewAccessibility")
    private fun setupMap() {
        val map = b.mapAlamat
        map.setTileSource(TileSourceFactory.MAPNIK)
        map.setMultiTouchControls(true)
        map.minZoomLevel = 3.0
        map.controller.setZoom(4.5)
        map.controller.setCenter(GeoPoint(-2.5, 118.0)) // gambaran Indonesia sebelum lokasi dipilih
        map.overlays.add(CopyrightOverlay(this))
        map.overlays.add(MapEventsOverlay(object : MapEventsReceiver {
            override fun singleTapConfirmedHelper(p: GeoPoint): Boolean { pickOnMap(p); return true }
            override fun longPressHelper(p: GeoPoint): Boolean = false
        }))
        // Geser/zoom peta tidak ikut menggulir halaman form.
        map.setOnTouchListener { v, ev ->
            when (ev.action) {
                MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE -> v.parent.requestDisallowInterceptTouchEvent(true)
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> v.parent.requestDisallowInterceptTouchEvent(false)
            }
            false
        }
    }

    /** Pindahkan peta + penanda ke koordinat tertentu. */
    private fun showOnMap(lat: Double, lng: Double, zoom: Double = 17.0) {
        val map = b.mapAlamat
        val p = GeoPoint(lat, lng)
        val marker = mapMarker ?: Marker(map).apply {
            icon = ContextCompat.getDrawable(this@SetoranFormActivity, R.drawable.ic_map_marker)
            setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
            setOnMarkerClickListener { _, _ -> true } // tanpa jendela info
        }.also {
            mapMarker = it
            map.overlays.add(it)
        }
        marker.position = p
        map.controller.animateTo(p, zoom, 600L)
        map.invalidate()
    }

    /** Ketuk peta -> penanda pindah dan alamatnya otomatis tertulis di kolom alamat. */
    private fun pickOnMap(p: GeoPoint) {
        showOnMap(p.latitude, p.longitude, maxOf(b.mapAlamat.zoomLevelDouble, 16.0))
        setAlamatStatus(getString(R.string.status_lokasi_cari))
        reverseGeocode(p.latitude, p.longitude)
    }

    /** Tampilkan alamat yang sudah ada (mode edit / setelah rotasi) di peta. */
    private fun locateOnMap(alamat: String) {
        geocodeAsync(alamat) { hasil, lat, lng -> if (hasil == 1) showOnMap(lat, lng) }
    }

    /** Hapus awalan Plus Code (mis. "6XMQ+J9F, ") dari alamat hasil geocoder agar terbaca sebagai alamat biasa. */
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
            // URL Google Maps resmi (tanpa API key): membuka aplikasi Google Maps bila ada, atau browser.
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/maps/search/?api=1&query=" + Uri.encode(alamat))))
        } catch (e: Exception) {
            Toast.makeText(this, getString(R.string.err_maps_buka), Toast.LENGTH_SHORT).show()
        }
    }

    override fun onSaveInstanceState(o: Bundle) {
        super.onSaveInstanceState(o)
        o.putLong("tgl", tanggal)
        o.putStringArrayList("jenis", ArrayList(selected))
        o.putString("foto", foto)
        o.putString("status", existingStatus)
        val bundle = Bundle()
        weightValues.forEach { (k, v) -> bundle.putString(k, v) }
        o.putBundle("weightValues", bundle)
    }
}

/** Batas wajar berat per jenis sampah (kg). */
private const val MIN_BERAT = 0.01
private const val MAX_BERAT = 10_000.0
