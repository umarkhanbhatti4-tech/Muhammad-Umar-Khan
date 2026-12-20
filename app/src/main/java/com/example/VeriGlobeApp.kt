package com.example

import android.app.Application
import com.example.data.local.VeriGlobeDatabase
import com.example.data.prefs.AppPreferences
import com.example.data.repository.VerificationRepository

class VeriGlobeApp : Application() {
    val database: VeriGlobeDatabase by lazy { VeriGlobeDatabase.getInstance(this) }
    val preferences: AppPreferences by lazy { AppPreferences(this) }
    val repository: VerificationRepository by lazy { VerificationRepository(database.verificationDao()) }
}
