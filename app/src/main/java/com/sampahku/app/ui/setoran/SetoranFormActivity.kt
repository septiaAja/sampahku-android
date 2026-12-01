package com.sampahku.app.ui.setoran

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

        jenis.forEach { (name, iconRes) ->
            val card = MaterialCardView(this).apply {
                radius = 20 * d
                cardElevation = 2 * d
                strokeWidth = (2 * d).toInt()
                layoutParams = LinearLayout.LayoutParams((108 * d).toInt(), (114 * d).toInt()).apply { marginEnd = (10 * d).toInt() }
                setOnClickListener {
                    if (!selected.add(name)) selected.remove(name)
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
                text = name.replace("Sampah Rumah Tangga", "Rumah Tangga")
                gravity = Gravity.CENTER
                textSize = 11f
                setTextColor(0xFF1F2933.toInt())
                setTypeface(typeface, android.graphics.Typeface.BOLD)
            }

            container.addView(img)
            container.addView(txt)
            card.addView(container)

            chipViews[name] = card
            b.jenisRow.addView(card)
        }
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
        val names = jenis.map { it.first }.toTypedArray()
        val checked = BooleanArray(names.size) { names[it] in selected }
        AlertDialog.Builder(this).setTitle(getString(R.string.pilih_jenis_sampah))
            .setMultiChoiceItems(names, checked) { _, i, on -> checked[i] = on }
            .setPositiveButton(getString(R.string.btn_ok)) { _, _ ->
                selected.clear()
                names.forEachIndexed { i, n -> if (checked[i]) selected.add(n) }
                refreshJenis()
            }
            .setNegativeButton(getString(R.string.btn_batal), null).show()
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
            if (bmp != null) setFoto(bmp)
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
        val bmp = if (foto.isNotEmpty() && File(foto).exists()) BitmapFactory.decodeFile(foto) else null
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
