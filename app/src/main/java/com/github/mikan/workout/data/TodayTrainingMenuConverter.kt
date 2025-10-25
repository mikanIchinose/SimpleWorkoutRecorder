package com.github.mikan.workout.data

import com.github.mikan.workout.domain.TodayTrainingMenu
import com.github.mikan.workout.domain.Training
import com.github.mikan.workout.domain.TrainingMenuItem
import com.github.mikan.workout.domain.TrainingType
import kotlinx.collections.immutable.toPersistentList

internal fun TodayTrainingMenuPreferences.toDomainModel(): TodayTrainingMenu =
    TodayTrainingMenu(
        items = itemsList.map { it.toDomainModel() }.toPersistentList()
    )

private fun TrainingMenuItemData.toDomainModel(): TrainingMenuItem =
    TrainingMenuItem(
        training = training.toDomainModel(),
        sets = sets,
        reps = reps,
        interval = interval,
        weight = weight,
    )

private fun TrainingData.toDomainModel(): Training =
    Training(
        name = name,
        type = when (type) {
            TrainingTypeData.TRAINING_TYPE_ISOLATION -> TrainingType.Isolation
            TrainingTypeData.TRAINING_TYPE_COMPOUND -> TrainingType.Compound
            TrainingTypeData.UNRECOGNIZED -> throw IllegalArgumentException("Unknown TrainingType")
        },
    )

internal fun TodayTrainingMenu.toDataModel(): TodayTrainingMenuPreferences =
    TodayTrainingMenuPreferences.newBuilder().also { builder ->
        items.forEach { builder.addItems(it.toDataModel()) }
    }.build()

internal fun TrainingMenuItem.toDataModel(): TrainingMenuItemData =
    TrainingMenuItemData.newBuilder().also { builder ->
        builder.training = training.toDataModel()
        builder.sets = sets
        builder.reps = reps
        builder.interval = interval
        if (weight != null) {
            builder.weight = weight
        }
    }.build()

private fun Training.toDataModel(): TrainingData =
    TrainingData.newBuilder().also { builder ->
        builder.name = name
        builder.type = when (type) {
            TrainingType.Isolation -> TrainingTypeData.TRAINING_TYPE_ISOLATION
            TrainingType.Compound -> TrainingTypeData.TRAINING_TYPE_COMPOUND
        }
    }.build()