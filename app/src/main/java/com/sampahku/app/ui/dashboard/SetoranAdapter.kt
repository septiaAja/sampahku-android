package com.sampahku.app.ui.dashboard

import android.graphics.Color
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.sampahku.app.data.model.Setoran
import com.sampahku.app.databinding.ItemSetoranBinding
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

        h.itemView.setOnClickListener { onClick(s) }
        h.b.ivEdit.visibility = android.view.View.GONE
        h.b.ivDelete.visibility = android.view.View.GONE
        h.b.ivEdit.setOnClickListener { onEdit(s) }
        h.b.ivDelete.setOnClickListener { onDelete(s) }
    }
}
