package com.mmetem55.vardimi

import android.app.Application
import android.content.Context
import com.mmetem55.vardimi.system.CrashLog
import com.mmetem55.vardimi.system.Lang

/** Application class: applies the chosen language and installs the crash log. */
class VardiApp : Application() {
    override fun attachBaseContext(base: Context) { super.attachBaseContext(Lang.wrap(base)) }
    override fun onCreate() { super.onCreate(); Lang.app = this; CrashLog.install(this) }
}
