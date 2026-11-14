package com.cyberav3s.app

import android.app.Application
import android.os.StrictMode
import com.cyberav3s.core.security.VaultAutoLock
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject

@HiltAndroidApp
class FilesApplication : Application(), coil3.SingletonImageLoader.Factory {

    @Inject lateinit var vaultAutoLock: VaultAutoLock

    override fun onCreate() {
        if (BuildConfig.DEBUG) enableStrictMode()
        super.onCreate()
        com.cyberav3s.core.data.storage.RestrictedStorage.install(this)
        vaultAutoLock.install()
    }

    override fun newImageLoader(context: coil3.PlatformContext): coil3.ImageLoader =
        coil3.ImageLoader.Builder(context)
            .components {
                add(com.cyberav3s.core.ui.FileThumbKeyer())
                add(com.cyberav3s.core.ui.FileThumbFetcher.Factory(context))
                add(com.cyberav3s.core.ui.HeifDecoder.Factory())
                add(com.cyberav3s.core.ui.RawDecoder.Factory())
                add(com.cyberav3s.core.ui.ExoticDecoder.Factory())
                add(com.cyberav3s.core.ui.TiffDecoder.Factory())
                add(com.cyberav3s.core.ui.PsdDecoder.Factory())
                add(coil3.svg.SvgDecoder.Factory())
                add(coil3.video.VideoFrameDecoder.Factory())
            }
            .build()

    private fun enableStrictMode() {
        StrictMode.setThreadPolicy(StrictMode.ThreadPolicy.Builder().detectAll().penaltyLog().build())
        StrictMode.setVmPolicy(
            StrictMode.VmPolicy.Builder()
                .detectLeakedClosableObjects()
                .detectLeakedSqlLiteObjects()
                .detectActivityLeaks()
                .detectFileUriExposure()
                .penaltyLog()
                .build(),
        )
    }
}
