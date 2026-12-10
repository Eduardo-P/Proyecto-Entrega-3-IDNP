package com.erns.alertauni.data.di

import com.erns.alertauni.sync.EnvioScheduler
import com.erns.alertauni.sync.WorkManagerEnvioScheduler
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
abstract class SyncModule {
    @Binds
    abstract fun bindEnvioScheduler(impl: WorkManagerEnvioScheduler): EnvioScheduler
}
