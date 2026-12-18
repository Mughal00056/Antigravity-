package com.example.di

import android.content.Context
import androidx.room.Room
import com.example.data.local.AgentDao
import com.example.data.local.ExtensionDao
import com.example.data.local.GitDao
import com.example.data.local.IdeDatabase
import com.example.data.local.ProjectDao
import com.example.data.local.SettingsDataStore
import com.example.data.security.SecureKeyStorage
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import java.util.concurrent.TimeUnit
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AppModule {

    @Provides
    @Singleton
    fun provideJson(): Json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        encodeDefaults = true
        prettyPrint = false
    }

    @Provides
    @Singleton
    fun provideOkHttpClient(): OkHttpClient {
        val logging = HttpLoggingInterceptor().apply {
            level = HttpLoggingInterceptor.Level.BASIC
        }
        return OkHttpClient.Builder()
            .connectTimeout(25, TimeUnit.SECONDS)
            .readTimeout(90, TimeUnit.SECONDS)
            .writeTimeout(45, TimeUnit.SECONDS)
            .addInterceptor(logging)
            .build()
    }

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): IdeDatabase {
        return Room.databaseBuilder(
            context,
            IdeDatabase::class.java,
            "nova_antigravity_ide.db"
        ).fallbackToDestructiveMigration(dropAllTables = false).build()
    }

    @Provides
    fun provideProjectDao(db: IdeDatabase): ProjectDao = db.projectDao()

    @Provides
    fun provideAgentDao(db: IdeDatabase): AgentDao = db.agentDao()

    @Provides
    fun provideExtensionDao(db: IdeDatabase): ExtensionDao = db.extensionDao()

    @Provides
    fun provideGitDao(db: IdeDatabase): GitDao = db.gitDao()

    @Provides
    @Singleton
    fun provideSettingsDataStore(
        @ApplicationContext context: Context,
        secureKeyStorage: SecureKeyStorage
    ): SettingsDataStore = SettingsDataStore(context, secureKeyStorage)
}
