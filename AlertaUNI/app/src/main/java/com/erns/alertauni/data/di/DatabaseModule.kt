package com.erns.alertauni.data.di

import android.content.Context
import com.erns.alertauni.data.local.AppDatabase
import com.erns.alertauni.data.local.DraftDao
import com.erns.alertauni.data.local.MuroPostDao
import com.erns.alertauni.data.local.PendingPostDao
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {

    // Misma instancia que usan NotificacionesViewModel y MiFirebaseService.
    @Provides
    @Singleton
    fun provideAppDatabase(@ApplicationContext context: Context): AppDatabase =
        AppDatabase.getInstance(context)

    @Provides
    fun provideMuroPostDao(db: AppDatabase): MuroPostDao = db.muroPostDao()

    @Provides
    fun provideDraftDao(db: AppDatabase): DraftDao = db.draftDao()

    @Provides
    fun providePendingPostDao(db: AppDatabase): PendingPostDao = db.pendingPostDao()

    @Provides
    fun provideNotificacionDao(db: AppDatabase): com.erns.alertauni.data.local.NotificacionDao = db.notificacionDao()
}
