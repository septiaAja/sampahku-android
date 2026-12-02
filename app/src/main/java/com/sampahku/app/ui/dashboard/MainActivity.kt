package com.sampahku.app.ui.dashboard

import android.content.res.ColorStateList
import com.sampahku.app.utils.NetworkUtils
import com.sampahku.app.utils.PermissionRequester
import java.io.FileOutputStream
import androidx.core.content.FileProvider
import android.Manifest
import android.app.DatePickerDialog
import android.app.Dialog
import android.content.ContentValues
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Rect
import android.graphics.RectF
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.MediaStore
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.PopupMenu
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.button.MaterialButton
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup
import com.sampahku.app.R
import com.sampahku.app.data.model.NotifItem
import com.sampahku.app.data.model.Setoran
import com.sampahku.app.data.repository.AuthRepository
import com.sampahku.app.data.repository.NotifRepository
import com.sampahku.app.data.repository.Registration
import com.sampahku.app.data.repository.SetoranRepository
import com.sampahku.app.databinding.ActivityMainBinding
import com.sampahku.app.databinding.DialogNotifBinding
import com.sampahku.app.databinding.SheetFilterBinding
import com.sampahku.app.ui.auth.LoginActivity
import com.sampahku.app.ui.profile.ChangePasswordActivity
import com.sampahku.app.ui.profile.EditProfilActivity
import com.sampahku.app.ui.setoran.SetoranDetailActivity
import com.sampahku.app.ui.setoran.SetoranFormActivity
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.UUID

class MainActivity : AppCompatActivity() {
    private lateinit var b: ActivityMainBinding
    private val auth = AuthRepository()
    private val repo = SetoranRepository()
    private var data: List<Setoran> = emptyList()
    private var reg: Registration? = null
    private var loaded = false
    private val loc = Locale("id", "ID")
    private val colors = mapOf(
        "Plastik" to "#60A5FA",
        "Kertas" to "#16A36A",
        "Kardus" to "#A3D977",
        "Logam" to "#8B8FA8",
        "Kaca" to "#FDA43A",
        "Sampah Rumah Tangga" to "#F472B6"
    )

    private fun openDetail(s: Setoran) = startActivity(
        Intent(this, SetoranDetailActivity::class.java)
            .putExtra("id", s.id)
            .putExtra("nama", s.namaPenyetor)
            .putExtra("jenis", s.idJenis)
            .putExtra("berat", s.berat)
            .putExtra("beratDetail", s.beratDetail)
            .putExtra("tgl", s.tanggal)
            .putExtra("status", s.status)
            .putExtra("catatan", s.catatan)
            .putExtra("alamat", s.alamat)
            .putExtra("foto", s.foto)
    )

    private fun openEdit(s: Setoran) = startActivity(
        Intent(this, SetoranFormActivity::class.java)
            .putExtra("id", s.id)
            .putExtra("nama", s.namaPenyetor)
            .putExtra("jenis", s.idJenis)
            .putExtra("berat", s.berat)
            .putExtra("beratDetail", s.beratDetail)
            .putExtra("tgl", s.tanggal)
            .putExtra("status", s.status)
            .putExtra("catatan", s.catatan)
            .putExtra("alamat", s.alamat)
            .putExtra("foto", s.foto)
    )

    private fun deleteSetoran(s: Setoran) {
        AlertDialog.Builder(this)
            .setTitle(getString(R.string.hapus_setoran))
            .setMessage(getString(R.string.fmt_hapus_setoran_msg, s.namaPenyetor))
            .setPositiveButton(getString(R.string.btn_hapus)) { _, _ ->
                repo.delete(s.id) { err ->
                    if (err == null) {
                        NotifRepository().add(
                            NotifItem(
                                id = UUID.randomUUID().toString(),
                                title = "Setoran Dihapus",
                                message = "Setoran ${s.idJenis} (${String.format(Locale.US, "%.1f", s.berat)} Kg) dari ${s.namaPenyetor} telah dihapus.",
                                timestamp = System.currentTimeMillis()
                            )
                        )
                        Toast.makeText(this, getString(R.string.toast_setoran_deleted), Toast.LENGTH_SHORT).show()
                        updateNotifBadge()
                        loadData()
                    } else {
                        Toast.makeText(this, err, Toast.LENGTH_LONG).show()
                    }
                }
            }
            .setNegativeButton(getString(R.string.btn_batal), null)
            .show()
    }

