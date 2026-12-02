package io.github.aedev.flow.di

import android.content.Context
import dagger.Module
import dagger.Provides
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import io.github.aedev.flow.bilibili.BilibiliApi
import io.github.aedev.flow.bilibili.BilibiliSession
import okhttp3.OkHttpClient
import javax.inject.Singleton

/** Singleton [BilibiliSession]: shared cookies, device, daily WBI key. */
@Module
@InstallIn(SingletonComponent::class)
object BilibiliModule {
    @Provides
    @Singleton
    fun provideBilibiliSession(okHttpClient: OkHttpClient): BilibiliSession = BilibiliSession(okHttpClient)

    @Provides
    @Singleton
    fun provideBilibiliApi(session: BilibiliSession): BilibiliApi = BilibiliApi(session)
}

/** Non-injected [BilibiliApi] access. */
@EntryPoint
@InstallIn(SingletonComponent::class)
interface BilibiliEntryPoint {
    fun bilibiliApi(): BilibiliApi
}

/** Client source of [bilibiliApi]; test hook. */
internal var bilibiliApiProvider: (Context) -> BilibiliApi = { context ->
    EntryPointAccessors.fromApplication(context.applicationContext, BilibiliEntryPoint::class.java).bilibiliApi()
}

fun bilibiliApi(context: Context): BilibiliApi = bilibiliApiProvider(context)
