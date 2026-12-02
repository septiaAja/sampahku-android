package com.sampahku.app.data.repository

import android.content.Context
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.sampahku.app.SampahkuApp
import com.sampahku.app.data.model.NotifItem
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

class NotifRepository {
    private val ctx get() = SampahkuApp.instance
    private val sp = ctx.getSharedPreferences("sampahku_notif", Context.MODE_PRIVATE)
    private val uid get() = AuthRepository().currentUid().orEmpty()
    private val key get() = "notif_$uid"
    private val firestore get() = FirebaseFirestore.getInstance()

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
        if (list.none { it.id == item.id }) {
            list.add(0, item)
            saveList(list)
        }
        val u = uid
        if (u.isNotEmpty()) {
            val map = mapOf(
                "id" to item.id,
                "title" to item.title,
                "message" to item.message,
                "timestamp" to item.timestamp,
                "isRead" to item.isRead
            )
            firestore.collection("users").document(u).collection("notifikasi").document(item.id)
                .set(map)
        }
    }

    fun delete(id: String) {
        val list = getAll().filter { it.id != id }
        saveList(list)
        val u = uid
        if (u.isNotEmpty()) {
            firestore.collection("users").document(u).collection("notifikasi").document(id)
                .delete()
        }
    }

    fun clearAll() {
        sp.edit().remove(key).apply()
        val u = uid
        if (u.isNotEmpty()) {
            firestore.collection("users").document(u).collection("notifikasi")
                .get()
                .addOnSuccessListener { snapshot ->
                    for (doc in snapshot.documents) {
                        doc.reference.delete()
                    }
                }
        }
    }

    fun markAllAsRead() {
        val list = getAll().map { it.copy(isRead = true) }
        saveList(list)
        val u = uid
        if (u.isNotEmpty()) {
            val snapshot = firestore.collection("users").document(u).collection("notifikasi")
            snapshot.get().addOnSuccessListener { qs ->
                for (doc in qs.documents) {
                    doc.reference.update("isRead", true)
                }
            }
        }
    }

    fun hasUnread(): Boolean {
        return getAll().any { !it.isRead }
    }

    fun getUnreadCount(): Int {
        return getAll().count { !it.isRead }
    }

    /** Sinkronisasi notifikasi dari Cloud Firestore ke cache lokal. */
    fun syncFromCloud(onDone: () -> Unit = {}) {
        val u = uid
        if (u.isEmpty()) {
            onDone()
            return
        }
        firestore.collection("users").document(u).collection("notifikasi")
            .orderBy("timestamp", Query.Direction.DESCENDING)
            .get()
            .addOnSuccessListener { snapshot ->
                val list = snapshot.documents.mapNotNull { doc ->
                    try {
                        NotifItem(
                            id = doc.getString("id") ?: doc.id,
                            title = doc.getString("title") ?: "Notifikasi",
                            message = doc.getString("message") ?: "",
                            timestamp = doc.getLong("timestamp") ?: System.currentTimeMillis(),
                            isRead = doc.getBoolean("isRead") ?: false
                        )
                    } catch (_: Exception) {
                        null
                    }
                }
                saveList(list)
                onDone()
            }
            .addOnFailureListener {
                onDone()
            }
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