    private val recentAdapter = SetoranAdapter({ openDetail(it) }, { openEdit(it) }, { deleteSetoran(it) }, isRecent = true)
    private val allAdapter = SetoranAdapter({ openDetail(it) }, { openEdit(it) }, { deleteSetoran(it) }, isRecent = false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        b = ActivityMainBinding.inflate(layoutInflater)
        setContentView(b.root)

        b.home.rvRecent.layoutManager = LinearLayoutManager(this)
        b.home.rvRecent.adapter = recentAdapter
        b.setoran.rvAll.layoutManager = LinearLayoutManager(this)
        b.setoran.rvAll.adapter = allAdapter
        setupSetoranPane(savedInstanceState)

        b.home.btnNotif.setOnClickListener { startActivity(Intent(this, com.sampahku.app.ui.notification.NotificationActivity::class.java)) }
        b.home.btnTambah.setOnClickListener { startActivity(Intent(this, SetoranFormActivity::class.java)) }
        b.home.btnSemua.setOnClickListener { b.nav.selectedItemId = R.id.nav_setoran }
        b.home.btnDetail.setOnClickListener { b.nav.selectedItemId = R.id.nav_laporan }
        b.home.imgAvatar.setOnClickListener { b.nav.selectedItemId = R.id.nav_profil }

        b.home.swipeHome.setOnRefreshListener {
            AuthRepository().fetchProfileFromCloud {
                bindProfile()
            }
            NotifRepository().syncFromCloud {
                updateNotifBadge()
            }
            loadData()
            b.home.swipeHome.isRefreshing = false
        }

        b.setoran.swipeSetoran.setOnRefreshListener {
            loadData()
            b.setoran.swipeSetoran.isRefreshing = false
        }

        b.setoran.btnRetry.setOnClickListener { loaded = false; loadData() }

        val pr = b.profil
        pr.rowEdit.setOnClickListener { startActivity(Intent(this, EditProfilActivity::class.java)) }
        pr.rowPass.setOnClickListener { startActivity(Intent(this, ChangePasswordActivity::class.java)) }
        pr.rowTentang.setOnClickListener { showTentangAplikasi() }
        pr.imgAvatar.setOnClickListener { showPhotoPreviewDialog() }
        pr.tvInitial.setOnClickListener { showPhotoPreviewDialog() }
        pr.btnLogout.setOnClickListener {
            AlertDialog.Builder(this)
                .setTitle(getString(R.string.btn_logout))
                .setMessage(getString(R.string.msg_logout))
                .setPositiveButton(getString(R.string.btn_logout)) { _, _ ->
                    auth.logout()
                    startActivity(Intent(this, LoginActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
                }
                .setNegativeButton(getString(R.string.btn_batal), null)
                .show()
        }
        pr.btnKeluar.setOnClickListener {
            AlertDialog.Builder(this)
                .setTitle(getString(R.string.btn_keluar))
                .setMessage(getString(R.string.msg_keluar))
                .setPositiveButton(getString(R.string.btn_keluar_short)) { _, _ -> finishAffinity() }
                .setNegativeButton(getString(R.string.btn_batal), null)
                .show()
        }

        b.nav.setOnItemSelectedListener { item ->
            b.home.root.visibility = vis(item.itemId == R.id.nav_home)
            b.setoran.root.visibility = vis(item.itemId == R.id.nav_setoran)
            b.laporan.root.visibility = vis(item.itemId == R.id.nav_laporan)
            b.profil.root.visibility = vis(item.itemId == R.id.nav_profil)
            true
        }
        if (savedInstanceState == null) b.nav.selectedItemId = R.id.nav_home
    }

    private fun vis(v: Boolean) = if (v) View.VISIBLE else View.GONE

    override fun onStart() {
        super.onStart()
        AuthRepository().fetchProfileFromCloud {
            bindProfile()
        }
        NotifRepository().syncFromCloud {
            updateNotifBadge()
        }
        loadData()
    }

    override fun onStop() {
        super.onStop()
        reg?.remove()
        reg = null
    }

    /** Muat data setoran dengan state loading (hanya saat belum pernah dimuat) dan error + coba lagi. */
    private fun loadData() {
        reg?.remove()
        if (!loaded) showLoading()
        reg = repo.listen({ list ->
            loaded = true
            hideStates()
            data = list
            render()
            b.home.swipeHome.isRefreshing = false
            b.setoran.swipeSetoran.isRefreshing = false
        }, { msg ->
            loaded = false
            showError(msg)
            b.home.swipeHome.isRefreshing = false
            b.setoran.swipeSetoran.isRefreshing = false
        })
    }

    private fun showLoading() {
        b.setoran.progressList.visibility = View.VISIBLE
        b.setoran.layoutError.visibility = View.GONE
        b.setoran.tvEmptyAll.visibility = View.GONE
        b.home.progressRecent.visibility = View.VISIBLE
        b.home.tvRecentEmpty.visibility = View.GONE
    }

    private fun hideStates() {
        b.setoran.progressList.visibility = View.GONE
        b.setoran.layoutError.visibility = View.GONE
        b.home.progressRecent.visibility = View.GONE
        b.home.tvRecentEmpty.text = getString(R.string.empty_setoran)
    }

    private fun showError(msg: String) {
        b.setoran.progressList.visibility = View.GONE
        b.home.progressRecent.visibility = View.GONE
        b.setoran.tvEmptyAll.visibility = View.GONE
        b.setoran.tvError.text = msg
        b.setoran.layoutError.visibility = View.VISIBLE
        b.home.tvRecentEmpty.text = msg
        b.home.tvRecentEmpty.visibility = View.VISIBLE
        recentAdapter.submit(emptyList())
        allAdapter.submit(emptyList())
    }

    private fun day0(offset: Int) = Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
        add(Calendar.DAY_OF_YEAR, offset)
    }.timeInMillis

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        val tabId = intent.getIntExtra("tab", -1)
        if (tabId != -1) {
            intent.removeExtra("tab")
            b.nav.selectedItemId = tabId
        }
    }

    private fun updateNotifBadge() {
        val count = NotifRepository().getUnreadCount()
        val h = b.home
        if (count > 0) {
            h.vNotifBadge.visibility = View.GONE
            h.tvNotifBadgeCount.visibility = View.VISIBLE
            h.tvNotifBadgeCount.text = if (count > 99) "99+" else count.toString()
        } else {
            h.vNotifBadge.visibility = View.GONE
            h.tvNotifBadgeCount.visibility = View.GONE
        }
    }

