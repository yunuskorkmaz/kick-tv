package com.codeoxy.kicktv.di

import com.codeoxy.kicktv.data.channels.ChannelsRepository
import com.codeoxy.kicktv.network.KickWebApi
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object RepositoryModule {

    @Provides
    @Singleton
    fun provideChannelsRepository(webApi: KickWebApi): ChannelsRepository =
        ChannelsRepository(webApi)
}
