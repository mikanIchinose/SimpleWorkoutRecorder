package com.github.mikan.workout.data

import com.github.mikan.workout.domain.TodayTrainingMenu
import com.github.mikan.workout.domain.Training
import com.github.mikan.workout.domain.TrainingMenuItem
import com.github.mikan.workout.domain.TrainingRecord
import com.github.mikan.workout.domain.TrainingRepository
import com.github.mikan.workout.domain.TrainingType
import com.github.mikan.workout.domain.sampleTrainingRecords
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.update
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.uuid.ExperimentalUuidApi

@Singleton
internal class TrainingRepositoryImpl @Inject constructor() : TrainingRepository {
    private val _recordFlow = MutableStateFlow<List<TrainingRecord>>(sampleTrainingRecords)
    override val recordFlow: Flow<List<TrainingRecord>> = flow {
        emitAll(_recordFlow)
    }
    private val _todayMenuFlow = MutableStateFlow(
        TodayTrainingMenu(
            items = sampleTrainingMenuItems,
        ),
    )
    override val todayMenuFlow: Flow<TodayTrainingMenu> = flow {
        emitAll(_todayMenuFlow)
    }

    @OptIn(ExperimentalUuidApi::class)
    override fun completeTraining(item: TrainingMenuItem) {
        _todayMenuFlow.update { currentValue ->
            val itemsWithoutCompletedItem = currentValue.items.filterNot { it == item }
            TodayTrainingMenu(items = itemsWithoutCompletedItem)
        }
    }
}

@OptIn(ExperimentalUuidApi::class)
internal val sampleTrainingMenuItems = listOf(
    TrainingMenuItem(
        training = Training(
            name = "スクワット",
            type = TrainingType.Compound,
        ),
        sets = 3,
        reps = 10,
        interval = 3,
        weight = 11f,
        successCount = 0,
    ),
    TrainingMenuItem(
        training = Training(
            name = "ベンチプレス",
            type = TrainingType.Compound,
        ),
        sets = 3,
        reps = 10,
        interval = 3,
        weight = 16f,
        successCount = 0,
    ),
    TrainingMenuItem(
        training = Training(
            name = "デッドリフト",
            type = TrainingType.Compound,
        ),
        sets = 2,
        reps = 10,
        interval = 3,
        weight = 18f,
        successCount = 0,
    ),
    TrainingMenuItem(
        training = Training(
            name = "懸垂",
            type = TrainingType.Isolation,
        ),
        sets = 3,
        reps = 10,
        interval = 3,
        weight = null,
        successCount = 0,
    ),
    TrainingMenuItem(
        training = Training(
            name = "サイドレイズ",
            type = TrainingType.Isolation,
        ),
        sets = 3,
        reps = 10,
        interval = 1,
        weight = 7f,
        successCount = 0,
    ),
    TrainingMenuItem(
        training = Training(
            name = "アブローラー",
            type = TrainingType.Isolation,
        ),
        sets = 2,
        reps = 10,
        interval = 2,
        weight = null,
        successCount = 0,
    ),
)
