package com.sampahku.app.data.repository

import android.content.Context
import com.sampahku.app.SampahkuApp
import com.sampahku.app.data.model.NotifItem
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

class NotifRepository {
    private val sp = SampahkuApp.instance.getSharedPreferences("sampahku_notif", Context.MODE_PRIVATE)
    private val key get() = "notif_" + (AuthRepository().currentUid() ?: "")

    fun getAll(): List<NotifItem> {
        val jsonStr = sp.getString(key, null)
        if (jsonStr.isNullOrEmpty()) {
            return emptyList()
        }
        return try {
            val arr = JSONArray(jsonStr)
            (0 until arr.length()).map {
                val o = arr.getJSONObject(it)
                NotifItem(
                    id = o.optString("id", UUID.randomUUID().toString()),
                    title = o.optString("title", "Notifikasi"),
                    message = o.optString("message", ""),
                    timestamp = o.optLong("timestamp", System.currentTimeMillis()),
                    isRead = o.optBoolean("isRead", false)
                )
            }.sortedByDescending { it.timestamp }
        } catch (e: Exception) {
            emptyList()
        }
    }

    fun add(item: NotifItem) {
        val list = getAll().toMutableList()
        list.add(0, item)
        saveList(list)
    }

    fun delete(id: String) {
        val list = getAll().filter { it.id != id }
        saveList(list)
    }

    fun clearAll() {
        sp.edit().remove(key).apply()
    }

    fun markAllAsRead() {
        val list = getAll().map { it.copy(isRead = true) }
        saveList(list)
    }

    fun hasUnread(): Boolean {
        return getAll().any { !it.isRead }
    }

    fun getUnreadCount(): Int {
        return getAll().count { !it.isRead }
    }

    private fun saveList(list: List<NotifItem>) {
        val arr = JSONArray()
        list.forEach { item ->
            arr.put(
                JSONObject()
                    .put("id", item.id)
                    .put("title", item.title)
                    .put("message", item.message)
                    .put("timestamp", item.timestamp)
                    .put("isRead", item.isRead)
            )
        }
        sp.edit().putString(key, arr.toString()).apply()
    }
}
