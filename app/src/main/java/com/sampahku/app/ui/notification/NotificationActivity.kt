package com.sampahku.app.ui.notification

import com.sampahku.app.R
import android.os.Bundle
import android.view.View
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import com.sampahku.app.data.model.NotifItem
import com.sampahku.app.data.repository.NotifRepository
import com.sampahku.app.databinding.ActivityNotificationBinding
import com.sampahku.app.ui.dashboard.NotifAdapter

class NotificationActivity : AppCompatActivity() {
    private lateinit var b: ActivityNotificationBinding
    private val notifRepo = NotifRepository()
    private val adapter = NotifAdapter { item -> deleteNotif(item) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        b = ActivityNotificationBinding.inflate(layoutInflater)
        setContentView(b.root)

        b.btnBack.setOnClickListener { finish() }
        b.btnDeleteAll.setOnClickListener { confirmDeleteAll() }

        b.rvTimeline.layoutManager = LinearLayoutManager(this)
        b.rvTimeline.adapter = adapter

        notifRepo.syncFromCloud {
            loadNotifs()
        }
    }

    private fun deleteNotif(item: NotifItem) {
        AlertDialog.Builder(this)
            .setTitle(getString(R.string.dlg_hapus_notif_title))
            .setMessage(getString(R.string.dlg_hapus_notif_msg))
            .setPositiveButton(getString(R.string.btn_hapus)) { _, _ ->
                notifRepo.delete(item.id)
                Toast.makeText(this, getString(R.string.toast_notif_dihapus), Toast.LENGTH_SHORT).show()
                loadNotifs()
            }
            .setNegativeButton(getString(R.string.btn_batal), null)
            .show()
    }

    private fun confirmDeleteAll() {
        AlertDialog.Builder(this)
            .setTitle(getString(R.string.dlg_hapus_semua_notif_title))
            .setMessage(getString(R.string.dlg_hapus_semua_notif_msg))
            .setPositiveButton(getString(R.string.hapus_semua)) { _, _ ->
                notifRepo.clearAll()
                Toast.makeText(this, getString(R.string.toast_semua_notif_dihapus), Toast.LENGTH_SHORT).show()
                loadNotifs()
            }
            .setNegativeButton(getString(R.string.btn_batal), null)
            .show()
    }

    private fun loadNotifs() {
        val notifList = notifRepo.getAll()
        renderNotifs(notifList)
    }

    private fun renderNotifs(list: List<NotifItem>) {
        adapter.submitList(list)
        val isEmpty = list.isEmpty()
        b.tvEmptyTimeline.visibility = if (isEmpty) View.VISIBLE else View.GONE
        b.rvTimeline.visibility = if (isEmpty) View.GONE else View.VISIBLE
        b.layoutSectionHeader.visibility = if (isEmpty) View.GONE else View.VISIBLE
        b.btnDeleteAll.visibility = if (isEmpty) View.GONE else View.VISIBLE
        notifRepo.markAllAsRead()
    }
}
