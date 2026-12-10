package com.erns.alertauni.data.di

import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import javax.inject.Qualifier

/** E/S: Room, red, DataStore. Pool grande pensado para esperas, no para cálculo. */
@Qualifier @Retention(AnnotationRetention.BINARY) annotation class IoDispatcher

/** Cálculo en CPU: filtrar/buscar en el muro (Fase 3). */
@Qualifier @Retention(AnnotationRetention.BINARY) annotation class DefaultDispatcher

/**
 * Los dispatchers se inyectan (en vez de usar Dispatchers.IO directamente)
 * para poder reemplazarlos por uno de prueba en los tests.
 */
@Module
@InstallIn(SingletonComponent::class)
object DispatchersModule {
    @Provides @IoDispatcher
    fun provideIo(): CoroutineDispatcher = Dispatchers.IO

    @Provides @DefaultDispatcher
    fun provideDefault(): CoroutineDispatcher = Dispatchers.Default
}