    private fun render() {
        val h = b.home
        h.tvTotal.text = getString(R.string.fmt_kali, data.size)
        h.tvBerat.text = String.format(Locale.US, "%.1f Kg", data.sumOf { it.berat })
        h.tvHariIni.text = "${data.count { it.tanggal >= day0(0) }}"
        updateNotifBadge()

        val w0 = day0(-6)
        val p0 = day0(-13)
        val cur = data.filter { it.tanggal >= w0 }
        val prev = data.filter { it.tanggal in p0 until w0 }
        h.tvTotalChip.text = chip(cur.size.toDouble(), prev.size.toDouble())
        h.tvBeratChip.text = chip(cur.sumOf { it.berat }, prev.sumOf { it.berat })
        donut()

        h.tvRecentEmpty.visibility = vis(data.isEmpty() && loaded)
        recentAdapter.submit(data.take(3))
        applyFilter()
        laporan()
    }

    private fun chip(cur: Double, prev: Double) = when {
        prev > 0 -> {
            val p = ((cur - prev) / prev * 100).toInt()
            if (p >= 0) "↑ +$p%" else "↓ $p%"
        }
        cur > 0 -> getString(R.string.chip_baru)
        else -> "–"
    }

    private fun getWeightsMap(): Map<String, Double> {
        val typeWeights = mutableMapOf<String, Double>()
        data.forEach { s ->
            val types = s.jenisList
            val detail = s.beratDetail
            if (detail.isNotBlank()) {
                types.forEach { t ->
                    val regex = Regex("$t\\s*:\\s*([0-9.,]+)", RegexOption.IGNORE_CASE)
                    val match = regex.find(detail)
                    val w = match?.groupValues?.get(1)?.replace(',', '.')?.toDoubleOrNull() ?: (s.berat / types.size)
                    typeWeights[t] = (typeWeights[t] ?: 0.0) + w
                }
            } else if (types.isNotEmpty()) {
                val wPerType = s.berat / types.size
                types.forEach { t ->
                    typeWeights[t] = (typeWeights[t] ?: 0.0) + wPerType
                }
            }
        }
        return typeWeights
    }

