package com.github.mikan.workout.data

import androidx.datastore.core.DataStore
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
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.uuid.ExperimentalUuidApi

@Singleton
internal class TrainingRepositoryImpl @Inject constructor(
    private val todayTrainingMenuStore: DataStore<TodayTrainingMenuPreferences>,
) : TrainingRepository {
    // TODO replace Room
    private val _recordFlow = MutableStateFlow<List<TrainingRecord>>(sampleTrainingRecords)
    override val recordFlow: Flow<List<TrainingRecord>> = flow {
        emitAll(_recordFlow)
    }

    override val todayMenuFlow: Flow<TodayTrainingMenu> =
        todayTrainingMenuStore.data.map { it.toDomainModel() }

    @OptIn(ExperimentalUuidApi::class)
    override suspend fun completeTraining(item: TrainingMenuItem) {
        todayTrainingMenuStore.updateData { preferences ->
            preferences.toBuilder().clear().build()
        }
        todayTrainingMenuStore.updateData { preferences ->
            val index =
                preferences.itemsList.indexOfFirst { it.training.name == item.toDataModel().training.name }
            preferences.toBuilder().removeItems(index).build()
        }
    }

    override suspend fun clearTodayTrainingMenu() {
        todayTrainingMenuStore.updateData { preferences ->
            preferences.toBuilder().clear().build()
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
        weight = 18f,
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
        weight = 7f,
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
