package com.sampahku.app.data.model

data class Setoran(
    val id: String = "",
    val namaPenyetor: String = "",
    val idJenis: String = "Plastik",
    val berat: Double = 0.0,
    val beratDetail: String = "",
    val tanggal: Long = System.currentTimeMillis(),
    val status: String = "Diterima",
    val catatan: String = "",
    val alamat: String = "",
    val foto: String = ""
) {
    val jenisList: List<String> get() = idJenis.split(",").map { it.trim() }.filter { it.isNotEmpty() }
}
