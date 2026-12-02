package com.sampahku.app.ui.dashboard

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Rect
import android.graphics.RectF
import android.view.LayoutInflater
import android.view.ViewGroup
import android.widget.ImageView
import androidx.recyclerview.widget.RecyclerView
import com.sampahku.app.R
import com.sampahku.app.data.model.Setoran
import com.sampahku.app.databinding.ItemSetoranBinding
import java.io.File
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class SetoranAdapter(
    private val onClick: (Setoran) -> Unit,
    private val onEdit: (Setoran) -> Unit,
    private val onDelete: (Setoran) -> Unit,
    private val isRecent: Boolean = false
) : RecyclerView.Adapter<SetoranAdapter.VH>() {
    private var items: List<Setoran> = emptyList()
    private val loc = Locale("id", "ID")
    private val fmt = SimpleDateFormat("dd MMM yyyy", loc)
    private val num = DecimalFormat("0.##", DecimalFormatSymbols(loc))

    fun submit(list: List<Setoran>) { items = list; notifyDataSetChanged() }

    class VH(val b: ItemSetoranBinding) : RecyclerView.ViewHolder(b.root)
    override fun onCreateViewHolder(p: ViewGroup, t: Int) = VH(ItemSetoranBinding.inflate(LayoutInflater.from(p.context), p, false))
    override fun getItemCount() = items.size
    override fun onBindViewHolder(h: VH, i: Int) {
        val s = items[i]
        h.b.tvNama.text = s.namaPenyetor

        if (isRecent) {
            h.b.tvInfo.visibility = android.view.View.GONE
        } else {
            val infoText = if (s.beratDetail.isNotBlank()) {
                s.beratDetail
            } else if (s.jenisList.isNotEmpty()) {
                "${s.jenisList.joinToString(", ")} • ${num.format(s.berat)} kg"
            } else {
                "${num.format(s.berat)} kg"
            }
            h.b.tvInfo.text = infoText
            h.b.tvInfo.visibility = android.view.View.VISIBLE
        }

        h.b.tvStatus.visibility = android.view.View.GONE
        h.b.tvTanggal.text = fmt.format(Date(s.tanggal))

        // Load trash photo thumbnail if available, otherwise show fallback icon
        val photoPath = if (s.foto.isNotEmpty()) {
            com.sampahku.app.data.repository.SetoranRepository().base64ToFile(h.itemView.context, s.foto, s.id)
        } else ""
        val bmp = if (photoPath.isNotEmpty()) com.sampahku.app.utils.ImageUtils.decodeSampledBitmapFromFile(photoPath, 300, 300) else null
        if (bmp != null) {
            h.b.ivIcon.setPadding(0, 0, 0, 0)
            h.b.ivIcon.scaleType = ImageView.ScaleType.CENTER_CROP
            h.b.ivIcon.setImageBitmap(getCircularBitmap(bmp))
        } else {
            setFallbackIcon(h)
        }

        h.itemView.setOnClickListener { onClick(s) }
        h.b.ivEdit.visibility = android.view.View.GONE
        h.b.ivDelete.visibility = android.view.View.GONE
        h.b.ivEdit.setOnClickListener { onEdit(s) }
        h.b.ivDelete.setOnClickListener { onDelete(s) }
    }

    private fun setFallbackIcon(h: VH) {
        val pad = (11 * h.itemView.resources.displayMetrics.density).toInt()
        h.b.ivIcon.setPadding(pad, pad, pad, pad)
        h.b.ivIcon.scaleType = ImageView.ScaleType.FIT_CENTER
        h.b.ivIcon.setImageResource(R.drawable.ic_recycle_green)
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
}
