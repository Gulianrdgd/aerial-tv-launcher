package nl.julian.aerial

import android.app.Application
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.bitmapFactoryMaxParallelism
import nl.julian.aerial.data.AppCovers
import nl.julian.aerial.data.CrashLog

/** Installs the crash log before anything else runs, for the screensaver and services too. */
class AerialApp : Application(), SingletonImageLoader.Factory {
    override fun onCreate() {
        super.onCreate()
        CrashLog.install(this)
    }

    /** Two images decode at a time instead of four: a row of artwork took all of a TV's cores, just as you start moving. */
    override fun newImageLoader(context: PlatformContext): ImageLoader =
        ImageLoader.Builder(context).bitmapFactoryMaxParallelism(2)
            .components { add(AppCovers.Factory(applicationContext)) }
            .build()
}
