package com.thriller1982.keyguard

import android.app.Application
import com.thriller1982.keyguard.core.i18n.I18n

class KeyGuardApp : Application() {
    override fun onCreate() {
        super.onCreate()
        I18n.setLanguage(I18n.detectSystemLanguage())
    }
}
