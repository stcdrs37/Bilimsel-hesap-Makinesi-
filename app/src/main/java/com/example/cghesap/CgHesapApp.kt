package com.example.cghesap

import android.app.Application
import com.example.cghesap.audio.BeepPlayer
import com.example.cghesap.data.CgDatabase
import com.example.cghesap.data.CgRepository
import com.example.cghesap.data.SettingsDataStore

class CgHesapApp : Application() {
    lateinit var database: CgDatabase
        private set
    lateinit var repository: CgRepository
        private set
    lateinit var settingsStore: SettingsDataStore
        private set
    lateinit var beepPlayer: BeepPlayer
        private set

    override fun onCreate() {
        super.onCreate()
        database = CgDatabase.getInstance(this)
        repository = CgRepository(database)
        settingsStore = SettingsDataStore(this)
        beepPlayer = BeepPlayer(this).also { it.initAsync() }
    }
}
