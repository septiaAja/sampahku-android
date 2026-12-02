package com.sampahku.app.ui.setoran

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.os.Bundle
import android.os.Environment
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.FileProvider
import com.sampahku.app.R
import com.sampahku.app.data.repository.AuthRepository
import com.sampahku.app.data.repository.SetoranRepository
import com.sampahku.app.databinding.ActivitySetoranDetailBinding
import java.io.File
import java.io.FileOutputStream
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class SetoranDetailActivity : AppCompatActivity() {
    private lateinit var b: ActivitySetoranDetailBinding
    private val repo = SetoranRepository()
    private val auth = AuthRepository()
    private val loc = Locale("id", "ID")
    private val dateFormatter = SimpleDateFormat("EEEE, dd MMMM yyyy", loc)
    private val timeFormatter = SimpleDateFormat("HH:mm", loc)
    private val numFormat = DecimalFormat("0.##", DecimalFormatSymbols(loc))

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        b = ActivitySetoranDetailBinding.inflate(layoutInflater)
        setContentView(b.root)

        setSupportActionBar(b.toolbar)
        b.toolbar.setNavigationOnClickListener { finish() }

        val id = intent.getStringExtra("id") ?: ""
        val nama = intent.getStringExtra("nama") ?: "-"
        val jenis = intent.getStringExtra("jenis") ?: "-"
        val berat = intent.getDoubleExtra("berat", 0.0)
        val beratDetail = intent.getStringExtra("beratDetail") ?: ""
        val tgl = intent.getLongExtra("tgl", System.currentTimeMillis())
        val status = intent.getStringExtra("status") ?: "Diterima"
        val alamat = intent.getStringExtra("alamat") ?: "-"
        val catatan = intent.getStringExtra("catatan") ?: ""
        val foto = intent.getStringExtra("foto") ?: ""

        b.tvTotalBerat.text = getString(R.string.fmt_berat_kg, numFormat.format(berat))
        b.tvNamaPenyetorHeader.text = nama
        b.tvNamaPenyetor.text = nama
        b.tvTanggal.text = getString(R.string.fmt_tanggal_pukul, dateFormatter.format(Date(tgl)), timeFormatter.format(Date(tgl)))
        b.tvAlamat.text = if (alamat.isNotBlank()) alamat else getString(R.string.empty_alamat)
        b.tvPetugas.text = auth.getProfile().nama.ifBlank { getString(R.string.label_petugas) }
        b.tvCatatan.text = if (catatan.isNotBlank()) catatan else getString(R.string.empty_catatan)



        val photoPath = if (foto.isNotEmpty()) repo.base64ToFile(this, foto, id) else ""

        val bmp = if (photoPath.isNotEmpty()) com.sampahku.app.utils.ImageUtils.decodeSampledBitmapFromFile(photoPath, 800, 800) else null
        if (bmp != null) {
            b.cardFoto.visibility = View.VISIBLE
            b.imgBukti.setImageBitmap(bmp)
        } else {
            b.cardFoto.visibility = View.GONE
        }

        populateRincian(jenis, berat, beratDetail)

        b.btnUnduh.setOnClickListener {
            generatePdf(
                nama,
                jenis,
                berat,
                beratDetail,
                tgl,
                status,
                alamat,
                catatan,
                auth.getProfile().nama.ifBlank { getString(R.string.label_petugas) },
                foto
            )
        }

        b.btnEdit.setOnClickListener {
            startActivity(
                Intent(this, SetoranFormActivity::class.java)
                    .putExtra("id", id)
                    .putExtra("nama", nama)
                    .putExtra("jenis", jenis)
                    .putExtra("berat", berat)
                    .putExtra("beratDetail", beratDetail)
                    .putExtra("tgl", tgl)
                    .putExtra("status", status)
                    .putExtra("catatan", catatan)
                    .putExtra("alamat", alamat)
                    .putExtra("foto", foto)
            )
            finish()
        }

        b.btnDelete.setOnClickListener {
            AlertDialog.Builder(this)
                .setTitle(getString(R.string.hapus_setoran))
                .setMessage(getString(R.string.fmt_hapus_setoran_msg, nama))
                .setPositiveButton(getString(R.string.btn_hapus)) { _, _ ->
                    repo.delete(id) { err ->
                        if (err == null) {
                            com.sampahku.app.data.repository.NotifRepository().add(
                                com.sampahku.app.data.model.NotifItem(
                                    id = java.util.UUID.randomUUID().toString(),
                                    title = "Setoran Dihapus",
                                    message = "Setoran $jenis dari $nama berhasil dihapus.",
                                    timestamp = System.currentTimeMillis()
                                )
                            )
                            Toast.makeText(this, getString(R.string.toast_setoran_dihapus), Toast.LENGTH_SHORT).show()
                            finish()
                        } else {
                            Toast.makeText(this, err, Toast.LENGTH_LONG).show()
                        }
                    }
                }
                .setNegativeButton(getString(R.string.btn_batal), null)
                .show()
        }
    }

    private fun populateRincian(idJenis: String, totalBerat: Double, beratDetail: String) {
        val jenisList = idJenis.split(",").map { it.trim() }.filter { it.isNotEmpty() }
        b.containerRincian.removeAllViews()

        if (jenisList.isEmpty()) {
            val tv = TextView(this).apply {
                text = getString(R.string.empty_rincian)
                setTextColor(Color.parseColor("#6B7785"))
                textSize = 14f
            }
            b.containerRincian.addView(tv)
            return
        }

        for ((index, jenis) in jenisList.withIndex()) {
            val regex = Regex("$jenis\\s*:\\s*([0-9.,]+)", RegexOption.IGNORE_CASE)
            val match = regex.find(beratDetail)
            val itemWeight = match?.groupValues?.get(1)?.replace(',', '.')?.toDoubleOrNull() ?: if (jenisList.isNotEmpty()) totalBerat / jenisList.size else 0.0
            val percentage = if (totalBerat > 0) ((itemWeight / totalBerat) * 100).toInt() else (100 / jenisList.size)

            val rowView = layoutInflater.inflate(R.layout.item_rincian_sampah, b.containerRincian, false)
            val tvJenis = rowView.findViewById<TextView>(R.id.tvJenisSampah)
            val tvDetail = rowView.findViewById<TextView>(R.id.tvDetailSampah)

            tvJenis.text = jenis
            tvDetail.text = getString(R.string.fmt_rincian_detail, numFormat.format(itemWeight), percentage.toString())

            b.containerRincian.addView(rowView)

            if (index < jenisList.size - 1) {
                val divider = View(this).apply {
                    layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 1).apply {
                        setMargins(0, 12, 0, 12)
                    }
                    setBackgroundColor(Color.parseColor("#F0F0F0"))
                }
                b.containerRincian.addView(divider)
            }
        }
    }

    private fun generatePdf(
        nama: String,
        jenis: String,
        berat: Double,
        beratDetail: String,
        tgl: Long,
        status: String,
        alamat: String,
        catatan: String,
        petugas: String,
        foto: String
    ) {
        try {
            val pdfDoc = PdfDocument()
            val pageInfo = PdfDocument.PageInfo.Builder(595, 842, 1).create()
            val page = pdfDoc.startPage(pageInfo)
            val canvas = page.canvas

            val pTitle = Paint().apply {
                color = Color.parseColor("#16A36A")
                textSize = 20f
                isFakeBoldText = true
                isAntiAlias = true
            }
            val pSubtitle = Paint().apply {
                color = Color.parseColor("#6B7785")
                textSize = 12f
                isAntiAlias = true
            }
            val pSection = Paint().apply {
                color = Color.parseColor("#14212B")
                textSize = 14f
                isFakeBoldText = true
                isAntiAlias = true
            }
            val pLabel = Paint().apply {
                color = Color.parseColor("#6B7785")
                textSize = 11f
                isAntiAlias = true
            }
            val pValue = Paint().apply {
                color = Color.parseColor("#14212B")
                textSize = 12f
                isFakeBoldText = true
                isAntiAlias = true
            }
            val pText = Paint().apply {
                color = Color.BLACK
                textSize = 12f
                isAntiAlias = true
            }
            val pLine = Paint().apply {
                color = Color.parseColor("#E0E0E0")
                strokeWidth = 1f
            }

            var y = 45f

            // Header Title
            canvas.drawText("SAMPAHKU", 40f, y, pTitle)
            y += 18f
            canvas.drawText("Bukti Setoran Sampah - Bank Sampah", 40f, y, pSubtitle)
            y += 15f
            canvas.drawLine(40f, y, 555f, y, pLine)
            y += 25f

            // Informasi Setoran
            canvas.drawText("INFORMASI SETORAN", 40f, y, pSection)
            y += 22f

            fun drawField(label: String, value: String) {
                canvas.drawText(label, 40f, y, pLabel)
                canvas.drawText(value, 200f, y, pValue)
                y += 20f
            }

            drawField("Nama Penyetor", nama)
            drawField("Waktu & Tanggal", getString(R.string.fmt_tanggal_pukul, dateFormatter.format(Date(tgl)), timeFormatter.format(Date(tgl))))
            drawField("Alamat Penyetor", if (alamat.isNotBlank()) alamat else "-")
            drawField("Petugas", petugas)
            drawField("Catatan", if (catatan.isNotBlank()) catatan else "-")
            drawField("Status Setoran", status)

            y += 10f
            canvas.drawLine(40f, y, 555f, y, pLine)
            y += 25f

            // Rincian Sampah
            canvas.drawText("RINCIAN SETORAN SAMPAH", 40f, y, pSection)
            y += 22f

            drawField("Total Berat", getString(R.string.fmt_berat_kg, numFormat.format(berat)))
            y += 5f

            val jenisList = jenis.split(",").map { it.trim() }.filter { it.isNotEmpty() }
            for (j in jenisList) {
                val regex = Regex("$j\\s*:\\s*([0-9.,]+)", RegexOption.IGNORE_CASE)
                val match = regex.find(beratDetail)
                val itemWeight = match?.groupValues?.get(1)?.replace(',', '.')?.toDoubleOrNull() ?: if (jenisList.isNotEmpty()) berat / jenisList.size else 0.0
                val percentage = if (berat > 0) ((itemWeight / berat) * 100).toInt() else (100 / jenisList.size)

                canvas.drawText("• $j", 50f, y, pValue)
                canvas.drawText("${numFormat.format(itemWeight)} kg ($percentage%)", 200f, y, pText)
                y += 20f
            }

            // Gambar Bukti Setoran jika ada
            val pdfPhotoPath = if (foto.isNotEmpty()) repo.base64ToFile(this, foto) else ""
            if (pdfPhotoPath.isNotEmpty() && File(pdfPhotoPath).exists()) {
                y += 15f
                canvas.drawLine(40f, y, 555f, y, pLine)
                y += 25f
                canvas.drawText("FOTO BUKTI SETORAN", 40f, y, pSection)
                y += 15f

                val bmpOriginal = BitmapFactory.decodeFile(pdfPhotoPath)
                if (bmpOriginal != null) {
                    val maxWidth = 250f
                    val maxHeight = 180f
                    val scale = Math.min(maxWidth / bmpOriginal.width, maxHeight / bmpOriginal.height)
                    val scaledW = (bmpOriginal.width * scale).toInt()
                    val scaledH = (bmpOriginal.height * scale).toInt()
                    val scaledBmp = Bitmap.createScaledBitmap(bmpOriginal, scaledW, scaledH, true)

                    canvas.drawBitmap(scaledBmp, 40f, y, null)
                    y += scaledH + 20f
                }
            }

            // Footer
            y = Math.max(y + 30f, 780f)
            canvas.drawLine(40f, y, 555f, y, pLine)
            y += 18f
            canvas.drawText("Terima kasih telah berkontribusi menjaga kelestarian lingkungan!", 40f, y, pSubtitle)

            pdfDoc.finishPage(page)

            val dir = getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: filesDir
            val safeName = nama.replace(Regex("[^a-zA-Z0-9]"), "_")
            val fileName = "Bukti_Setoran_${safeName}_${System.currentTimeMillis()}.pdf"
            val pdfFile = File(dir, fileName)

            pdfDoc.writeTo(FileOutputStream(pdfFile))
            pdfDoc.close()

            Toast.makeText(this, getString(R.string.fmt_pdf_downloaded, pdfFile.name), Toast.LENGTH_LONG).show()

            openPdfFile(pdfFile)
        } catch (e: Exception) {
            e.printStackTrace()
            Toast.makeText(this, getString(R.string.err_pdf_download, e.message ?: ""), Toast.LENGTH_LONG).show()
        }
    }

    private fun openPdfFile(file: File) {
        try {
            val uri = FileProvider.getUriForFile(this, "$packageName.provider", file)
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/pdf")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            startActivity(Intent.createChooser(intent, getString(R.string.chooser_pdf)))
        } catch (_: Exception) {
            Toast.makeText(this, getString(R.string.toast_pdf_path, file.absolutePath), Toast.LENGTH_LONG).show()
        }
    }
}
