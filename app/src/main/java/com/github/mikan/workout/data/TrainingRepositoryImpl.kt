package com.github.mikan.workout.data

import androidx.datastore.core.DataStore
import com.github.mikan.workout.domain.TodayTrainingMenu
import com.github.mikan.workout.domain.Training
import com.github.mikan.workout.domain.TrainingMenuItem
import com.github.mikan.workout.domain.TrainingRecord
import com.github.mikan.workout.domain.TrainingRepository
import com.github.mikan.workout.domain.TrainingType
import com.github.mikan.workout.domain.sampleTrainingRecords
import kotlinx.collections.immutable.mutate
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.uuid.ExperimentalUuidApi

@Singleton
internal class TrainingRepositoryImpl @Inject constructor(
    private val todayTrainingMenuStore: DataStore<TodayTrainingMenu>,
) : TrainingRepository {
    // TODO replace Room
    private val _recordFlow = MutableStateFlow<List<TrainingRecord>>(sampleTrainingRecords)
    override val recordFlow: Flow<List<TrainingRecord>> = flow {
        emitAll(_recordFlow)
    }

    override val todayMenuFlow: Flow<TodayTrainingMenu> =
        todayTrainingMenuStore.data

    @OptIn(ExperimentalUuidApi::class)
    override suspend fun completeTraining(item: TrainingMenuItem) {
        todayTrainingMenuStore.updateData { data ->
            data.copy(items = data.items.mutate { it.remove(item) })
        }
    }

    override suspend fun resetTodayTrainingMenu() {
        todayTrainingMenuStore.updateData { data ->
            data.copy(items = sampleTrainingMenuItems)
        }
    }
}

@OptIn(ExperimentalUuidApi::class)
internal val sampleTrainingMenuItems = persistentListOf(
    TrainingMenuItem(
        training = Training(
            name = "スクワット",
            type = TrainingType.Compound,
        ),
        sets = 3,
        reps = 10,
        interval = 3,
        weight = 13f,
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
    ),
    TrainingMenuItem(
        training = Training(
            name = "デッドリフト",
            type = TrainingType.Compound,
        ),
        sets = 2,
        reps = 10,
        interval = 3,
        weight = 20f,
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
    ),
    TrainingMenuItem(
        training = Training(
            name = "サイドレイズ",
            type = TrainingType.Isolation,
        ),
        sets = 3,
        reps = 10,
        interval = 1,
        weight = 9f,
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
    ),
)
