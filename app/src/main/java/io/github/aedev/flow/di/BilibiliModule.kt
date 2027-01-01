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
import io.github.aedev.flow.data.source.BilibiliSwitch
import io.github.aedev.flow.data.source.BilibiliUsage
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

/** Non-injected access. */
@EntryPoint
@InstallIn(SingletonComponent::class)
interface BilibiliEntryPoint {
    fun bilibiliApi(): BilibiliApi

    fun bilibiliSwitch(): BilibiliSwitch

    fun bilibiliUsage(): BilibiliUsage
}

internal fun bilibiliEntryPoint(context: Context): BilibiliEntryPoint =
    EntryPointAccessors.fromApplication(context.applicationContext, BilibiliEntryPoint::class.java)

/** Client source of [bilibiliApi]; test hook. */
internal var bilibiliApiProvider: (Context) -> BilibiliApi = { bilibiliEntryPoint(it).bilibiliApi() }

fun bilibiliApi(context: Context): BilibiliApi = bilibiliApiProvider(context)
