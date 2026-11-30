package com.rangandale.appthrottler.di

import android.content.Context
import androidx.room.Room
import com.google.gson.Gson
import com.rangandale.appthrottler.data.local.SessionSummaryDao
import com.rangandale.appthrottler.data.local.ThrottleDatabase
import com.rangandale.appthrottler.data.repository.AppRepository
import com.rangandale.appthrottler.data.repository.ProfileRepository
import com.rangandale.appthrottler.data.repository.SessionRepository
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AppModule {

    @Provides
    @Singleton
    fun provideGson(): Gson = Gson()

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): ThrottleDatabase {
        return Room.databaseBuilder(
            context,
            ThrottleDatabase::class.java,
            "throttle.db",
        )
            .addMigrations(ThrottleDatabase.MIGRATION_1_2)
            .build()
    }

    @Provides
    @Singleton
    fun provideSessionSummaryDao(database: ThrottleDatabase): SessionSummaryDao {
        return database.sessionSummaryDao()
    }

    @Provides
    @Singleton
    fun provideSessionRepository(
        dao: SessionSummaryDao,
        gson: Gson,
    ): SessionRepository {
        return SessionRepository(dao, gson)
    }

    @Provides
    @Singleton
    fun provideProfileRepository(database: ThrottleDatabase): ProfileRepository {
        return ProfileRepository(database.throttleProfileDao())
    }

    @Provides
    @Singleton
    fun provideAppRepository(@ApplicationContext context: Context): AppRepository {
        return AppRepository(context)
    }
}