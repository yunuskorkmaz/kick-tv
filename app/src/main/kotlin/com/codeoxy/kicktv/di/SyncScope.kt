package com.codeoxy.kicktv.di

import javax.inject.Qualifier

/** The application-lifetime scope syncs run in. See `SyncScheduler`. */
@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class SyncScope
