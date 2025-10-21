package com.github.mikan.workout.record.presentation

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.github.mikan.workout.R
import com.github.mikan.workout.domain.TrainingRecord
import com.github.mikan.workout.domain.sampleTrainingRecords
import com.github.mikan.workout.ui.LoadingContent
import kotlinx.datetime.LocalDate
import kotlin.uuid.ExperimentalUuidApi

@Composable
fun RecordScreen(
    viewModel: RecordViewModel = hiltViewModel(),
    modifier: Modifier = Modifier,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    RecordScreen(
        uiState = uiState,
        modifier = modifier,
    )
}

@Composable
private fun RecordScreen(
    uiState: RecordUiState,
    modifier: Modifier = Modifier,
) {
    Scaffold(modifier) { innerPadding ->
        Box(Modifier.padding(innerPadding)) {
            when (uiState) {
                RecordUiState.Loading -> LoadingContent()
                is RecordUiState.Error -> ErrorContent(uiState.message)
                is RecordUiState.Success -> RecordContent(uiState.records)
            }
        }
    }
}

@Composable
private fun ErrorContent(
    message: String,
    modifier: Modifier = Modifier
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier.fillMaxSize(),
    ) {
        Text(message)
    }
}

@OptIn(ExperimentalUuidApi::class)
@Composable
fun RecordContent(
    records: Map<LocalDate, List<TrainingRecord>>,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(8.dp),
        modifier = modifier,
    ) {
        records.forEach { (date, records) ->
            item {
                Text(date.toString())
            }
            items(records, { it.id }) { record ->
                RecordItem(
                    name = record.training.training.name,
                    reps = record.training.reps,
                    weight = record.training.weight,
                    isSuccess = record.isSuccess,
                )
            }
        }
    }
}

@Composable
private fun RecordItem(
    name: String,
    reps: Int,
    weight: Float?,
    isSuccess: Boolean,
    modifier: Modifier = Modifier,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(16.dp))
            .fillMaxWidth()
            .padding(8.dp)
    ) {
        Text(name)
        Text("$reps rep")
        if (weight != null) {
            Text("$weight kg")
        }
        Box(
            contentAlignment = Alignment.CenterEnd,
            modifier = Modifier.weight(1f),
        ) {
            if (isSuccess) {
                Icon(painterResource(R.drawable.thumb_up_24px), null)
            } else {
                Icon(painterResource(R.drawable.thumb_down_24px), null)
            }
        }
    }
}

@Preview
@Composable
private fun RecordScreenPreview_Success() {
    RecordScreen(
        uiState = RecordUiState.Success(
            records = sampleTrainingRecords.groupBy { it.createdAt.date },
        ),
    )
}