    private fun donut() {
        val typeWeights = getWeightsMap()
        val totalWeightSum = typeWeights.values.sum().let { if (it == 0.0) 1.0 else it }
        val sortedWeights = typeWeights.entries.sortedByDescending { it.value }

        b.home.donut.set(sortedWeights.map { it.value.toFloat() to Color.parseColor(colors[it.key] ?: "#999999") })
        val lg = b.home.legend
        lg.removeAllViews()
        if (sortedWeights.isEmpty()) {
            lg.addView(tv(getString(R.string.empty_data), 14f, "#777777"))
            return
        }
        sortedWeights.forEach { (k, v) ->
            val pct = (v * 100 / totalWeightSum).toInt()
            val colorHex = colors[k] ?: "#999999"
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = android.view.Gravity.CENTER_VERTICAL
                setPadding(0, 4, 0, 4)
            }
            row.addView(View(this).apply {
                background = android.graphics.drawable.GradientDrawable().apply {
                    shape = android.graphics.drawable.GradientDrawable.OVAL
                    setColor(Color.parseColor(colorHex))
                }
                layoutParams = LinearLayout.LayoutParams(16, 16).apply { setMargins(0, 0, 12, 0) }
            })
            row.addView(tv(k, 14f, "#202124").apply { layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f) })
            row.addView(tv("$pct%", 14f, "#202124").apply { setTypeface(typeface, android.graphics.Typeface.BOLD) })
            lg.addView(row)
        }
    }

    private fun tv(t: String, size: Float, color: String) = TextView(this).apply { text = t; textSize = size; setTextColor(Color.parseColor(color)) }

    private var trendMode = 0 // 0: Hari, 1: Bulan, 2: Tahun

    private fun getDailyTrendData(): List<TrendChartView.ChartPoint> {
        val dayFmt = SimpleDateFormat("EEE", loc)
        val result = mutableListOf<TrendChartView.ChartPoint>()
        for (i in 6 downTo 0) {
            val cal = Calendar.getInstance().apply {
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
                add(Calendar.DAY_OF_YEAR, -i)
            }
            val startMs = cal.timeInMillis
            val endMs = startMs + 86_400_000L - 1L
            val dayLabel = dayFmt.format(cal.time)
            val totalWeight = data.filter { it.tanggal in startMs..endMs }.sumOf { it.berat }.toFloat()
            result.add(TrendChartView.ChartPoint(dayLabel, totalWeight))
        }
        return result
    }

    private fun getMonthlyTrendData(): List<TrendChartView.ChartPoint> {
        val monthFmt = SimpleDateFormat("MMM", loc)
        val result = mutableListOf<TrendChartView.ChartPoint>()
        for (i in 5 downTo 0) {
            val cal = Calendar.getInstance().apply {
                add(Calendar.MONTH, -i)
                set(Calendar.DAY_OF_MONTH, 1)
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
            val startMs = cal.timeInMillis
            val maxDay = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
            val endCal = (cal.clone() as Calendar).apply {
                set(Calendar.DAY_OF_MONTH, maxDay)
                set(Calendar.HOUR_OF_DAY, 23)
                set(Calendar.MINUTE, 59)
                set(Calendar.SECOND, 59)
                set(Calendar.MILLISECOND, 999)
            }
            val endMs = endCal.timeInMillis
            val monthLabel = monthFmt.format(cal.time)
            val totalWeight = data.filter { it.tanggal in startMs..endMs }.sumOf { it.berat }.toFloat()
            result.add(TrendChartView.ChartPoint(monthLabel, totalWeight))
        }
        return result
    }

    private fun getYearlyTrendData(): List<TrendChartView.ChartPoint> {
        val result = mutableListOf<TrendChartView.ChartPoint>()
        val currentYear = Calendar.getInstance().get(Calendar.YEAR)

        for (i in 4 downTo 0) {
            val yr = currentYear - i
            val startCal = Calendar.getInstance().apply {
                set(Calendar.YEAR, yr)
                set(Calendar.MONTH, Calendar.JANUARY)
                set(Calendar.DAY_OF_MONTH, 1)
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
            val endCal = Calendar.getInstance().apply {
                set(Calendar.YEAR, yr)
                set(Calendar.MONTH, Calendar.DECEMBER)
                set(Calendar.DAY_OF_MONTH, 31)
                set(Calendar.HOUR_OF_DAY, 23)
                set(Calendar.MINUTE, 59)
                set(Calendar.SECOND, 59)
                set(Calendar.MILLISECOND, 999)
            }
            val startMs = startCal.timeInMillis
            val endMs = endCal.timeInMillis

            val totalWeight = data.filter { it.tanggal in startMs..endMs }.sumOf { it.berat }.toFloat()
            result.add(TrendChartView.ChartPoint(yr.toString(), totalWeight))
        }
        return result
    }

    private fun renderTrendChart() {
        val l = b.laporan
        val activeBg = androidx.appcompat.content.res.AppCompatResources.getDrawable(this, R.drawable.bg_chip_green)
        val activeColor = Color.WHITE
        val inactiveColor = Color.parseColor("#64748B")

        l.btnTabHari.background = if (trendMode == 0) activeBg else null
        l.btnTabHari.setTextColor(if (trendMode == 0) activeColor else inactiveColor)

        l.btnTabBulan.background = if (trendMode == 1) activeBg else null
        l.btnTabBulan.setTextColor(if (trendMode == 1) activeColor else inactiveColor)

        l.btnTabTahun.background = if (trendMode == 2) activeBg else null
        l.btnTabTahun.setTextColor(if (trendMode == 2) activeColor else inactiveColor)

        when (trendMode) {
            0 -> {
                l.tvChartSub.text = getString(R.string.akumulasi_berat_7_hari)
                l.chartTrend.setData(getDailyTrendData())
            }
            1 -> {
                l.tvChartSub.text = getString(R.string.akumulasi_berat_6_bulan)
                l.chartTrend.setData(getMonthlyTrendData())
            }
            else -> {
                l.tvChartSub.text = getString(R.string.akumulasi_berat_5_tahun)
                l.chartTrend.setData(getYearlyTrendData())
            }
        }
    }

    private fun fillJenisDistribusi() {
        val l = b.laporan
        val c = l.lapJenis
        c.removeAllViews()

        val typeWeights = getWeightsMap()
        val totalWeightSum = typeWeights.values.sum().let { if (it == 0.0) 1.0 else it }
        val density = resources.displayMetrics.density

        colors.forEach { (a, colorHex) ->
            val weight = typeWeights[a] ?: 0.0
            val count = data.count { a in it.jenisList }
            val pct = ((weight / totalWeightSum) * 100).toInt()

            val itemLayout = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(0, 8, 0, 8)
            }

            val r = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = android.view.Gravity.CENTER_VERTICAL
            }

            val dot = View(this).apply {
                background = android.graphics.drawable.GradientDrawable().apply {
                    shape = android.graphics.drawable.GradientDrawable.OVAL
                    setColor(Color.parseColor(colorHex))
                }
                layoutParams = LinearLayout.LayoutParams((12 * density).toInt(), (12 * density).toInt()).apply { marginEnd = (10 * density).toInt() }
            }
            r.addView(dot)

            r.addView(tv(a, 14f, "#202124").apply {
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            })

            r.addView(tv(String.format(Locale.US, "%.1f Kg (%d setoran)", weight, count), 14f, "#14684A").apply {
                setTypeface(typeface, android.graphics.Typeface.BOLD)
            })
            itemLayout.addView(r)

            val progressBg = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, (6 * density).toInt()).apply {
                    setMargins(0, (6 * density).toInt(), 0, (4 * density).toInt())
                }
                background = android.graphics.drawable.GradientDrawable().apply {
                    cornerRadius = 3f * density
                    setColor(Color.parseColor("#F1F5F9"))
                }
            }
            val fillWeight = if (pct > 0) pct / 100f else 0f
            if (fillWeight > 0f) {
                progressBg.addView(View(this).apply {
                    layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, fillWeight)
                    background = android.graphics.drawable.GradientDrawable().apply {
                        cornerRadius = 3f * density
                        setColor(Color.parseColor(colorHex))
                    }
                })
                if (fillWeight < 1f) {
                    progressBg.addView(View(this).apply {
                        layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f - fillWeight)
                    })
                }
            }
            itemLayout.addView(progressBg)

            c.addView(itemLayout)
        }
    }

    private fun laporan() {
        val l = b.laporan
        l.tvLapTotal.text = getString(R.string.fmt_kali, data.size)
        l.tvLapBerat.text = String.format(Locale.US, "%.1f Kg", data.sumOf { it.berat })

        l.btnTabHari.setOnClickListener {
            trendMode = 0
            renderTrendChart()
        }
        l.btnTabBulan.setOnClickListener {
            trendMode = 1
            renderTrendChart()
        }
        l.btnTabTahun.setOnClickListener {
            trendMode = 2
            renderTrendChart()
        }

        renderTrendChart()
        fillJenisDistribusi()

        l.btnDownloadLaporan.setOnClickListener {
            requestDownloadLaporan()
        }
    }

    private fun downloadLaporanSummary() {
        val pdfDocument = android.graphics.pdf.PdfDocument()
        val pageInfo = android.graphics.pdf.PdfDocument.PageInfo.Builder(595, 842, 1).create()
        val page = pdfDocument.startPage(pageInfo)
        val canvas = page.canvas

        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG)

        // 1. Header Banner
        paint.color = Color.parseColor("#16A36A")
        canvas.drawRect(0f, 0f, 595f, 130f, paint)

        // Header Title
        titlePaint.color = Color.WHITE
        titlePaint.textSize = 22f
        titlePaint.isFakeBoldText = true
        titlePaint.textAlign = Paint.Align.CENTER
        canvas.drawText("SAMPAHKU - LAPORAN STATISTIK", 595f / 2f, 55f, titlePaint)

        titlePaint.textSize = 12f
        titlePaint.isFakeBoldText = false
        canvas.drawText("Sistem Informasi Pengelolaan & Daur Ulang Bank Sampah", 595f / 2f, 80f, titlePaint)

        val dateStr = SimpleDateFormat("dd MMMM yyyy, HH:mm", loc).format(Date())
        titlePaint.textSize = 10f
        canvas.drawText("Tanggal Cetak: $dateStr", 595f / 2f, 102f, titlePaint)

        var y = 160f

        // 2. Summary Boxes
        val boxWidth = 240f
        val boxHeight = 65f

        // Total Setoran Box
        paint.color = Color.parseColor("#F4F8FC")
        canvas.drawRoundRect(RectF(40f, y, 40f + boxWidth, y + boxHeight), 12f, 12f, paint)

        paint.color = Color.parseColor("#7B8794")
        paint.textSize = 10f
        paint.isFakeBoldText = false
        paint.textAlign = Paint.Align.LEFT
        canvas.drawText("TOTAL SETORAN", 56f, y + 26f, paint)

        paint.color = Color.parseColor("#14212B")
        paint.textSize = 18f
        paint.isFakeBoldText = true
        canvas.drawText("${data.size} Kali", 56f, y + 50f, paint)

        // Total Berat Box
        paint.color = Color.parseColor("#EAF7EF")
        canvas.drawRoundRect(RectF(315f, y, 315f + boxWidth, y + boxHeight), 12f, 12f, paint)

        paint.color = Color.parseColor("#14684A")
        paint.textSize = 10f
        paint.isFakeBoldText = false
        canvas.drawText("TOTAL BERAT SAMPAH", 331f, y + 26f, paint)

        paint.color = Color.parseColor("#16A36A")
        paint.textSize = 18f
        paint.isFakeBoldText = true
        canvas.drawText(String.format(Locale.US, "%.1f Kg", data.sumOf { it.berat }), 331f, y + 50f, paint)

        y += 95f

        // 3. Table Section
        paint.color = Color.parseColor("#14212B")
        paint.textSize = 14f
        paint.isFakeBoldText = true
        canvas.drawText("Rincian Akumulasi Jenis Sampah", 40f, y, paint)

        y += 15f

        // Table Header
        paint.color = Color.parseColor("#16A36A")
        canvas.drawRoundRect(RectF(40f, y, 555f, y + 30f), 6f, 6f, paint)

        paint.color = Color.WHITE
        paint.textSize = 11f
        paint.isFakeBoldText = true
        canvas.drawText("No", 55f, y + 19f, paint)
        canvas.drawText("Jenis Sampah", 95f, y + 19f, paint)
        canvas.drawText("Frekuensi", 320f, y + 19f, paint)
        canvas.drawText("Total Berat (Kg)", 440f, y + 19f, paint)

        y += 30f

        val typeWeights = getWeightsMap()
        colors.keys.forEachIndexed { index, jenis ->
            val count = data.count { jenis in it.jenisList }
            val weight = typeWeights[jenis] ?: 0.0

            paint.color = if (index % 2 == 0) Color.parseColor("#F9FBF9") else Color.WHITE
            canvas.drawRect(40f, y, 555f, y + 28f, paint)

            paint.color = Color.parseColor("#202124")
            paint.textSize = 10.5f
            paint.isFakeBoldText = false
            canvas.drawText("${index + 1}", 55f, y + 18f, paint)
            canvas.drawText(jenis, 95f, y + 18f, paint)
            canvas.drawText("$count kali", 320f, y + 18f, paint)

            paint.isFakeBoldText = true
            paint.color = Color.parseColor("#14684A")
            canvas.drawText(String.format(Locale.US, "%.1f Kg", weight), 440f, y + 18f, paint)

            y += 28f
        }

        paint.color = Color.parseColor("#E3E9EE")
        paint.strokeWidth = 1f
        canvas.drawLine(40f, y, 555f, y, paint)

        y += 35f

        // 4. Footer Note
        paint.color = Color.parseColor("#EAF7EF")
        canvas.drawRoundRect(RectF(40f, y, 555f, y + 55f), 12f, 12f, paint)

        paint.color = Color.parseColor("#16A36A")
        paint.textSize = 11f
        paint.isFakeBoldText = true
        paint.textAlign = Paint.Align.CENTER
        canvas.drawText("Laporan Resmi Sistem Sampahku", 595f / 2f, y + 24f, paint)

        paint.color = Color.parseColor("#2D5A45")
        paint.textSize = 9.5f
        paint.isFakeBoldText = false
        canvas.drawText("Terima kasih telah berkontribusi dalam menjaga kebersihan lingkungan.", 595f / 2f, y + 40f, paint)

        pdfDocument.finishPage(page)

        val fileName = "Laporan_Sampahku_${System.currentTimeMillis()}.pdf"
        var savedUri: Uri? = null
        var failure: String? = null
        try {
            savedUri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                // Android 10+: MediaStore, tanpa izin penyimpanan.
                val values = ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
                    put(MediaStore.MediaColumns.MIME_TYPE, "application/pdf")
                    put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/Sampahku")
                }
                val target = contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                if (target != null) {
                    val stream = contentResolver.openOutputStream(target)
                        ?: throw java.io.IOException("Tidak dapat membuka file tujuan")
                    stream.use { pdfDocument.writeTo(it) }
                }
                target
            } else {
                // Android 7-9: tulis langsung ke folder Download (izin penyimpanan sudah diminta sebelumnya).
                val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "Sampahku")
                if (!dir.exists()) dir.mkdirs()
                val file = File(dir, fileName)
                FileOutputStream(file).use { pdfDocument.writeTo(it) }
                FileProvider.getUriForFile(this, "$packageName.provider", file)
            }
        } catch (e: Exception) {
            failure = getString(R.string.err_pdf_report, e.message ?: "")
        } finally {
            pdfDocument.close()
        }

        val uri = savedUri
        if (failure != null) {
            Toast.makeText(this, failure, Toast.LENGTH_LONG).show()
            return
        }
        if (uri == null) {
            Toast.makeText(this, getString(R.string.err_pdf_create), Toast.LENGTH_LONG).show()
            return
        }

        AlertDialog.Builder(this)
            .setTitle(getString(R.string.dlg_pdf_title))
            .setMessage(getString(R.string.fmt_pdf_saved, fileName))
            .setPositiveButton(getString(R.string.btn_buka_pdf)) { _, _ ->
                val intent = Intent(Intent.ACTION_VIEW).apply {
                    setDataAndType(uri, "application/pdf")
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                try {
                    startActivity(intent)
                } catch (e: Exception) {
                    Toast.makeText(this, getString(R.string.toast_no_pdf_viewer), Toast.LENGTH_SHORT).show()
                }
            }
            .setNegativeButton(getString(R.string.btn_ok), null)
            .show()
    }

    /** Android 9 ke bawah butuh izin penyimpanan (runtime); Android 10+ tidak. */
    private val storagePerm = PermissionRequester(
        this, Manifest.permission.WRITE_EXTERNAL_STORAGE,
        R.string.perm_storage_rationale, R.string.perm_storage_denied
    ) { downloadLaporanSummary() }

    private fun requestDownloadLaporan() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) downloadLaporanSummary() else storagePerm.run()
    }

    private val pickAvatar = registerForActivityResult(ActivityResultContracts.GetContent()) { uri -> uri?.let { saveAvatar(it) } }

    override fun onResume() {
        super.onResume()
        AuthRepository().fetchProfileFromCloud {
            bindProfile()
        }
        val tabId = intent.getIntExtra("tab", -1)
        if (tabId != -1) {
            intent.removeExtra("tab")
            b.nav.selectedItemId = tabId
        }
        updateNotifBadge()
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

    private fun bindProfile() {
        val p = auth.getProfile()
        b.home.tvGreeting.text = if (p.nama.isNotBlank()) getString(R.string.fmt_halo_nama, p.nama) else getString(R.string.halo)
        val pr = b.profil
        pr.tvProfNama.text = p.nama
        pr.tvProfEmail.text = p.email
        pr.tvInitial.text = p.nama.take(1).uppercase()
        val bmp = if (p.foto.isNotEmpty()) com.sampahku.app.utils.ImageUtils.decodeSampledBitmapFromFile(p.foto, 400, 400) else null
        val circleBmp = bmp?.let { com.sampahku.app.utils.ImageUtils.getCircularBitmap(it) }
        pr.imgAvatar.setImageBitmap(circleBmp)
        pr.tvInitial.visibility = vis(circleBmp == null)
        bindHomeAvatar(circleBmp)
    }

    /** Avatar di header beranda (di samping tombol notifikasi): foto profil bila ada, ikon orang bila belum. */
    private fun bindHomeAvatar(bmp: Bitmap?) {
        val iv = b.home.imgAvatar
        if (bmp != null) {
            iv.setPadding(0, 0, 0, 0)
            iv.scaleType = ImageView.ScaleType.CENTER_CROP
            iv.setImageBitmap(bmp)
        } else {
            val pad = (11 * resources.displayMetrics.density).toInt()
            iv.setPadding(pad, pad, pad, pad)
            iv.scaleType = ImageView.ScaleType.FIT_CENTER
            iv.setImageResource(R.drawable.ic_person)
        }
    }

    private fun saveAvatar(uri: Uri) {
        try {
            val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, o) }
            var s = 1; while (o.outWidth / s > 800) s *= 2
            val bmp = contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = s }) } ?: return
            val f = File(filesDir, "avatar_${UUID.randomUUID()}.jpg")
            f.outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 88, it) }
            val old = auth.getProfile().foto
            auth.setFoto(f.absolutePath)
            if (old.isNotEmpty()) File(old).delete()
            bindProfile()
        } catch (e: Exception) { Toast.makeText(this, getString(R.string.err_gambar_buka), Toast.LENGTH_LONG).show() }
    }

    private fun showPhotoPreviewDialog() {
        val p = auth.getProfile()
        val photoFile = if (p.foto.isNotEmpty()) File(p.foto) else null
        if (photoFile == null || !photoFile.exists()) {
            Toast.makeText(this, "Belum ada foto profil", Toast.LENGTH_SHORT).show()
            return
        }

        val bmp = BitmapFactory.decodeFile(photoFile.absolutePath)
        if (bmp == null) {
            Toast.makeText(this, getString(R.string.err_gambar_buka), Toast.LENGTH_SHORT).show()
            return
        }

        val dialog = Dialog(this, android.R.style.Theme_Black_NoTitleBar_Fullscreen)
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.BLACK)
            gravity = Gravity.CENTER
            setPadding(24, 48, 24, 48)
        }

        val imageView = ImageView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
            adjustViewBounds = true
            scaleType = ImageView.ScaleType.FIT_CENTER
            setImageBitmap(bmp)
        }

        val btnClose = MaterialButton(this).apply {
            text = getString(R.string.btn_tutup)
            setTextColor(Color.WHITE)
            setBackgroundColor(Color.parseColor("#33FFFFFF"))
            cornerRadius = (24 * resources.displayMetrics.density).toInt()
            setOnClickListener { dialog.dismiss() }
        }

        container.addView(imageView)
        container.addView(btnClose)
        container.setOnClickListener { dialog.dismiss() }

        dialog.setContentView(container)
        dialog.show()
    }

    private fun showTentangAplikasi() {
        val dlg = BottomSheetDialog(this)
        val view = layoutInflater.inflate(R.layout.sheet_tentang_aplikasi, null)
        dlg.setContentView(view)
        dlg.behavior.apply {
            state = com.google.android.material.bottomsheet.BottomSheetBehavior.STATE_EXPANDED
            skipCollapsed = true
        }

        // Kontak WhatsApp mengikuti nomor HP di Edit Profil (dibaca ulang setiap sheet dibuka).
        val hp = auth.getProfile().hp.trim()
        view.findViewById<TextView>(R.id.tvWaNumber)?.text = hp.ifEmpty { getString(R.string.about_wa_empty) }
        view.findViewById<View>(R.id.btnContactWa)?.setOnClickListener {
            if (hp.isEmpty()) Toast.makeText(this, getString(R.string.toast_wa_empty), Toast.LENGTH_LONG).show()
            else openWhatsApp(hp)
        }

        view.findViewById<View>(R.id.btnContactEmail)?.setOnClickListener {
            openEmail(getString(R.string.about_email_val))
        }
        view.findViewById<View>(R.id.btnTutupTentang)?.setOnClickListener { dlg.dismiss() }
        dlg.show()
    }

    private fun openWhatsApp(phone: String) {
        if (!NetworkUtils.isOnline(this)) {
            Toast.makeText(this, getString(R.string.err_no_internet), Toast.LENGTH_LONG).show()
            return
        }
        try {
            var clean = phone.replace(Regex("[^0-9]"), "")
            if (clean.startsWith("0")) {
                clean = "62" + clean.substring(1)
            } else if (!clean.startsWith("62")) {
                clean = "62$clean"
            }
            val url = "https://api.whatsapp.com/send?phone=$clean"
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        } catch (_: Exception) {
            Toast.makeText(this, getString(R.string.err_wa), Toast.LENGTH_SHORT).show()
        }
    }

    private fun openEmail(email: String) {
        try {
            val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:$email"))
            startActivity(intent)
        } catch (_: Exception) {
            Toast.makeText(this, getString(R.string.err_email_app), Toast.LENGTH_SHORT).show()
        }
    }

    // ---------- Pencarian, filter, urutan (tab Setoran) ----------
    private var query = ""
    private var newest = true
    private val fJenis = LinkedHashSet<String>()
    private var fDari: Long? = null
    private var fSampai: Long? = null
    private val fmtD = SimpleDateFormat("d MMM yyyy", loc)

    private fun setupSetoranPane(st: Bundle?) {
        st?.let {
            query = it.getString("q", "") ?: ""
            newest = it.getBoolean("newest", true)
            fJenis.addAll(it.getStringArrayList("fj") ?: emptyList())
            if (it.containsKey("fd")) fDari = it.getLong("fd")
            if (it.containsKey("fe")) fSampai = it.getLong("fe")
        }
        val sp = b.setoran
        if (query.isNotEmpty()) sp.etSearch.setText(query)
        sp.etSearch.addTextChangedListener(object : TextWatcher {
            override fun afterTextChanged(e: Editable?) { query = e?.toString().orEmpty().trim(); applyFilter() }
            override fun beforeTextChanged(s: CharSequence?, a: Int, c: Int, d: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, c: Int, d: Int) {}
        })
        sp.btnAddTop.setOnClickListener { startActivity(Intent(this, SetoranFormActivity::class.java)) }
        sp.btnSort.setOnClickListener { v ->
            PopupMenu(this, v).apply {
                menu.add(getString(R.string.sort_terbaru))
                menu.add(getString(R.string.sort_terlama))
                setOnMenuItemClickListener { newest = it.title == getString(R.string.sort_terbaru); applyFilter(); true }
            }.show()
        }
        sp.btnFilter.setOnClickListener { showFilter() }
        applyFilter()
    }

    private fun applyFilter() {
        val q = query.lowercase()
        val d1 = fDari
        val d2 = fSampai
        var list = data.filter { s ->
            (q.isEmpty() || s.namaPenyetor.lowercase().contains(q) || s.jenisList.any { it.lowercase().contains(q) }) &&
            (fJenis.isEmpty() || s.jenisList.any { it in fJenis }) &&
            (d1 == null || s.tanggal >= d1) && (d2 == null || s.tanggal < d2 + 86_400_000L)
        }
        list = if (newest) list.sortedByDescending { it.tanggal } else list.sortedBy { it.tanggal }
        val sp = b.setoran
        allAdapter.submit(list)
        val n = fJenis.size + (if (d1 != null || d2 != null) 1 else 0)
        sp.tvFilterLabel.text = if (n > 0) getString(R.string.fmt_filter_count, n) else getString(R.string.label_filter)
        sp.btnSort.text = (if (newest) getString(R.string.sort_terbaru) else getString(R.string.sort_terlama)) + " ⌄"
        sp.tvCount.text = getString(R.string.fmt_setoran_count, list.size)
        sp.tvEmptyAll.visibility = vis(list.isEmpty() && loaded)
        sp.tvEmptyAll.text = if (data.isEmpty()) getString(R.string.empty_setoran) else getString(R.string.empty_search)
    }

    private fun showFilter() {
        val dlg = BottomSheetDialog(this)
        val sb = SheetFilterBinding.inflate(layoutInflater)
        dlg.setContentView(sb.root)
        dlg.behavior.apply {
            state = com.google.android.material.bottomsheet.BottomSheetBehavior.STATE_EXPANDED
            skipCollapsed = true
        }
        fun dp(v: Int) = v * resources.displayMetrics.density
        val onOff = arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf())
        // Chip bulat: terpilih = hijau muda + garis hijau + centang; tidak terpilih = putih + garis abu.
        fun chip(t: String, on: Boolean) = Chip(this).apply {
            text = t
            isCheckable = true
            isChecked = on
            textSize = 13f
            chipMinHeight = dp(40)
            chipCornerRadius = dp(20)
            chipStrokeWidth = dp(1)
            chipBackgroundColor = ColorStateList(onOff, intArrayOf(Color.parseColor("#D5F0E1"), Color.WHITE))
            chipStrokeColor = ColorStateList(onOff, intArrayOf(Color.parseColor("#16A36A"), Color.parseColor("#E2E8F0")))
            setTextColor(ColorStateList(onOff, intArrayOf(Color.parseColor("#0F5C3F"), Color.parseColor("#475569"))))
            isCheckedIconVisible = true
            checkedIconTint = ColorStateList.valueOf(Color.parseColor("#16A36A"))
        }
        colors.keys.forEach { sb.cgJenis.addView(chip(it, it in fJenis)) }
        var tD = fDari
        var tS = fSampai
        fun lbl() {
            sb.btnDari.text = tD?.let { fmtD.format(Date(it)) } ?: getString(R.string.dari_tanggal)
            sb.btnSampai.text = tS?.let { fmtD.format(Date(it)) } ?: getString(R.string.sampai_tanggal)
        }
        fun pick(cur: Long?, cb: (Long) -> Unit) {
            val c = Calendar.getInstance().apply { timeInMillis = cur ?: System.currentTimeMillis() }
            DatePickerDialog(this, { _, y, m, d -> cb(Calendar.getInstance().apply { set(y, m, d, 0, 0, 0); set(Calendar.MILLISECOND, 0) }.timeInMillis); lbl() },
                c.get(Calendar.YEAR), c.get(Calendar.MONTH), c.get(Calendar.DAY_OF_MONTH)).show()
        }
        lbl()
        sb.btnDari.setOnClickListener { pick(tD) { tD = it } }
        sb.btnSampai.setOnClickListener { pick(tS) { tS = it } }
        fun checked(g: ChipGroup) = (0 until g.childCount).map { g.getChildAt(it) as Chip }.filter { it.isChecked }.map { it.text.toString() }
        sb.btnReset.setOnClickListener { fJenis.clear(); fDari = null; fSampai = null; applyFilter(); dlg.dismiss() }
        sb.btnTerapkan.setOnClickListener {
            fJenis.clear(); fJenis.addAll(checked(sb.cgJenis))
            var a = tD; var z = tS
            if (a != null && z != null && a > z) { val t = a; a = z; z = t }
            fDari = a; fSampai = z
            applyFilter(); dlg.dismiss()
        }
        dlg.show()
    }

    override fun onSaveInstanceState(o: Bundle) {
        super.onSaveInstanceState(o)
        o.putString("q", query)
        o.putBoolean("newest", newest)
        o.putStringArrayList("fj", ArrayList(fJenis))
        fDari?.let { o.putLong("fd", it) }
        fSampai?.let { o.putLong("fe", it) }
    }
}
