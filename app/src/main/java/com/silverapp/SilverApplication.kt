package com.silverapp

import android.app.Application
import com.silverapp.di.ServiceLocator

class SilverApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        ServiceLocator.init(this)
    }
}
