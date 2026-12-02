package com.sampahku.app

import android.app.Application
import org.osmdroid.config.Configuration
import java.io.File

class SampahkuApp : Application() {
    override fun onCreate() {
        super.onCreate()
        instance = this
        // Peta OpenStreetMap (osmdroid): User-Agent wajib diisi, bila tidak server peta memblokir dan peta tampil abu-abu.
        Configuration.getInstance().apply {
            load(this@SampahkuApp, getSharedPreferences("osmdroid", MODE_PRIVATE))
            userAgentValue = packageName
            osmdroidBasePath = File(cacheDir, "osmdroid")
            osmdroidTileCache = File(cacheDir, "osmdroid/tiles")
        }
    }
    companion object { lateinit var instance: SampahkuApp }
}
