# Kick Codeoxy — Android TV Native, Faz 1: Temel + Ana Sayfa — Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Stand up the native Android TV project (Gradle/Kotlin/Compose for TV) with a working end-to-end slice: app launches into a D-pad rail, shows a paginated live-channel grid on the Home screen, and can navigate into a Channel Profile and a basic live player (no chat/emotes yet — that's Phase 2).

**Architecture:** MVVM + Repository. Retrofit/OkHttp talk only to Kick's undocumented web endpoints (`kick.com/stream/*`, `kick.com/api/v1,v2/*`) — no credentials, no OAuth, per the design spec's decision to avoid developer-app registration. ViewModels expose `StateFlow<UiState<T>>`; Compose screens collect and render. Paging 3 drives the Home grid's infinite scroll using Kick's Laravel-style `current_page`/`next_page_url` pagination.

**Tech Stack:** Kotlin, Jetpack Compose for TV (`androidx.tv:tv-material`, `androidx.tv:tv-foundation`), Retrofit2 + OkHttp3 + kotlinx.serialization, Coil3 (Compose), Media3 (ExoPlayer) for the basic live player, Paging 3, Hilt for DI, JUnit4 + Turbine + MockWebServer for tests.

## Global Constraints

- Android TV only — no phone/tablet layouts, no touch-specific UI. `minSdk 23` (raised from an initial 21 during Task 1 — androidx.tv:tv-material/tv-foundation require API 23 minimum), `targetSdk` latest stable.
- Every screen must be fully D-pad navigable — no element that only responds to touch/click without a focus state.
- Focus indicator is border + glow only — **no scale/transform animation** (perf constraint for low-RAM TV boxes), per design spec.
- Colors are fixed tokens from the design spec: background `#0B0E0F`, surface `#14171A`, elevated surface `#1E2225`, accent `#53FC18`, accent-on-text `#0B0E0F`, text primary `#F5F5F5`, text secondary `#9BA1A6`, live-red `#FF3B30`.
- All network calls hit undocumented endpoints with no auth — **every call must fail soft**: catch, log, return empty/null, show a retry UI. This applies to all data now, not just a subset (per design spec's updated risk note), since there is no official/stable API in scope for this rewrite.
- No feature flags, no speculative abstraction for endpoints/screens not in this phase's scope.

---

## File Structure

```
app/
  settings.gradle.kts
  build.gradle.kts
  gradle/libs.versions.toml
  app/
    build.gradle.kts
    src/main/AndroidManifest.xml
    src/main/kotlin/com/codeoxy/kicktv/
      KickTvApplication.kt
      MainActivity.kt
      di/
        NetworkModule.kt
        RepositoryModule.kt
      core/
        theme/
          Color.kt
          Theme.kt
        ui/
          UiState.kt
          FocusBorderModifier.kt
      network/
        KickWebApi.kt
        dto/
          FeaturedLivestreamsResponse.kt
          ChannelDto.kt
      data/
        channels/
          ChannelsRepository.kt
          Channel.kt
      navigation/
        NavRail.kt
        KickNavHost.kt
        Destinations.kt
      feature/
        home/
          HomeScreen.kt
          HomeViewModel.kt
          LiveChannelCard.kt
          LiveChannelsPagingSource.kt
        profile/
          ProfileScreen.kt
          ProfileViewModel.kt
        player/
          LivePlayerScreen.kt
    src/test/kotlin/com/codeoxy/kicktv/
      data/channels/ChannelsRepositoryTest.kt
      feature/home/HomeViewModelTest.kt
      feature/home/LiveChannelsPagingSourceTest.kt
      feature/profile/ProfileViewModelTest.kt
```

Rationale: `network/` owns wire format (DTOs, Retrofit interfaces), `data/` owns domain repositories that map DTOs → domain models, `feature/<name>/` owns one screen's ViewModel + Composables. `core/` holds cross-cutting theme/UI helpers used by every feature. This mirrors the design spec's Repository → ViewModel → Compose flow and keeps each file single-responsibility. There is no `network/auth/` package in this phase — no credentials are used anywhere in the app.

---

## Task 1: Project scaffold (Gradle, manifest, theme tokens)

**Files:**
- Create: `app/settings.gradle.kts`
- Create: `app/build.gradle.kts`
- Create: `app/gradle/libs.versions.toml`
- Create: `app/app/build.gradle.kts`
- Create: `app/app/src/main/AndroidManifest.xml`
- Create: `app/app/src/main/kotlin/com/codeoxy/kicktv/KickTvApplication.kt`
- Create: `app/app/src/main/kotlin/com/codeoxy/kicktv/MainActivity.kt`
- Create: `app/app/src/main/kotlin/com/codeoxy/kicktv/core/theme/Color.kt`
- Create: `app/app/src/main/kotlin/com/codeoxy/kicktv/core/theme/Theme.kt`
- Create: `app/app/src/main/res/values/strings.xml`

**Interfaces:**
- Produces: `KickTheme` composable (wraps `MaterialTheme` for `androidx.tv.material3`) used by every screen from Task 4 onward.
- Produces: color tokens `KickColors.Background`, `.Surface`, `.SurfaceElevated`, `.Accent`, `.AccentText`, `.TextPrimary`, `.TextSecondary`, `.Live`.

- [ ] **Step 1: Initialize git repo**

```bash
cd "D:\Code\kick-codeoxy-native\app"
git init
```

Confirm `D:\Code\kick-codeoxy-native\app` does not already contain a `.git` — if `git init` reports "Reinitialized", stop and check with the user before continuing (means a repo already existed there).

- [ ] **Step 2: Write `gradle/libs.versions.toml`**

```toml
[versions]
agp = "8.7.2"
kotlin = "2.0.21"
composeBom = "2024.12.01"
tvMaterial = "1.0.0"
tvFoundation = "1.0.0"
retrofit = "2.11.0"
okhttp = "4.12.0"
kotlinxSerialization = "1.7.3"
coilCompose = "3.0.4"
media3 = "1.5.0"
hilt = "2.53.1"
pagingCompose = "3.3.4"
lifecycleViewmodelCompose = "2.8.7"
junit = "4.13.2"
mockwebserver = "4.12.0"
turbine = "1.2.0"
coroutinesTest = "1.9.0"
mockk = "1.13.13"

[libraries]
androidx-tv-material = { module = "androidx.tv:tv-material", version.ref = "tvMaterial" }
androidx-tv-foundation = { module = "androidx.tv:tv-foundation", version.ref = "tvFoundation" }
retrofit-core = { module = "com.squareup.retrofit2:retrofit", version.ref = "retrofit" }
retrofit-kotlinx-serialization = { module = "com.jakewharton.retrofit:retrofit2-kotlinx-serialization-converter", version = "1.0.0" }
okhttp-core = { module = "com.squareup.okhttp3:okhttp", version.ref = "okhttp" }
okhttp-logging = { module = "com.squareup.okhttp3:logging-interceptor", version.ref = "okhttp" }
kotlinx-serialization-json = { module = "org.jetbrains.kotlinx:kotlinx-serialization-json", version.ref = "kotlinxSerialization" }
coil-compose = { module = "io.coil-kt.coil3:coil-compose", version.ref = "coilCompose" }
coil-network-okhttp = { module = "io.coil-kt.coil3:coil-network-okhttp", version.ref = "coilCompose" }
media3-exoplayer = { module = "androidx.media3:media3-exoplayer", version.ref = "media3" }
media3-exoplayer-hls = { module = "androidx.media3:media3-exoplayer-hls", version.ref = "media3" }
media3-ui = { module = "androidx.media3:media3-ui", version.ref = "media3" }
hilt-android = { module = "com.google.dagger:hilt-android", version.ref = "hilt" }
hilt-compiler = { module = "com.google.dagger:hilt-android-compiler", version.ref = "hilt" }
hilt-navigation-compose = { module = "androidx.hilt:hilt-navigation-compose", version = "1.2.0" }
paging-runtime = { module = "androidx.paging:paging-runtime", version.ref = "pagingCompose" }
paging-compose = { module = "androidx.paging:paging-compose", version.ref = "pagingCompose" }
paging-testing = { module = "androidx.paging:paging-testing", version.ref = "pagingCompose" }
lifecycle-viewmodel-compose = { module = "androidx.lifecycle:lifecycle-viewmodel-compose", version.ref = "lifecycleViewmodelCompose" }
junit = { module = "junit:junit", version.ref = "junit" }
mockwebserver = { module = "com.squareup.okhttp3:mockwebserver", version.ref = "mockwebserver" }
turbine = { module = "app.cash.turbine:turbine", version.ref = "turbine" }
kotlinx-coroutines-test = { module = "org.jetbrains.kotlinx:kotlinx-coroutines-test", version.ref = "coroutinesTest" }
mockk = { module = "io.mockk:mockk", version.ref = "mockk" }

[plugins]
android-application = { id = "com.android.application", version.ref = "agp" }
kotlin-android = { id = "org.jetbrains.kotlin.android", version.ref = "kotlin" }
kotlin-serialization = { id = "org.jetbrains.kotlin.plugin.serialization", version.ref = "kotlin" }
compose-compiler = { id = "org.jetbrains.kotlin.plugin.compose", version.ref = "kotlin" }
hilt = { id = "com.google.dagger.hilt.android", version.ref = "hilt" }
```

- [ ] **Step 3: Write `settings.gradle.kts`**

```kotlin
pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}
rootProject.name = "kicktv"
include(":app")
```

- [ ] **Step 4: Write root `build.gradle.kts`**

```kotlin
plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.android) apply false
    alias(libs.plugins.kotlin.serialization) apply false
    alias(libs.plugins.compose.compiler) apply false
    alias(libs.plugins.hilt) apply false
}
```

- [ ] **Step 5: Write `app/app/build.gradle.kts`**

```kotlin
plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.compose.compiler)
    alias(libs.plugins.hilt)
    kotlin("kapt")
}

android {
    namespace = "com.codeoxy.kicktv"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.codeoxy.kicktv"
        minSdk = 21
        targetSdk = 35
        versionCode = 1
        versionName = "1.0.0"
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }

    buildFeatures {
        compose = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
    }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:${libs.versions.composeBom.get()}"))
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation(libs.androidx.tv.material)
    implementation(libs.androidx.tv.foundation)
    implementation(libs.lifecycle.viewmodel.compose)

    implementation(libs.retrofit.core)
    implementation(libs.retrofit.kotlinx.serialization)
    implementation(libs.okhttp.core)
    implementation(libs.okhttp.logging)
    implementation(libs.kotlinx.serialization.json)

    implementation(libs.coil.compose)
    implementation(libs.coil.network.okhttp)

    implementation(libs.media3.exoplayer)
    implementation(libs.media3.exoplayer.hls)
    implementation(libs.media3.ui)

    implementation(libs.paging.runtime)
    implementation(libs.paging.compose)

    implementation(libs.hilt.android)
    implementation(libs.hilt.navigation.compose)
    kapt(libs.hilt.compiler)

    implementation("androidx.navigation:navigation-compose:2.8.4")

    testImplementation(libs.junit)
    testImplementation(libs.mockwebserver)
    testImplementation(libs.turbine)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.mockk)
    testImplementation(libs.paging.testing)
}
```

- [ ] **Step 6: Write `AndroidManifest.xml`**

```xml
<manifest xmlns:android="http://schemas.android.com/apk/res/android">

    <uses-permission android:name="android.permission.INTERNET" />
    <uses-feature android:name="android.software.leanback" android:required="true" />
    <uses-feature android:name="android.hardware.touchscreen" android:required="false" />

    <application
        android:name=".KickTvApplication"
        android:banner="@mipmap/ic_launcher"
        android:icon="@mipmap/ic_launcher"
        android:label="@string/app_name"
        android:theme="@android:style/Theme.NoTitleBar.Fullscreen">
        <activity
            android:name=".MainActivity"
            android:exported="true"
            android:launchMode="singleTop"
            android:screenOrientation="landscape">
            <intent-filter>
                <action android:name="android.intent.action.MAIN" />
                <category android:name="android.intent.category.LAUNCHER" />
                <category android:name="android.intent.category.LEANBACK_LAUNCHER" />
            </intent-filter>
        </activity>
    </application>
</manifest>
```

- [ ] **Step 7: Write `strings.xml`**

```xml
<resources>
    <string name="app_name">Kick Codeoxy</string>
</resources>
```

- [ ] **Step 8: Write `core/theme/Color.kt`**

```kotlin
package com.codeoxy.kicktv.core.theme

import androidx.compose.ui.graphics.Color

object KickColors {
    val Background = Color(0xFF0B0E0F)
    val Surface = Color(0xFF14171A)
    val SurfaceElevated = Color(0xFF1E2225)
    val Accent = Color(0xFF53FC18)
    val AccentText = Color(0xFF0B0E0F)
    val TextPrimary = Color(0xFFF5F5F5)
    val TextSecondary = Color(0xFF9BA1A6)
    val Live = Color(0xFFFF3B30)
}
```

- [ ] **Step 9: Write `core/theme/Theme.kt`**

```kotlin
package com.codeoxy.kicktv.core.theme

import androidx.compose.runtime.Composable
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.darkColorScheme

private val KickColorScheme = darkColorScheme(
    background = KickColors.Background,
    surface = KickColors.Surface,
    primary = KickColors.Accent,
    onPrimary = KickColors.AccentText,
    onSurface = KickColors.TextPrimary,
)

@Composable
fun KickTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = KickColorScheme,
        content = content,
    )
}
```

- [ ] **Step 10: Write `KickTvApplication.kt`**

```kotlin
package com.codeoxy.kicktv

import android.app.Application
import dagger.hilt.android.HiltAndroidApp

@HiltAndroidApp
class KickTvApplication : Application()
```

- [ ] **Step 11: Write `MainActivity.kt` (empty scaffold, replaced in Task 6)**

```kotlin
package com.codeoxy.kicktv

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import com.codeoxy.kicktv.core.theme.KickColors
import com.codeoxy.kicktv.core.theme.KickTheme
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            KickTheme {
                Box(Modifier.fillMaxSize().background(KickColors.Background))
            }
        }
    }
}
```

- [ ] **Step 12: Build to verify scaffold compiles**

Run: `cd "D:\Code\kick-codeoxy-native\app" && ./gradlew.bat :app:assembleDebug`

If `gradlew.bat` doesn't exist yet, generate the wrapper first: `gradle wrapper --gradle-version 8.10.2` (requires a system Gradle install), then re-run the assemble command.

Expected: `BUILD SUCCESSFUL`

- [ ] **Step 13: Commit**

```bash
cd "D:\Code\kick-codeoxy-native\app"
git add .
git commit -m "Scaffold Android TV project with Compose for TV, Hilt, theme tokens"
```

---

## Task 2: Network layer — DTOs and Retrofit client for Kick's web endpoints

**Files:**
- Create: `app/app/src/main/kotlin/com/codeoxy/kicktv/network/dto/FeaturedLivestreamsResponse.kt`
- Create: `app/app/src/main/kotlin/com/codeoxy/kicktv/network/dto/ChannelDto.kt`
- Create: `app/app/src/main/kotlin/com/codeoxy/kicktv/network/KickWebApi.kt`
- Create: `app/app/src/main/kotlin/com/codeoxy/kicktv/di/NetworkModule.kt`

**Interfaces:**
- Consumes: nothing (leaf component — no credentials anywhere in this app)
- Produces: `KickWebApi.getFeaturedLivestreams(lang: String, page: Int): FeaturedLivestreamsResponse`, `KickWebApi.getChannel(slug: String): ChannelDto`, injectable via Hilt — used by `ChannelsRepository` (Task 3).

DTOs model only the fields the design spec's screens need — not the full Kick response shape, per YAGNI. `FeaturedLivestreamsResponse` mirrors the Laravel-style pagination the old Flutter app already consumed successfully at `kick.com/stream/featured-livestreams/{lang}` (`current_page`, `data`, `next_page_url`), per the design spec.

- [ ] **Step 1: Write `FeaturedLivestreamsResponse.kt`**

```kotlin
package com.codeoxy.kicktv.network.dto

import kotlinx.serialization.Serializable

@Serializable
data class FeaturedLivestreamsResponse(
    val current_page: Int,
    val data: List<LivestreamDto> = emptyList(),
    val next_page_url: String? = null,
)

@Serializable
data class LivestreamDto(
    val slug: String,
    val session_title: String,
    val viewer_count: Int,
    val thumbnail: ThumbnailDto? = null,
    val categories: List<CategoryDto> = emptyList(),
    val channel: ChannelSummaryDto? = null,
)

@Serializable
data class ThumbnailDto(
    val src: String? = null,
)

@Serializable
data class CategoryDto(
    val name: String,
)

@Serializable
data class ChannelSummaryDto(
    val slug: String? = null,
    val user: ChannelUserDto? = null,
)
```

- [ ] **Step 2: Write `ChannelDto.kt`**

```kotlin
package com.codeoxy.kicktv.network.dto

import kotlinx.serialization.Serializable

@Serializable
data class ChannelDto(
    val slug: String,
    val playback_url: String? = null,
    val followers_count: Int = 0,
    val user: ChannelUserDto? = null,
    val banner_image: BannerImageDto? = null,
    val livestream: LivestreamStatusDto? = null,
)

@Serializable
data class ChannelUserDto(
    val username: String,
    val profile_pic: String? = null,
)

@Serializable
data class BannerImageDto(
    val url: String? = null,
)

@Serializable
data class LivestreamStatusDto(
    val is_live: Boolean = false,
    val viewer_count: Int = 0,
    val session_title: String? = null,
)
```

- [ ] **Step 3: Write `KickWebApi.kt`**

```kotlin
package com.codeoxy.kicktv.network

import com.codeoxy.kicktv.network.dto.ChannelDto
import com.codeoxy.kicktv.network.dto.FeaturedLivestreamsResponse
import retrofit2.http.GET
import retrofit2.http.Path
import retrofit2.http.Query

interface KickWebApi {
    @GET("stream/featured-livestreams/{lang}")
    suspend fun getFeaturedLivestreams(
        @Path("lang") lang: String = "tr",
        @Query("page") page: Int = 1,
    ): FeaturedLivestreamsResponse

    @GET("api/v1/channels/{slug}")
    suspend fun getChannel(@Path("slug") slug: String): ChannelDto
}
```

- [ ] **Step 4: Write `NetworkModule.kt`**

```kotlin
package com.codeoxy.kicktv.di

import com.codeoxy.kicktv.network.KickWebApi
import com.jakewharton.retrofit2.converter.kotlinx.serialization.asConverterFactory
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import javax.inject.Singleton

private const val WEB_BASE_URL = "https://kick.com/"

@Module
@InstallIn(SingletonComponent::class)
object NetworkModule {

    @Provides
    @Singleton
    fun provideOkHttpClient(): OkHttpClient =
        OkHttpClient.Builder()
            .addInterceptor(HttpLoggingInterceptor().apply { level = HttpLoggingInterceptor.Level.BASIC })
            .build()

    private val json = Json { ignoreUnknownKeys = true }

    @Provides
    @Singleton
    fun provideKickWebApi(client: OkHttpClient): KickWebApi =
        Retrofit.Builder()
            .baseUrl(WEB_BASE_URL)
            .client(client)
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build()
            .create(KickWebApi::class.java)
}
```

- [ ] **Step 5: Verify compile**

Run: `cd "D:\Code\kick-codeoxy-native\app" && ./gradlew.bat :app:compileDebugKotlin`
Expected: `BUILD SUCCESSFUL`

- [ ] **Step 6: Commit**

```bash
cd "D:\Code\kick-codeoxy-native\app"
git add app/src/main/kotlin/com/codeoxy/kicktv/network app/src/main/kotlin/com/codeoxy/kicktv/di
git commit -m "Add Retrofit client and DTOs for Kick's undocumented web endpoints"
```

---

## Task 3: Channels repository + domain model

**Files:**
- Create: `app/app/src/main/kotlin/com/codeoxy/kicktv/data/channels/Channel.kt`
- Create: `app/app/src/main/kotlin/com/codeoxy/kicktv/data/channels/ChannelsRepository.kt`
- Create: `app/app/src/main/kotlin/com/codeoxy/kicktv/di/RepositoryModule.kt`
- Test: `app/app/src/test/kotlin/com/codeoxy/kicktv/data/channels/ChannelsRepositoryTest.kt`

**Interfaces:**
- Consumes: `KickWebApi` (Task 2)
- Produces:
  - `data class LiveChannel(val slug: String, val title: String, val viewerCount: Int, val thumbnailUrl: String?, val categoryName: String?, val broadcasterName: String, val broadcasterAvatarUrl: String?)`
  - `data class ChannelDetail(val slug: String, val username: String, val avatarUrl: String?, val bannerUrl: String?, val followersCount: Int, val isLive: Boolean, val liveViewerCount: Int, val liveTitle: String?, val playbackUrl: String?)`
  - `class ChannelsRepository { suspend fun getFeaturedLivestreams(page: Int): LivestreamsPage; suspend fun getChannelDetail(slug: String): ChannelDetail? }`
  - `data class LivestreamsPage(val channels: List<LiveChannel>, val currentPage: Int, val hasNextPage: Boolean)`
  - Used by `HomeViewModel`/`LiveChannelsPagingSource` and `ProfileViewModel` (Tasks 4–6).

Both repository methods fail soft (catch, log, return an empty page / `null`) since every endpoint in this app is undocumented and unauthenticated, per the Global Constraints.

- [ ] **Step 1: Write the failing test**

```kotlin
package com.codeoxy.kicktv.data.channels

import com.codeoxy.kicktv.network.KickWebApi
import com.codeoxy.kicktv.network.dto.CategoryDto
import com.codeoxy.kicktv.network.dto.ChannelDto
import com.codeoxy.kicktv.network.dto.ChannelSummaryDto
import com.codeoxy.kicktv.network.dto.ChannelUserDto
import com.codeoxy.kicktv.network.dto.FeaturedLivestreamsResponse
import com.codeoxy.kicktv.network.dto.LivestreamDto
import com.codeoxy.kicktv.network.dto.ThumbnailDto
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private class FakeWebApi(
    private val livestreamsResponse: FeaturedLivestreamsResponse? = null,
    private val channelDto: ChannelDto? = null,
    private val throwOnLivestreams: Boolean = false,
    private val throwOnChannel: Boolean = false,
) : KickWebApi {
    override suspend fun getFeaturedLivestreams(lang: String, page: Int): FeaturedLivestreamsResponse {
        if (throwOnLivestreams) throw java.io.IOException("boom")
        return livestreamsResponse!!
    }

    override suspend fun getChannel(slug: String): ChannelDto {
        if (throwOnChannel) throw java.io.IOException("boom")
        return channelDto!!
    }
}

class ChannelsRepositoryTest {

    @Test
    fun `maps featured livestreams DTO into domain LiveChannel list`() = runTest {
        val dto = FeaturedLivestreamsResponse(
            current_page = 1,
            data = listOf(
                LivestreamDto(
                    slug = "elraenn",
                    session_title = "Ranked climb",
                    viewer_count = 1800,
                    thumbnail = ThumbnailDto(src = "https://img/thumb.jpg"),
                    categories = listOf(CategoryDto(name = "Valorant")),
                    channel = ChannelSummaryDto(slug = "elraenn", user = ChannelUserDto(username = "elraenn", profile_pic = "https://img/avatar.jpg")),
                )
            ),
            next_page_url = "https://kick.com/stream/featured-livestreams/tr?page=2",
        )
        val repo = ChannelsRepository(FakeWebApi(livestreamsResponse = dto))

        val page = repo.getFeaturedLivestreams(page = 1)

        assertEquals(1, page.channels.size)
        val channel = page.channels.first()
        assertEquals("elraenn", channel.slug)
        assertEquals("Ranked climb", channel.title)
        assertEquals(1800, channel.viewerCount)
        assertEquals("Valorant", channel.categoryName)
        assertEquals("elraenn", channel.broadcasterName)
        assertTrue(page.hasNextPage)
    }

    @Test
    fun `hasNextPage is false when next_page_url is null`() = runTest {
        val dto = FeaturedLivestreamsResponse(current_page = 3, data = emptyList(), next_page_url = null)
        val repo = ChannelsRepository(FakeWebApi(livestreamsResponse = dto))

        val page = repo.getFeaturedLivestreams(page = 3)

        assertFalse(page.hasNextPage)
    }

    @Test
    fun `getFeaturedLivestreams returns empty page when endpoint throws`() = runTest {
        val repo = ChannelsRepository(FakeWebApi(throwOnLivestreams = true))

        val page = repo.getFeaturedLivestreams(page = 1)

        assertTrue(page.channels.isEmpty())
        assertFalse(page.hasNextPage)
    }

    @Test
    fun `getChannelDetail returns null when endpoint throws`() = runTest {
        val repo = ChannelsRepository(FakeWebApi(throwOnChannel = true))

        val result = repo.getChannelDetail("elraenn")

        assertNull(result)
    }

    @Test
    fun `getChannelDetail maps DTO into domain ChannelDetail`() = runTest {
        val dto = ChannelDto(
            slug = "elraenn",
            playback_url = "https://stream/playlist.m3u8",
            followers_count = 412000,
            user = ChannelUserDto(username = "elraenn", profile_pic = "https://img/avatar.jpg"),
        )
        val repo = ChannelsRepository(FakeWebApi(channelDto = dto))

        val result = repo.getChannelDetail("elraenn")

        assertEquals("elraenn", result?.username)
        assertEquals(412000, result?.followersCount)
        assertEquals("https://stream/playlist.m3u8", result?.playbackUrl)
    }
}
```

- [ ] **Step 2: Run test to verify it fails**

Run: `cd "D:\Code\kick-codeoxy-native\app" && ./gradlew.bat :app:testDebugUnitTest --tests "com.codeoxy.kicktv.data.channels.ChannelsRepositoryTest"`
Expected: FAIL — `ChannelsRepository`, `LiveChannel`, `ChannelDetail`, `LivestreamsPage` unresolved

- [ ] **Step 3: Write `Channel.kt`**

```kotlin
package com.codeoxy.kicktv.data.channels

data class LiveChannel(
    val slug: String,
    val title: String,
    val viewerCount: Int,
    val thumbnailUrl: String?,
    val categoryName: String?,
    val broadcasterName: String,
    val broadcasterAvatarUrl: String?,
)

data class ChannelDetail(
    val slug: String,
    val username: String,
    val avatarUrl: String?,
    val bannerUrl: String?,
    val followersCount: Int,
    val isLive: Boolean,
    val liveViewerCount: Int,
    val liveTitle: String?,
    val playbackUrl: String?,
)

data class LivestreamsPage(
    val channels: List<LiveChannel>,
    val currentPage: Int,
    val hasNextPage: Boolean,
)
```

- [ ] **Step 4: Write `ChannelsRepository.kt`**

```kotlin
package com.codeoxy.kicktv.data.channels

import android.util.Log
import com.codeoxy.kicktv.network.KickWebApi
import com.codeoxy.kicktv.network.dto.ChannelDto
import com.codeoxy.kicktv.network.dto.LivestreamDto
import javax.inject.Inject

class ChannelsRepository @Inject constructor(
    private val webApi: KickWebApi,
) {
    suspend fun getFeaturedLivestreams(page: Int): LivestreamsPage = try {
        val response = webApi.getFeaturedLivestreams(page = page)
        LivestreamsPage(
            channels = response.data.map { it.toDomain() },
            currentPage = response.current_page,
            hasNextPage = response.next_page_url != null,
        )
    } catch (e: Exception) {
        Log.w("ChannelsRepository", "Failed to load featured livestreams page $page", e)
        LivestreamsPage(channels = emptyList(), currentPage = page, hasNextPage = false)
    }

    suspend fun getChannelDetail(slug: String): ChannelDetail? = try {
        webApi.getChannel(slug).toDomain()
    } catch (e: Exception) {
        Log.w("ChannelsRepository", "Failed to load channel detail for $slug", e)
        null
    }
}

private fun LivestreamDto.toDomain() = LiveChannel(
    slug = channel?.slug ?: slug,
    title = session_title,
    viewerCount = viewer_count,
    thumbnailUrl = thumbnail?.src,
    categoryName = categories.firstOrNull()?.name,
    broadcasterName = channel?.user?.username ?: slug,
    broadcasterAvatarUrl = channel?.user?.profile_pic,
)

private fun ChannelDto.toDomain() = ChannelDetail(
    slug = slug,
    username = user?.username ?: slug,
    avatarUrl = user?.profile_pic,
    bannerUrl = banner_image?.url,
    followersCount = followers_count,
    isLive = livestream?.is_live ?: false,
    liveViewerCount = livestream?.viewer_count ?: 0,
    liveTitle = livestream?.session_title,
    playbackUrl = playback_url,
)
```

- [ ] **Step 5: Write `RepositoryModule.kt`**

```kotlin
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
```

- [ ] **Step 6: Run test to verify it passes**

Run: `cd "D:\Code\kick-codeoxy-native\app" && ./gradlew.bat :app:testDebugUnitTest --tests "com.codeoxy.kicktv.data.channels.ChannelsRepositoryTest"`
Expected: PASS (5 tests)

- [ ] **Step 7: Commit**

```bash
cd "D:\Code\kick-codeoxy-native\app"
git add app/src/main/kotlin/com/codeoxy/kicktv/data app/src/main/kotlin/com/codeoxy/kicktv/di/RepositoryModule.kt app/src/test/kotlin/com/codeoxy/kicktv/data
git commit -m "Add ChannelsRepository mapping DTOs to domain models, fail-soft on all calls"
```

---

## Task 4: Home screen paging source + ViewModel

**Files:**
- Create: `app/app/src/main/kotlin/com/codeoxy/kicktv/feature/home/LiveChannelsPagingSource.kt`
- Create: `app/app/src/main/kotlin/com/codeoxy/kicktv/feature/home/HomeViewModel.kt`
- Create: `app/app/src/main/kotlin/com/codeoxy/kicktv/core/ui/UiState.kt`
- Test: `app/app/src/test/kotlin/com/codeoxy/kicktv/feature/home/LiveChannelsPagingSourceTest.kt`
- Test: `app/app/src/test/kotlin/com/codeoxy/kicktv/feature/home/HomeViewModelTest.kt`

**Interfaces:**
- Consumes: `ChannelsRepository.getFeaturedLivestreams` (Task 3)
- Produces:
  - `sealed interface UiState<out T> { data object Loading; data class Success<T>(val data: T); data class Error(val message: String) }` — reused by every ViewModel in later tasks/phases.
  - `class LiveChannelsPagingSource(repository: ChannelsRepository) : PagingSource<Int, LiveChannel>()` — keyed by **page number** (`Int`), matching Kick's Laravel-style `current_page` pagination from Task 2/3 exactly (no synthetic cursor needed).
  - `class HomeViewModel(repository: ChannelsRepository) : ViewModel() { val liveChannels: Flow<PagingData<LiveChannel>> }`

- [ ] **Step 1: Write `UiState.kt`**

```kotlin
package com.codeoxy.kicktv.core.ui

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}
```

- [ ] **Step 2: Write the failing test for the paging source**

```kotlin
package com.codeoxy.kicktv.feature.home

import androidx.paging.PagingSource
import com.codeoxy.kicktv.data.channels.ChannelsRepository
import com.codeoxy.kicktv.data.channels.LiveChannel
import com.codeoxy.kicktv.data.channels.LivestreamsPage
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LiveChannelsPagingSourceTest {

    private fun channel(n: Int) = LiveChannel(
        slug = "streamer$n",
        title = "Title $n",
        viewerCount = n,
        thumbnailUrl = null,
        categoryName = "Just Chatting",
        broadcasterName = "streamer$n",
        broadcasterAvatarUrl = null,
    )

    @Test
    fun `load returns Page keyed by next page number when hasNextPage is true`() = runTest {
        val repository = mockk<ChannelsRepository>()
        coEvery { repository.getFeaturedLivestreams(page = 1) } returns
            LivestreamsPage(channels = (1..5).map { channel(it) }, currentPage = 1, hasNextPage = true)

        val source = LiveChannelsPagingSource(repository)

        val result = source.load(
            PagingSource.LoadParams.Refresh(key = null, loadSize = 5, placeholdersEnabled = false)
        )

        assertTrue(result is PagingSource.LoadResult.Page)
        val page = result as PagingSource.LoadResult.Page
        assertEquals(5, page.data.size)
        assertEquals("streamer1", page.data.first().slug)
        assertEquals(2, page.nextKey)
    }

    @Test
    fun `load returns Page with null nextKey when hasNextPage is false`() = runTest {
        val repository = mockk<ChannelsRepository>()
        coEvery { repository.getFeaturedLivestreams(page = 3) } returns
            LivestreamsPage(channels = listOf(channel(1)), currentPage = 3, hasNextPage = false)

        val source = LiveChannelsPagingSource(repository)

        val result = source.load(
            PagingSource.LoadParams.Append(key = 3, loadSize = 5, placeholdersEnabled = false)
        )

        assertTrue(result is PagingSource.LoadResult.Page)
        assertEquals(null, (result as PagingSource.LoadResult.Page).nextKey)
    }

    @Test
    fun `load returns Error result when repository throws`() = runTest {
        val repository = mockk<ChannelsRepository>()
        coEvery { repository.getFeaturedLivestreams(any()) } throws java.io.IOException("network down")

        val source = LiveChannelsPagingSource(repository)

        val result = source.load(
            PagingSource.LoadParams.Refresh(key = null, loadSize = 5, placeholdersEnabled = false)
        )

        assertTrue(result is PagingSource.LoadResult.Error)
    }
}
```

- [ ] **Step 3: Run test to verify it fails**

Run: `cd "D:\Code\kick-codeoxy-native\app" && ./gradlew.bat :app:testDebugUnitTest --tests "com.codeoxy.kicktv.feature.home.LiveChannelsPagingSourceTest"`
Expected: FAIL — `LiveChannelsPagingSource` unresolved

- [ ] **Step 4: Write `LiveChannelsPagingSource.kt`**

```kotlin
package com.codeoxy.kicktv.feature.home

import androidx.paging.PagingSource
import androidx.paging.PagingState
import com.codeoxy.kicktv.data.channels.ChannelsRepository
import com.codeoxy.kicktv.data.channels.LiveChannel

class LiveChannelsPagingSource(
    private val repository: ChannelsRepository,
) : PagingSource<Int, LiveChannel>() {

    override suspend fun load(params: LoadParams<Int>): LoadResult<Int, LiveChannel> {
        val page = params.key ?: 1
        return try {
            val result = repository.getFeaturedLivestreams(page = page)
            LoadResult.Page(
                data = result.channels,
                prevKey = if (page > 1) page - 1 else null,
                nextKey = if (result.hasNextPage) page + 1 else null,
            )
        } catch (e: Exception) {
            LoadResult.Error(e)
        }
    }

    override fun getRefreshKey(state: PagingState<Int, LiveChannel>): Int? = null
}
```

Note: `ChannelsRepository.getFeaturedLivestreams` already fails soft internally (Task 3), so the `try/catch` here only guards against exceptions Paging itself might raise around the call — `getFeaturedLivestreams` realistically never throws, but the catch keeps this source defensive without relying on that internal detail.

- [ ] **Step 5: Run test to verify it passes**

Run: `cd "D:\Code\kick-codeoxy-native\app" && ./gradlew.bat :app:testDebugUnitTest --tests "com.codeoxy.kicktv.feature.home.LiveChannelsPagingSourceTest"`
Expected: PASS (3 tests)

- [ ] **Step 6: Write the failing test for HomeViewModel**

```kotlin
package com.codeoxy.kicktv.feature.home

import androidx.paging.testing.asSnapshot
import com.codeoxy.kicktv.data.channels.ChannelsRepository
import com.codeoxy.kicktv.data.channels.LiveChannel
import com.codeoxy.kicktv.data.channels.LivestreamsPage
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class HomeViewModelTest {

    @Test
    fun `liveChannels flow emits repository data`() = runTest {
        val repository = mockk<ChannelsRepository>()
        coEvery { repository.getFeaturedLivestreams(page = 1) } returns
            LivestreamsPage(
                channels = listOf(
                    LiveChannel("a", "Title A", 100, null, "IRL", "a", null),
                    LiveChannel("b", "Title B", 200, null, "Valorant", "b", null),
                ),
                currentPage = 1,
                hasNextPage = false,
            )

        val viewModel = HomeViewModel(repository)

        val snapshot = viewModel.liveChannels.asSnapshot()

        assertEquals(2, snapshot.size)
        assertEquals("a", snapshot.first().slug)
    }
}
```

- [ ] **Step 7: Run test to verify it fails**

Run: `cd "D:\Code\kick-codeoxy-native\app" && ./gradlew.bat :app:testDebugUnitTest --tests "com.codeoxy.kicktv.feature.home.HomeViewModelTest"`
Expected: FAIL — `HomeViewModel` unresolved

- [ ] **Step 8: Write `HomeViewModel.kt`**

```kotlin
package com.codeoxy.kicktv.feature.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.PagingData
import androidx.paging.cachedIn
import com.codeoxy.kicktv.data.channels.ChannelsRepository
import com.codeoxy.kicktv.data.channels.LiveChannel
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val repository: ChannelsRepository,
) : ViewModel() {

    val liveChannels: Flow<PagingData<LiveChannel>> = Pager(
        config = PagingConfig(pageSize = 20, enablePlaceholders = false),
        pagingSourceFactory = { LiveChannelsPagingSource(repository) },
    ).flow.cachedIn(viewModelScope)
}
```

- [ ] **Step 9: Run test to verify it passes**

Run: `cd "D:\Code\kick-codeoxy-native\app" && ./gradlew.bat :app:testDebugUnitTest --tests "com.codeoxy.kicktv.feature.home.HomeViewModelTest"`
Expected: PASS (1 test)

- [ ] **Step 10: Commit**

```bash
cd "D:\Code\kick-codeoxy-native\app"
git add app/src/main/kotlin/com/codeoxy/kicktv/feature/home app/src/main/kotlin/com/codeoxy/kicktv/core/ui app/src/test/kotlin/com/codeoxy/kicktv/feature/home
git commit -m "Add Home screen paging source and ViewModel, keyed by Kick's page-number pagination"
```

---

## Task 5: Home screen UI — card, grid, focus behavior

**Files:**
- Create: `app/app/src/main/kotlin/com/codeoxy/kicktv/core/ui/FocusBorderModifier.kt`
- Create: `app/app/src/main/kotlin/com/codeoxy/kicktv/feature/home/LiveChannelCard.kt`
- Create: `app/app/src/main/kotlin/com/codeoxy/kicktv/feature/home/HomeScreen.kt`

**Interfaces:**
- Consumes: `HomeViewModel.liveChannels` (Task 4), `KickTheme`/`KickColors` (Task 1)
- Produces: `@Composable fun HomeScreen(onChannelClick: (String) -> Unit)`, `@Composable fun LiveChannelCard(channel: LiveChannel, onClick: () -> Unit, modifier: Modifier)`, `Modifier.focusBorder()` — reused by Categories/Favorites/Search grids in later phases.

This task is UI-only; no new unit tests (Compose UI is verified via the manual run in Task 7's Step 5).

- [ ] **Step 1: Write `FocusBorderModifier.kt`**

```kotlin
package com.codeoxy.kicktv.core.ui

import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.codeoxy.kicktv.core.theme.KickColors

/**
 * Border + glow focus indicator. No scale transform — kept cheap for low-RAM TV boxes.
 */
@Composable
fun Modifier.focusBorder(
    cornerRadius: Dp = 8.dp,
    interactionSource: MutableInteractionSource = remember { MutableInteractionSource() },
): Modifier {
    val isFocused by interactionSource.collectIsFocusedAsState()
    return this
        .drawBehind {
            if (isFocused) {
                drawRoundRect(
                    color = KickColors.Accent.copy(alpha = 0.25f),
                    cornerRadius = CornerRadius(cornerRadius.toPx() + 4f),
                    style = Stroke(width = 8f),
                )
            }
        }
        .border(
            width = 2.dp,
            color = if (isFocused) KickColors.Accent else Color.Transparent,
            shape = RoundedCornerShape(cornerRadius),
        )
}
```

- [ ] **Step 2: Write `LiveChannelCard.kt`**

```kotlin
package com.codeoxy.kicktv.feature.home

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import com.codeoxy.kicktv.core.theme.KickColors
import com.codeoxy.kicktv.core.ui.focusBorder
import com.codeoxy.kicktv.data.channels.LiveChannel

@Composable
fun LiveChannelCard(
    channel: LiveChannel,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interactionSource = remember { MutableInteractionSource() }
    Column(
        modifier = modifier
            .clickable(interactionSource = interactionSource, indication = null, onClick = onClick)
            .focusBorder(interactionSource = interactionSource)
            .background(KickColors.Surface, RoundedCornerShape(8.dp)),
    ) {
        Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f)) {
            AsyncImage(
                model = channel.thumbnailUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f),
            )
            Row(
                Modifier.fillMaxWidth().padding(5.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Badge(text = "CANLI", background = KickColors.Accent, textColor = KickColors.AccentText)
                Badge(text = "● ${channel.viewerCount}", background = Color.Black.copy(alpha = 0.65f), textColor = KickColors.TextPrimary)
            }
        }
        Row(Modifier.padding(8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            AsyncImage(
                model = channel.broadcasterAvatarUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.aspectRatio(1f).clip(CircleShape).padding(top = 1.dp),
            )
            Column {
                Text(channel.broadcasterName, color = KickColors.TextPrimary, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(channel.title, color = KickColors.TextPrimary, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                channel.categoryName?.let {
                    Text(it, color = KickColors.Accent, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

@Composable
private fun Badge(text: String, background: Color, textColor: Color) {
    Box(
        Modifier
            .background(background, RoundedCornerShape(3.dp))
            .padding(horizontal = 5.dp, vertical = 1.dp),
    ) {
        Text(text, color = textColor, fontSize = 9.sp)
    }
}
```

- [ ] **Step 3: Write `HomeScreen.kt`**

```kotlin
package com.codeoxy.kicktv.feature.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.paging.compose.collectAsLazyPagingItems
import com.codeoxy.kicktv.core.theme.KickColors

@Composable
fun HomeScreen(
    onChannelClick: (String) -> Unit,
    viewModel: HomeViewModel = hiltViewModel(),
) {
    val channels = viewModel.liveChannels.collectAsLazyPagingItems()

    LazyVerticalGrid(
        columns = GridCells.Fixed(5),
        modifier = Modifier.fillMaxSize().background(KickColors.Background).padding(16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(channels.itemCount) { index ->
            val channel = channels[index]
            if (channel != null) {
                LiveChannelCard(
                    channel = channel,
                    onClick = { onChannelClick(channel.slug) },
                    modifier = Modifier.aspectRatio(0.85f),
                )
            }
        }
    }
}
```

- [ ] **Step 4: Verify compile**

Run: `cd "D:\Code\kick-codeoxy-native\app" && ./gradlew.bat :app:compileDebugKotlin`
Expected: `BUILD SUCCESSFUL` (full visual verification happens after Task 7 wires `HomeScreen` into navigation)

- [ ] **Step 5: Commit**

```bash
cd "D:\Code\kick-codeoxy-native\app"
git add app/src/main/kotlin/com/codeoxy/kicktv/feature/home app/src/main/kotlin/com/codeoxy/kicktv/core/ui/FocusBorderModifier.kt
git commit -m "Add Home screen grid UI with border+glow focus indicator"
```

---

## Task 6: Channel Profile screen + ViewModel

**Files:**
- Create: `app/app/src/main/kotlin/com/codeoxy/kicktv/feature/profile/ProfileViewModel.kt`
- Create: `app/app/src/main/kotlin/com/codeoxy/kicktv/feature/profile/ProfileScreen.kt`
- Test: `app/app/src/test/kotlin/com/codeoxy/kicktv/feature/profile/ProfileViewModelTest.kt`

**Interfaces:**
- Consumes: `ChannelsRepository.getChannelDetail` (Task 3), `UiState` (Task 4)
- Produces: `class ProfileViewModel(repository: ChannelsRepository) : ViewModel() { val state: StateFlow<UiState<ChannelDetail>>; fun load(slug: String) }` — VOD/Clips tabs are Phase 2, this task shows banner + live status + a "Watch Live" action only.

- [ ] **Step 1: Write the failing test**

```kotlin
package com.codeoxy.kicktv.feature.profile

import app.cash.turbine.test
import com.codeoxy.kicktv.core.ui.UiState
import com.codeoxy.kicktv.data.channels.ChannelDetail
import com.codeoxy.kicktv.data.channels.ChannelsRepository
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ProfileViewModelTest {

    @Test
    fun `load emits Loading then Success when repository returns data`() = runTest {
        val repository = mockk<ChannelsRepository>()
        val detail = ChannelDetail(
            slug = "elraenn", username = "elraenn", avatarUrl = null, bannerUrl = null,
            followersCount = 412000, isLive = true, liveViewerCount = 1800,
            liveTitle = "Ranked climb", playbackUrl = "https://stream/playlist.m3u8",
        )
        coEvery { repository.getChannelDetail("elraenn") } returns detail

        val viewModel = ProfileViewModel(repository)

        viewModel.state.test {
            assertEquals(UiState.Loading, awaitItem())
            viewModel.load("elraenn")
            val success = awaitItem()
            assertTrue(success is UiState.Success)
            assertEquals(detail, (success as UiState.Success).data)
        }
    }

    @Test
    fun `load emits Error when repository returns null`() = runTest {
        val repository = mockk<ChannelsRepository>()
        coEvery { repository.getChannelDetail("missing") } returns null

        val viewModel = ProfileViewModel(repository)

        viewModel.state.test {
            assertEquals(UiState.Loading, awaitItem())
            viewModel.load("missing")
            val error = awaitItem()
            assertTrue(error is UiState.Error)
        }
    }
}
```

- [ ] **Step 2: Run test to verify it fails**

Run: `cd "D:\Code\kick-codeoxy-native\app" && ./gradlew.bat :app:testDebugUnitTest --tests "com.codeoxy.kicktv.feature.profile.ProfileViewModelTest"`
Expected: FAIL — `ProfileViewModel` unresolved

- [ ] **Step 3: Write `ProfileViewModel.kt`**

```kotlin
package com.codeoxy.kicktv.feature.profile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.codeoxy.kicktv.core.ui.UiState
import com.codeoxy.kicktv.data.channels.ChannelDetail
import com.codeoxy.kicktv.data.channels.ChannelsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class ProfileViewModel @Inject constructor(
    private val repository: ChannelsRepository,
) : ViewModel() {

    private val _state = MutableStateFlow<UiState<ChannelDetail>>(UiState.Loading)
    val state: StateFlow<UiState<ChannelDetail>> = _state

    fun load(slug: String) {
        viewModelScope.launch {
            _state.value = UiState.Loading
            val detail = repository.getChannelDetail(slug)
            _state.value = if (detail != null) {
                UiState.Success(detail)
            } else {
                UiState.Error("Kanal bilgisi yüklenemedi")
            }
        }
    }
}
```

- [ ] **Step 4: Run test to verify it passes**

Run: `cd "D:\Code\kick-codeoxy-native\app" && ./gradlew.bat :app:testDebugUnitTest --tests "com.codeoxy.kicktv.feature.profile.ProfileViewModelTest"`
Expected: PASS (2 tests)

- [ ] **Step 5: Write `ProfileScreen.kt`**

```kotlin
package com.codeoxy.kicktv.feature.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.tv.material3.Button
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import com.codeoxy.kicktv.core.theme.KickColors
import com.codeoxy.kicktv.core.ui.UiState

@Composable
fun ProfileScreen(
    slug: String,
    onWatchLive: (playbackUrl: String) -> Unit,
    viewModel: ProfileViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsState()

    LaunchedEffect(slug) { viewModel.load(slug) }

    Box(Modifier.fillMaxSize().background(KickColors.Background)) {
        when (val current = state) {
            is UiState.Loading -> Text("Yükleniyor...", color = KickColors.TextSecondary, modifier = Modifier.align(Alignment.Center))
            is UiState.Error -> Text(current.message, color = KickColors.TextSecondary, modifier = Modifier.align(Alignment.Center))
            is UiState.Success -> {
                val detail = current.data
                Column(Modifier.fillMaxSize()) {
                    AsyncImage(
                        model = detail.bannerUrl,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxWidth().height(160.dp),
                    )
                    Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        AsyncImage(
                            model = detail.avatarUrl,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.aspectRatio(1f).height(64.dp).clip(CircleShape),
                        )
                        Column(Modifier.padding(start = 12.dp)) {
                            Text(detail.username, color = KickColors.TextPrimary, fontSize = 20.sp)
                            Text("${detail.followersCount} takipçi", color = KickColors.TextSecondary, fontSize = 13.sp)
                        }
                        if (detail.isLive && detail.playbackUrl != null) {
                            Button(onClick = { onWatchLive(detail.playbackUrl) }, modifier = Modifier.padding(start = 24.dp)) {
                                Text("Canlı İzle")
                            }
                        }
                    }
                }
            }
        }
    }
}
```

- [ ] **Step 6: Run full test suite to verify no regressions**

Run: `cd "D:\Code\kick-codeoxy-native\app" && ./gradlew.bat :app:testDebugUnitTest`
Expected: all tests PASS

- [ ] **Step 7: Commit**

```bash
cd "D:\Code\kick-codeoxy-native\app"
git add app/src/main/kotlin/com/codeoxy/kicktv/feature/profile app/src/test/kotlin/com/codeoxy/kicktv/feature/profile
git commit -m "Add Channel Profile screen with live status and watch-live action"
```

---

## Task 7: Basic live player + navigation — D-pad rail, NavHost wiring

**Files:**
- Create: `app/app/src/main/kotlin/com/codeoxy/kicktv/feature/player/LivePlayerScreen.kt`
- Create: `app/app/src/main/kotlin/com/codeoxy/kicktv/navigation/Destinations.kt`
- Create: `app/app/src/main/kotlin/com/codeoxy/kicktv/navigation/NavRail.kt`
- Create: `app/app/src/main/kotlin/com/codeoxy/kicktv/navigation/KickNavHost.kt`
- Modify: `app/app/src/main/kotlin/com/codeoxy/kicktv/MainActivity.kt`

**Interfaces:**
- Consumes: `HomeScreen` (Task 5), `ProfileScreen` (Task 6)
- Produces: `@Composable fun LivePlayerScreen(playbackUrl: String)` — Phase 2 wraps this with the chat overlay described in the design spec without changing this composable's signature. `@Composable fun KickNavHost()` — the app's single navigation root, mounted by `MainActivity`. Only Home is wired to a real screen in this phase; Categories/Favorites/Search/Settings rail items navigate to placeholder screens (real screens are Phase 2/3, per the design spec's screen list) — this keeps the rail structurally complete without building ahead of scope.

- [ ] **Step 1: Write `LivePlayerScreen.kt`**

Uses Media3's `PlayerView` via `AndroidView` since `androidx.tv.material3` doesn't ship a TV-native player composable yet. This mirrors the old Flutter app's Chewie-based live player but with ExoPlayer directly.

```kotlin
package com.codeoxy.kicktv.feature.player

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView

@Composable
fun LivePlayerScreen(playbackUrl: String) {
    val context = LocalContext.current
    val player = remember {
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(MediaItem.fromUri(playbackUrl))
            prepare()
            playWhenReady = true
        }
    }

    DisposableEffect(Unit) {
        onDispose { player.release() }
    }

    AndroidView(
        modifier = Modifier.fillMaxSize(),
        factory = {
            PlayerView(context).apply {
                this.player = player
                useController = true
            }
        },
    )
}
```

- [ ] **Step 2: Write `Destinations.kt`**

```kotlin
package com.codeoxy.kicktv.navigation

sealed class Destination(val route: String) {
    data object Home : Destination("home")
    data object Categories : Destination("categories")
    data object Favorites : Destination("favorites")
    data object Search : Destination("search")
    data object Settings : Destination("settings")
    data object Profile : Destination("profile/{slug}") {
        fun createRoute(slug: String) = "profile/$slug"
    }
    data object LivePlayer : Destination("live/{playbackUrl}") {
        fun createRoute(playbackUrl: String) =
            "live/${java.net.URLEncoder.encode(playbackUrl, "UTF-8")}"
    }
}
```

- [ ] **Step 3: Write `NavRail.kt`**

```kotlin
package com.codeoxy.kicktv.navigation

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Text
import com.codeoxy.kicktv.core.theme.KickColors
import com.codeoxy.kicktv.core.ui.focusBorder

private data class RailItem(val destination: Destination, val label: String)

private val railItems = listOf(
    RailItem(Destination.Home, "⌂"),
    RailItem(Destination.Categories, "▦"),
    RailItem(Destination.Favorites, "★"),
    RailItem(Destination.Search, "⌕"),
    RailItem(Destination.Settings, "⚙"),
)

@Composable
fun NavRail(currentRoute: String?, onNavigate: (Destination) -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxHeight()
            .width(64.dp)
            .background(KickColors.SurfaceElevated),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        railItems.forEach { item ->
            val isActive = currentRoute == item.destination.route
            Text(
                text = item.label,
                color = if (isActive) KickColors.Accent else KickColors.TextSecondary,
                modifier = Modifier
                    .padding(vertical = 8.dp)
                    .focusBorder(cornerRadius = 8.dp)
                    .background(
                        if (isActive) KickColors.Surface else Color.Transparent,
                        RoundedCornerShape(8.dp),
                    )
                    .padding(10.dp)
                    .clickable { onNavigate(item.destination) },
            )
        }
    }
}
```

- [ ] **Step 4: Write `KickNavHost.kt`**

```kotlin
package com.codeoxy.kicktv.navigation

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.tv.material3.Text
import com.codeoxy.kicktv.core.theme.KickColors
import com.codeoxy.kicktv.feature.home.HomeScreen
import com.codeoxy.kicktv.feature.player.LivePlayerScreen
import com.codeoxy.kicktv.feature.profile.ProfileScreen

@Composable
fun KickNavHost() {
    val navController: NavHostController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route

    Row(Modifier.fillMaxSize().background(KickColors.Background)) {
        NavRail(currentRoute = currentRoute) { destination ->
            navController.navigate(destination.route) {
                launchSingleTop = true
            }
        }
        NavHost(navController = navController, startDestination = Destination.Home.route, modifier = Modifier.fillMaxSize()) {
            composable(Destination.Home.route) {
                HomeScreen(onChannelClick = { slug ->
                    navController.navigate(Destination.Profile.createRoute(slug))
                })
            }
            composable(Destination.Categories.route) {
                PlaceholderScreen("Kategoriler — Faz 2")
            }
            composable(Destination.Favorites.route) {
                PlaceholderScreen("Favoriler — Faz 2")
            }
            composable(Destination.Search.route) {
                PlaceholderScreen("Arama — Faz 2")
            }
            composable(Destination.Settings.route) {
                PlaceholderScreen("Ayarlar — Faz 2")
            }
            composable(Destination.Profile.route) { entry ->
                val slug = entry.arguments?.getString("slug").orEmpty()
                ProfileScreen(
                    slug = slug,
                    onWatchLive = { playbackUrl ->
                        navController.navigate(Destination.LivePlayer.createRoute(playbackUrl))
                    },
                )
            }
            composable(Destination.LivePlayer.route) { entry ->
                val encodedUrl = entry.arguments?.getString("playbackUrl").orEmpty()
                val playbackUrl = java.net.URLDecoder.decode(encodedUrl, "UTF-8")
                LivePlayerScreen(playbackUrl = playbackUrl)
            }
        }
    }
}

@Composable
private fun PlaceholderScreen(label: String) {
    Text(label, color = KickColors.TextSecondary)
}
```

- [ ] **Step 5: Modify `MainActivity.kt` to mount `KickNavHost`**

```kotlin
package com.codeoxy.kicktv

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import com.codeoxy.kicktv.core.theme.KickTheme
import com.codeoxy.kicktv.navigation.KickNavHost
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            KickTheme {
                KickNavHost()
            }
        }
    }
}
```

- [ ] **Step 6: Build and run on emulator/device to verify golden path**

Run: `cd "D:\Code\kick-codeoxy-native\app" && ./gradlew.bat :app:installDebug`

Then manually, on an Android TV emulator (API 30+, "Android TV (1080p)" AVD) or a real device:
1. Launch the app — rail appears on the left, Home grid loads from `kick.com/stream/featured-livestreams/tr` (no credentials needed — this endpoint is public, same as the old Flutter app used).
2. D-pad right into the grid, confirm focus border+glow appears on cards, no scale animation.
3. Press select on a card — navigates to Channel Profile.
4. If live, press select on "Canlı İzle" — navigates to the player, video starts.
5. D-pad left back to rail, navigate to Categories/Favorites/Search/Settings — placeholder text renders, no crash.

Expected: all steps complete without crash; visual focus indicator matches design spec (border + glow, no scale).

- [ ] **Step 7: Commit**

```bash
cd "D:\Code\kick-codeoxy-native\app"
git add app/src/main/kotlin/com/codeoxy/kicktv/feature/player app/src/main/kotlin/com/codeoxy/kicktv/navigation app/src/main/kotlin/com/codeoxy/kicktv/MainActivity.kt
git commit -m "Wire D-pad rail navigation and NavHost across Home, Profile, and Live Player"
```

---

## Self-Review Notes

- **Spec coverage:** This phase covers Home (paginated grid via `stream/featured-livestreams/{lang}`, design spec §Ekranlar), Kanal Profili (banner/avatar/followers/watch-live, VOD+Clips tabs deferred to Phase 2 per user-approved phasing), and a basic Canlı Oynatıcı (chat overlay + emotes deferred to Phase 2, per user's explicit phase-1 scope decision). Kategoriler, Favoriler, Arama, Ayarlar, VOD player, Clip player are Phase 2/3 — rail placeholders only, consistent with "Faz 1: Temel + Ana Sayfa" scope agreed with the user.
- **Placeholder scan:** No TBD/TODO in code steps; the one deliberate placeholder (`PlaceholderScreen` composable) is intentional scaffolding for out-of-phase rail items, not a shortcut on in-scope work.
- **Type consistency:** `LiveChannel`, `ChannelDetail`, `LivestreamsPage` defined in Task 3 are used with identical field names through Tasks 4–7. `UiState<T>` defined in Task 4 matches usage in Task 6. `focusBorder()` defined in Task 5 matches usage in Task 7's `NavRail`.
- **No-auth consistency check:** Confirmed no OAuth/token/credential code remains anywhere in this revision — `NetworkModule` builds a single unauthenticated `OkHttpClient`, `KickWebApi` only calls `kick.com/stream/*` and `kick.com/api/v1/*`, matching the design spec's updated "resmi OAuth API kapsam dışı" decision.
