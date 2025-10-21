package com.github.mikan.workout.di

import com.github.mikan.workout.data.TrainingRepositoryImpl
import com.github.mikan.workout.domain.TrainingRepository
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
internal abstract class DataModule {
    @Binds
    abstract fun bindRepository(
        impl: TrainingRepositoryImpl
    ): TrainingRepository
}