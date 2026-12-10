package com.erns.alertauni.data.di

import com.erns.alertauni.BuildConfig
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.createSupabaseClient
import io.github.jan.supabase.functions.Functions
import io.github.jan.supabase.gotrue.Auth
import io.github.jan.supabase.realtime.Realtime
import javax.inject.Singleton


@Module
@InstallIn(SingletonComponent::class)
object SupabaseModule {

    @Provides
    @Singleton
    fun provideSupabaseClient(): SupabaseClient {
        return createSupabaseClient(
            supabaseUrl = BuildConfig.SUPABASE_URL,
            supabaseKey = BuildConfig.SUPABASE_KEY
        ) {
            httpEngine = io.ktor.client.engine.okhttp.OkHttp.create()
            install(Functions) // Edge Functions
            install(Auth)
            // Realtime (Postgres Changes) para el muro y los comentarios. Usa el JWT de
            // Auth al unirse a cada canal, así la RLS filtra los eventos por usuario.
            // Por defecto cierra el websocket cuando no queda ningún canal.
            install(Realtime)

        }
    }

//    @Provides
//    @Singleton
//    fun providePostgrest(client: SupabaseClient): Postgrest = client.postgrest
}