package com.sampahku.app.utils

import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.appcompat.app.AlertDialog
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import com.sampahku.app.R

/**
 * Meminta izin runtime dengan alur lengkap:
 * 1) sudah diizinkan -> langsung jalankan [onGranted];
 * 2) pernah ditolak -> tampilkan alasan dulu, lalu minta izin;
 * 3) ditolak -> aplikasi tetap normal; pengguna diberi tahu alternatifnya (dan jalan ke Pengaturan
 *    bila izin ditolak permanen).
 * Harus dibuat sebagai properti Activity (sebelum STARTED) karena memakai registerForActivityResult.
 */
class PermissionRequester(
    private val activity: ComponentActivity,
    private val permission: String,
    @StringRes private val rationale: Int,
    @StringRes private val deniedMessage: Int,
    private val onGranted: () -> Unit
) {
    private val launcher = activity.registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) onGranted() else onDenied()
    }

    fun run() {
        when {
            isGranted() -> onGranted()
            ActivityCompat.shouldShowRequestPermissionRationale(activity, permission) ->
                AlertDialog.Builder(activity)
                    .setTitle(R.string.perm_title)
                    .setMessage(rationale)
                    .setPositiveButton(R.string.btn_lanjut) { _, _ -> launcher.launch(permission) }
                    .setNegativeButton(R.string.btn_batal, null)
                    .show()
            else -> launcher.launch(permission)
        }
    }

    private fun isGranted() =
        ContextCompat.checkSelfPermission(activity, permission) == PackageManager.PERMISSION_GRANTED

    private fun onDenied() {
        if (ActivityCompat.shouldShowRequestPermissionRationale(activity, permission)) {
            // Ditolak biasa: cukup beri tahu, fitur lain tetap berjalan.
            Toast.makeText(activity, deniedMessage, Toast.LENGTH_LONG).show()
        } else {
            // Ditolak permanen ("jangan tanya lagi"): tawarkan membuka Pengaturan.
            AlertDialog.Builder(activity)
                .setTitle(R.string.perm_title)
                .setMessage(activity.getString(deniedMessage) + "\n\n" + activity.getString(R.string.perm_open_settings_hint))
                .setPositiveButton(R.string.btn_pengaturan) { _, _ ->
                    try {
                        activity.startActivity(
                            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", activity.packageName, null))
                        )
                    } catch (_: Exception) {
                        Toast.makeText(activity, deniedMessage, Toast.LENGTH_LONG).show()
                    }
                }
                .setNegativeButton(R.string.btn_tutup, null)
                .show()
        }
    }
}
