package com.mmetem55.vardimi

import android.app.Application
import android.content.Context
import android.os.Build
import android.util.Log
import com.mmetem55.vardimi.system.CrashLog
import com.mmetem55.vardimi.system.Lang
import java.security.Security
import javax.net.ssl.HttpsURLConnection
import javax.net.ssl.SSLContext
import org.conscrypt.Conscrypt

/** Application class: applies the chosen language, installs modern TLS on Android 7–9, and installs the crash log. */
class VardiApp : Application() {
    override fun attachBaseContext(base: Context) { super.attachBaseContext(Lang.wrap(base)) }
    override fun onCreate() {
        super.onCreate()
        Lang.app = this
        // Android 7.0–9.0 lack modern TLS 1.3 and Cloudflare-compatible cipher suites in platform Conscrypt.
        // Install Google's official Conscrypt provider (BoringSSL) with full certificate verification intact.
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            runCatching {
                val provider = Conscrypt.newProvider()
                Security.insertProviderAt(provider, 1)
                val ctx = SSLContext.getInstance("TLS", provider)
                ctx.init(null, null, null)
                HttpsURLConnection.setDefaultSSLSocketFactory(ctx.socketFactory)
            }.onFailure {
                Log.w("VardiApp", "Conscrypt TLS provider skipped", it)
            }
        }
        CrashLog.install(this)
    }
}
