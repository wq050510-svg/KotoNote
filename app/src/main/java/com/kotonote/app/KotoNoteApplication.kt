package com.kotonote.app

import android.app.Application
import com.kotonote.app.di.AppContainer

class KotoNoteApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
