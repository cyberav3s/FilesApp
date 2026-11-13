package com.filesapp.app

import android.app.Application
import android.os.StrictMode
import com.filesapp.core.security.VaultAutoLock
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject

@HiltAndroidApp
class FilesApplication : Application(), coil3.SingletonImageLoader.Factory {

    @Inject lateinit var vaultAutoLock: VaultAutoLock

    override fun onCreate() {
        if (BuildConfig.DEBUG) enableStrictMode()
        super.onCreate()
        com.filesapp.core.data.storage.RestrictedStorage.install(this)
        vaultAutoLock.install()
    }

    override fun newImageLoader(context: coil3.PlatformContext): coil3.ImageLoader =
        coil3.ImageLoader.Builder(context)
            .components {
                add(com.filesapp.core.ui.FileThumbKeyer())
                add(com.filesapp.core.ui.FileThumbFetcher.Factory(context))
                add(com.filesapp.core.ui.HeifDecoder.Factory())
                add(com.filesapp.core.ui.RawDecoder.Factory())
                add(com.filesapp.core.ui.TiffDecoder.Factory())
                add(com.filesapp.core.ui.PsdDecoder.Factory())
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
