package com.sabbeh.data.di

import android.content.Context
import com.sabbeh.data.asr.FileAsrModelRepository
import com.sabbeh.data.asr.download.ModelDownloader
import com.sabbeh.data.asr.install.ModelInstaller
import com.sabbeh.data.asr.network.AndroidNetworkStateProvider
import com.sabbeh.data.asr.network.NetworkStateProvider
import com.sabbeh.data.asr.store.ModelStore
import com.sabbeh.domain.asr.AsrModelCatalog
import com.sabbeh.domain.asr.AsrModelInfo
import com.sabbeh.domain.asr.AsrModelRepository
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import java.io.File
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

@Module
@InstallIn(SingletonComponent::class)
object AsrModule {
    @Provides
    @Singleton
    fun provideModelStore(@ApplicationContext context: Context): ModelStore =
        ModelStore(File(context.filesDir, "asr-models"))

    @Provides
    @Singleton
    fun provideModelCatalog(): List<AsrModelInfo> = AsrModelCatalog.models

    @Provides
    @Singleton
    fun provideModelDownloader(): ModelDownloader = ModelDownloader()

    @Provides
    @Singleton
    fun provideModelInstaller(store: ModelStore): ModelInstaller = ModelInstaller(store)

    @Provides
    @Singleton
    fun provideNetworkStateProvider(@ApplicationContext context: Context): NetworkStateProvider =
        AndroidNetworkStateProvider(context)

    @Provides
    @Singleton
    @ApplicationScope
    fun provideApplicationScope(): CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Provides
    @Singleton
    fun provideAsrModelRepository(repository: FileAsrModelRepository): AsrModelRepository =
        repository
}
