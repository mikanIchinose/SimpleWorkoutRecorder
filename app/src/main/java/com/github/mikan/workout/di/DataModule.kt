package com.github.mikan.workout.di

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.dataStore
import com.github.mikan.workout.data.TodayTrainingMenuPreferences
import com.github.mikan.workout.data.TodayTrainingMenuPreferencesSerializer
import com.github.mikan.workout.data.TrainingRepositoryImpl
import com.github.mikan.workout.domain.TrainingRepository
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
internal abstract class DataModule {
    @Binds
    abstract fun bindRepository(
        impl: TrainingRepositoryImpl
    ): TrainingRepository
}

private const val TODAY_TRAINING_MENU_PREFERENCES_NAME = "today_training_menu_preferences_name"
private const val DATA_STORE_FILE_NAME = "today_training_menu_prefs.pb"
private val Context.todayTrainingMenuPreferencesStore: DataStore<TodayTrainingMenuPreferences> by dataStore(
    fileName = TODAY_TRAINING_MENU_PREFERENCES_NAME,
    serializer = TodayTrainingMenuPreferencesSerializer,
)

@Module
@InstallIn(SingletonComponent::class)
internal object DataSourceModule {
    @Provides
    @Singleton
    fun provideTodayTrainingMenuPreferencesStore(
        @ApplicationContext context: Context
    ): DataStore<TodayTrainingMenuPreferences> =
        context.todayTrainingMenuPreferencesStore
}
