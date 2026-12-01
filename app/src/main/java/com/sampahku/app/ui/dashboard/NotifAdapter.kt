package com.sampahku.app.ui.dashboard

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.sampahku.app.data.model.NotifItem
import com.sampahku.app.databinding.ItemNotifBinding
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class NotifAdapter(
    private val onDeleteClick: ((NotifItem) -> Unit)? = null
) : RecyclerView.Adapter<NotifAdapter.VH>() {
    private var items: List<NotifItem> = emptyList()
    private val timeFmt = SimpleDateFormat("HH:mm", Locale("id", "ID"))
    private val dateFmt = SimpleDateFormat("d MMM, HH:mm", Locale("id", "ID"))

    fun submitList(list: List<NotifItem>) {
        items = list
        notifyDataSetChanged()
    }

    class VH(val b: ItemNotifBinding) : RecyclerView.ViewHolder(b.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val b = ItemNotifBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return VH(b)
    }

    override fun onBindViewHolder(holder: VH, position: Int) {
        val item = items[position]
        holder.b.tvNotifTitle.text = item.title.ifEmpty { holder.b.root.context.getString(com.sampahku.app.R.string.notifikasi) }
        holder.b.tvNotifText.text = item.message

        if (item.title.contains("Dihapus", ignoreCase = true)) {
            holder.b.ivNotifIcon.setBackgroundResource(com.sampahku.app.R.drawable.bg_circle_red)
            holder.b.ivNotifIcon.setColorFilter(android.graphics.Color.parseColor("#EF4444"))
        } else {
            holder.b.ivNotifIcon.setBackgroundResource(com.sampahku.app.R.drawable.bg_circle_mint)
            holder.b.ivNotifIcon.setColorFilter(android.graphics.Color.parseColor("#16A36A"))
        }

        val now = System.currentTimeMillis()
        val diff = now - item.timestamp
        val isToday = diff in 0 until (24 * 60 * 60 * 1000L)
        holder.b.tvNotifTime.text = if (isToday) {
            timeFmt.format(Date(item.timestamp))
        } else {
            dateFmt.format(Date(item.timestamp))
        }

        holder.b.btnDeleteNotif.setOnClickListener {
            onDeleteClick?.invoke(item)
        }
    }

    override fun getItemCount(): Int = items.size
}
