package com.mthtamim.nexusdownloader.core.di

import android.content.Context
import androidx.room.Room
import com.mthtamim.nexusdownloader.core.data.AppDatabase
import com.mthtamim.nexusdownloader.core.data.DownloadTaskDao
import com.mthtamim.nexusdownloader.engines.aria2.Aria2cClient
import com.mthtamim.nexusdownloader.engines.ffmpeg.FFmpegKitWrapper
import com.mthtamim.nexusdownloader.engines.nativehttp.NativeHttpDownloader
import com.mthtamim.nexusdownloader.engines.ytdlp.YtDlpAdapter
import com.mthtamim.nexusdownloader.engines.ytdlp.YtDlpAndroidAdapter
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit
import javax.inject.Qualifier
import javax.inject.Singleton

@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class ApplicationScope

@Module
@InstallIn(SingletonComponent::class)
object AppModule {

    @Provides
    @Singleton
    fun provideOkHttp(): OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        // Downloads stream for a long time: no read/write timeout.
        .readTimeout(0, TimeUnit.SECONDS)
        .writeTimeout(0, TimeUnit.SECONDS)
        .build()

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): AppDatabase =
        Room.databaseBuilder(context, AppDatabase::class.java, "nexus.db").build()

    @Provides
    fun provideDownloadTaskDao(db: AppDatabase): DownloadTaskDao = db.downloadTaskDao()

    @Provides
    @Singleton
    @ApplicationScope
    fun provideApplicationScope(): CoroutineScope =
        CoroutineScope(SupervisorJob() + Dispatchers.Default)

    @Provides
    @Singleton
    fun provideYtDlpAdapter(@ApplicationContext context: Context): YtDlpAdapter =
        YtDlpAndroidAdapter(context)

    @Provides
    @Singleton
    fun provideAria2cClient(
        @ApplicationContext context: Context,
        okHttp: OkHttpClient,
        settings: com.mthtamim.nexusdownloader.core.data.SettingsStore,
    ): Aria2cClient = Aria2cClient(context, okHttp, settings)

    @Provides
    @Singleton
    fun provideNativeHttpDownloader(okHttp: OkHttpClient): NativeHttpDownloader =
        NativeHttpDownloader(okHttp)

    @Provides
    @Singleton
    fun provideFfmpegKitWrapper(): FFmpegKitWrapper = FFmpegKitWrapper()
}
