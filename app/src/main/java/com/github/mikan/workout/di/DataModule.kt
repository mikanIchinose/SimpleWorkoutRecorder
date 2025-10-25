package com.github.mikan.workout.di

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.dataStore
import com.github.mikan.workout.data.KotlinxSerializationSerializer
import com.github.mikan.workout.data.TodayTrainingMenuPreferences
import com.github.mikan.workout.data.TodayTrainingMenuPreferencesSerializer
import com.github.mikan.workout.data.TrainingRepositoryImpl
import com.github.mikan.workout.data.sampleTrainingMenuItems
import com.github.mikan.workout.domain.TodayTrainingMenu
import com.github.mikan.workout.domain.TrainingRepository
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.serialization.json.Json
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
internal abstract class DataModule {
    @Binds
    abstract fun bindRepository(
        impl: TrainingRepositoryImpl
    ): TrainingRepository
}

private val Context.todayTrainingMenuPreferencesStore: DataStore<TodayTrainingMenuPreferences> by dataStore(
    fileName = "today_training_menu_prefs.pb",
    serializer = TodayTrainingMenuPreferencesSerializer,
)

private val Context.todayTrainingMenuStore: DataStore<TodayTrainingMenu> by dataStore(
    fileName = "today_training_menu.json",
    serializer = KotlinxSerializationSerializer(
        defaultValue = TodayTrainingMenu(sampleTrainingMenuItems),
        json = Json,
    ),
)

@Module
@InstallIn(SingletonComponent::class)
internal object DataSourceModule {
    @Provides
    @Singleton
    fun provideTodayTrainingMenuStore(
        @ApplicationContext context: Context,
    ): DataStore<TodayTrainingMenu> =
        context.todayTrainingMenuStore

    @Provides
    @Singleton
    fun provideTodayTrainingMenuPreferencesStore(
        @ApplicationContext context: Context
    ): DataStore<TodayTrainingMenuPreferences> =
        context.todayTrainingMenuPreferencesStore
}
