package nl.julian.aerial

import android.app.Application
import nl.julian.aerial.data.CrashLog

/** Installs the crash log before anything else runs, for the screensaver and services too. */
class AerialApp : Application() {
    override fun onCreate() {
        super.onCreate()
        CrashLog.install(this)
    }
}
