package com.cyberav3s.core.security.di

import android.content.Context
import com.cyberav3s.core.security.VaultManager
import com.cyberav3s.core.security.crypto.AndroidBiometricKeys
import com.cyberav3s.core.security.crypto.AndroidKeystoreWrapper
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import java.io.File
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object SecurityModule {
    @Provides @Singleton
    fun providesVaultManager(@ApplicationContext context: Context): VaultManager =
        VaultManager(dir = File(context.noBackupFilesDir, "vault"), wrapper = AndroidKeystoreWrapper(), biometricKeys = AndroidBiometricKeys())
}
