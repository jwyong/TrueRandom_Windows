package com.truerandom.di

import com.truerandom.AppConfig
import com.truerandom.api.AuthApiRepository
import com.truerandom.api.TrackApiRepository
import com.truerandom.data.DatastoreRepository
import com.truerandom.db.AppDatabase
import com.truerandom.db.dao.PlayCountDao
import com.truerandom.db.dao.TrackDao
import com.truerandom.db.getDatabaseBuilder
import com.truerandom.db.getRoomDatabase
import com.truerandom.db.repository.PlayCountDbRepository
import com.truerandom.db.repository.SupabaseRepository
import com.truerandom.db.repository.TrackDbRepository
import com.truerandom.ui.main.MainViewModel
import com.truerandom.util.EventsUtil
import io.github.jan.supabase.createSupabaseClient
import io.github.jan.supabase.postgrest.Postgrest
import io.ktor.client.HttpClient
import io.ktor.client.engine.cio.CIO
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.serialization.kotlinx.json.json
import kotlinx.serialization.json.Json
import org.koin.core.module.Module
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

expect val platformModule: Module

// src/commonMain/kotlin/com/truerandom/di/Modules.kt
val appModule = module {
    // Provide the Supabase Client
    single {
        createSupabaseClient(
            supabaseUrl = AppConfig.SUPABASE_PROJECT_URL,
            supabaseKey = AppConfig.SUPABASE_API_KEY
        ) {
            install(Postgrest)
        }
    }

    // Provide db instance
    single<AppDatabase> {
        val dbBuilder = getDatabaseBuilder()
        getRoomDatabase(dbBuilder)
    }

    // HttpClient
    single {
        HttpClient(CIO) {
            install(ContentNegotiation) {
                json(Json {
                    ignoreUnknownKeys = true
                    prettyPrint = true
                })
            }
            install(HttpTimeout) {
                requestTimeoutMillis = 10000
                connectTimeoutMillis = 10000
            }
        }
    }

    // Daos
    single<TrackDao> { get<AppDatabase>().trackDao() }
    single<PlayCountDao> { get<AppDatabase>().playCountDao() }

    // Repositories (data, api and db)
    single { SupabaseRepository(get()) }
    single { AuthApiRepository(get()) }
    single { TrackDbRepository(get()) }
    single { PlayCountDbRepository(get()) }
    single { TrackApiRepository(get()) }
    single { DatastoreRepository(get()) }

    // Utils (non-objects)
    single { EventsUtil() }

    // ViewModels
    viewModel {
        MainViewModel(
            get(), get(), get(),
            get(), get(), get(),
            get()
        )
    }
}