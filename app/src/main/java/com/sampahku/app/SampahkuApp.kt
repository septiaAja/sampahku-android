package com.sampahku.app

import android.app.Application

class SampahkuApp : Application() {
    override fun onCreate() { super.onCreate(); instance = this }
    companion object { lateinit var instance: SampahkuApp }
}
