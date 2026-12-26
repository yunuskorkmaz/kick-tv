package com.codeoxy.kicktv.di

import android.content.Context
import android.util.Log
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.preferencesDataStoreFile
import com.codeoxy.kicktv.data.categories.CategoriesRepository
import com.codeoxy.kicktv.data.channels.ChannelsRepository
import com.codeoxy.kicktv.data.chat.ChatRepository
import com.codeoxy.kicktv.data.clips.ClipsRepository
import com.codeoxy.kicktv.data.favorites.FavoritesRepository
import com.codeoxy.kicktv.data.playback.PlaybackPositionsRepository
import com.codeoxy.kicktv.data.search.SearchRepository
import com.codeoxy.kicktv.data.settings.SettingsRepository
import com.codeoxy.kicktv.data.storage.backupCorruptStore
import com.codeoxy.kicktv.data.sync.DeviceIdRepository
import com.codeoxy.kicktv.data.sync.SpaceRepository
import com.codeoxy.kicktv.data.sync.SyncApi
import com.codeoxy.kicktv.data.sync.SyncRepository
import com.codeoxy.kicktv.data.sync.SyncStampMigration
import com.codeoxy.kicktv.data.update.ApkInstaller
import com.codeoxy.kicktv.data.update.UpdateApi
import com.codeoxy.kicktv.data.update.UpdateRepository
import com.codeoxy.kicktv.data.videos.VideosRepository
import com.codeoxy.kicktv.network.KickWebApi
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object RepositoryModule {

    // Built through the factory rather than the `preferencesDataStore`
    // delegate so the sync stamp migration can be handed the same Json the
    // repositories use. The file name is unchanged, so an existing install
    // opens its existing store.
    @Provides
    @Singleton
    fun provideDataStore(
        @ApplicationContext context: Context,
        json: Json,
    ): DataStore<Preferences> = PreferenceDataStoreFactory.create(
        // Dosya bozulursa uygulama her açılışta çöküyordu. Önce yedekle,
        // sonra boş ayarla devam et.
        corruptionHandler = ReplaceFileCorruptionHandler { error ->
            val backup = backupCorruptStore(
                source = context.preferencesDataStoreFile("settings"),
                targetDir = context.getExternalFilesDir(null) ?: context.filesDir,
                timestamp = System.currentTimeMillis(),
            )
            Log.e("DataStore", "Ayar dosyası bozuk, yedeği: ${backup.path}", error)
            emptyPreferences()
        },
        migrations = listOf(SyncStampMigration(json)),
        produceFile = { context.preferencesDataStoreFile("settings") },
    )

    @Provides
    @Singleton
    fun provideChannelsRepository(webApi: KickWebApi): ChannelsRepository =
        ChannelsRepository(webApi)

    @Provides
    @Singleton
    fun provideCategoriesRepository(
        webApi: KickWebApi,
        channelsRepository: ChannelsRepository,
    ): CategoriesRepository = CategoriesRepository(webApi, channelsRepository)

    @Provides
    @Singleton
    fun provideClipsRepository(webApi: KickWebApi): ClipsRepository =
        ClipsRepository(webApi)

    @Provides
    @Singleton
    fun provideFavoritesRepository(dataStore: DataStore<Preferences>): FavoritesRepository =
        FavoritesRepository(dataStore)

    // Lives as long as the process, because a push is triggered by a screen
    // going away and must outlive the ViewModel scope being cancelled.
    // SupervisorJob so one failed sync does not take the scope with it.
    @Provides
    @Singleton
    @SyncScope
    fun provideSyncScope(): CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Provides
    @Singleton
    fun provideUpdateApi(okHttpClient: OkHttpClient, json: Json): UpdateApi =
        UpdateApi(okHttpClient, json)

    @Provides
    @Singleton
    fun provideSpaceRepository(dataStore: DataStore<Preferences>): SpaceRepository =
        SpaceRepository(dataStore)

    @Provides
    @Singleton
    fun provideSyncApi(okHttpClient: OkHttpClient): SyncApi = SyncApi(okHttpClient)

    @Provides
    @Singleton
    fun provideSyncRepository(
        space: SpaceRepository,
        api: SyncApi,
        favorites: FavoritesRepository,
        positions: PlaybackPositionsRepository,
        deviceIds: DeviceIdRepository,
        json: Json,
    ): SyncRepository = SyncRepository(space, api, favorites, positions, deviceIds, json)

    @Provides
    @Singleton
    fun provideDeviceIdRepository(dataStore: DataStore<Preferences>): DeviceIdRepository =
        DeviceIdRepository(dataStore)

    @Provides
    @Singleton
    fun provideSettingsRepository(dataStore: DataStore<Preferences>): SettingsRepository =
        SettingsRepository(dataStore)

    @Provides
    @Singleton
    fun provideSearchRepository(webApi: KickWebApi): SearchRepository =
        SearchRepository(webApi)

    @Provides
    @Singleton
    fun provideVideosRepository(webApi: KickWebApi): VideosRepository =
        VideosRepository(webApi)

    @Provides
    @Singleton
    fun providePlaybackPositionsRepository(
        dataStore: DataStore<Preferences>,
        json: Json,
    ): PlaybackPositionsRepository = PlaybackPositionsRepository(dataStore, json)

    @Provides
    @Singleton
    fun provideChatRepository(
        webApi: KickWebApi,
        okHttpClient: OkHttpClient,
        json: Json,
    ): ChatRepository = ChatRepository(webApi, okHttpClient, json)

    @Provides
    @Singleton
    fun provideUpdateRepository(
        api: UpdateApi,
        settings: SettingsRepository,
        @ApplicationContext context: Context,
    ): UpdateRepository = UpdateRepository(
        api = api,
        settings = settings,
        // Read from the package manager rather than BuildConfig so it always
        // describes the APK that is actually running.
        installedVersionName = installedVersionName(context),
    )

    @Provides
    @Singleton
    fun provideApkInstaller(
        @ApplicationContext context: Context,
        okHttpClient: OkHttpClient,
    ): ApkInstaller = ApkInstaller(context, okHttpClient)
}

private fun installedVersionName(context: Context): String =
    runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }
        .getOrNull()
        .orEmpty()
