package com.github.mikan.workout.home.presentation

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.github.mikan.workout.R
import com.github.mikan.workout.data.sampleTrainingMenuItems
import com.github.mikan.workout.domain.TodayTrainingMenu
import com.github.mikan.workout.domain.TrainingMenuItem
import com.github.mikan.workout.ui.Timer
import com.github.mikan.workout.ui.rememberRingtoneState
import com.github.mikan.workout.ui.theme.SimpleWorkoutRecorderTheme
import kotlinx.coroutines.delay
import kotlin.time.Duration.Companion.minutes
import kotlin.uuid.ExperimentalUuidApi

@Composable
fun HomeScreen(
    modifier: Modifier = Modifier,
    viewModel: HomeViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    HomeScreen(
        uiState = uiState,
        onUiAction = viewModel::onUiAction,
        modifier = modifier,
    )
}

@OptIn(ExperimentalUuidApi::class, ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    uiState: HomeUiState,
    onUiAction: (HomeUiAction) -> Unit,
    modifier: Modifier = Modifier
) {
    Scaffold(
        topBar = {
            CenterAlignedTopAppBar(
                title = {
                    Text(
                        text = "${uiState.month}月 ${uiState.day}日",
                        fontSize = 32.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
            )
        },
        modifier = modifier,
    ) { innerPadding ->
        Box(Modifier.padding(innerPadding)) {
            when (uiState) {
                is HomeUiState.Loading -> {
                    LoadingScreen()
                }

                is HomeUiState.Success -> {
                    SuccessContent(
                        uiState = uiState,
                        onUiAction = onUiAction,
                    )
                }

                is HomeUiState.Error -> {
                    ErrorScreen()
                }

                is HomeUiState.Finish -> {
                    FinishScreen(
                        onUiAction = onUiAction,
                    )
                }
            }
        }
    }
}

@Composable
fun SuccessContent(
    uiState: HomeUiState.Success,
    onUiAction: (HomeUiState.Success.UiAction) -> Unit,
    modifier: Modifier = Modifier
) {
    var isVisibleTimer by remember { mutableStateOf(false) }
    var duration by remember { mutableStateOf(0.minutes) }
    val ringtoneState = rememberRingtoneState()

    Box(modifier.fillMaxSize()) {
        TrainingList(
            trainingMenuItems = uiState.menu.items,
            onSuccess = {
                onUiAction(HomeUiState.Success.UiAction.SuccessTraining(it))
                duration = it.interval.minutes
                isVisibleTimer = true
            },
            onFailure = {
                onUiAction(HomeUiState.Success.UiAction.FailTraining(it))
                duration = it.interval.minutes
                isVisibleTimer = true
            },
            onComplete = {
                onUiAction(HomeUiState.Success.UiAction.CompleteTraining(it))
                isVisibleTimer = false
            },
            modifier = Modifier.fillMaxSize(),
        )
        AnimatedVisibility(
            visible = isVisibleTimer,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(bottom = 16.dp),
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Timer(
                    duration = duration,
                    onFinish = {
                        ringtoneState.play()
                    },
                )
                AnimatedVisibility(ringtoneState.isPlaying) {
                    Button(
                        onClick = {
                            isVisibleTimer = false
                            ringtoneState.stop()
                        },
                        modifier = Modifier.size(100.dp)
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.pause_circle),
                            contentDescription = null,
                            modifier = Modifier.size(50.dp)
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalUuidApi::class)
@Composable
fun TrainingList(
    trainingMenuItems: List<TrainingMenuItem>,
    onSuccess: (TrainingMenuItem) -> Unit,
    onFailure: (TrainingMenuItem) -> Unit,
    onComplete: (TrainingMenuItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        contentPadding = PaddingValues(8.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        modifier = modifier.fillMaxSize(),
    ) {
        items(trainingMenuItems, { it.toString() }) { menuItem ->
            TrainingListItem(
                item = menuItem,
                onSuccess = onSuccess,
                onFailure = onFailure,
                onComplete = onComplete,
                modifier = Modifier.animateItem(
                    placementSpec = tween(
                        delayMillis = 400,
                    ),
                    fadeOutSpec = tween(
                        durationMillis = 300,
                        delayMillis = 100,
                    )
                )
            )
        }
    }
}

@Composable
fun TrainingListItem(
    item: TrainingMenuItem,
    onSuccess: (TrainingMenuItem) -> Unit,
    onFailure: (TrainingMenuItem) -> Unit,
    onComplete: (TrainingMenuItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    var currentSet by remember { mutableIntStateOf(0) }
    val checkStatus = remember {
        val list = List<CheckType?>(item.sets) { null }
        mutableStateListOf(*list.toTypedArray())
    }

    LaunchedEffect(currentSet) {
        if (currentSet >= item.sets) {
            delay(500)
            onComplete(item)
        }
    }

    Column(
        modifier = modifier,
    ) {
        Card(
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.primaryContainer
            ),
            border = BorderStroke(1.dp, Color.DarkGray),
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(
                        vertical = 8.dp,
                        horizontal = 16.dp,
                    )
            ) {
                Box(Modifier.fillMaxWidth()) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .width(IntrinsicSize.Min)
                    ) {
                        val density = LocalDensity.current

                        var dividerWidth by remember { mutableIntStateOf(0) }
                        val dividerWidthDp by remember {
                            derivedStateOf {
                                with(density) { dividerWidth.toDp() }
                            }
                        }
                        Row(
                            Modifier.onGloballyPositioned { coordinates ->
                                dividerWidth = coordinates.size.width
                            }
                        ) {
                            repeat(item.sets) { index ->
                                Checkbox(
                                    checked = checkStatus[index] != null,
                                    onCheckedChange = null,
                                    colors = CheckboxDefaults.colors(
                                        checkedColor = if (checkStatus[index] == CheckType.SUCCESS) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.error
                                        }
                                    ),
                                )
                            }
                        }
                        if (checkStatus.all { it != null }) {
                            Box(
                                modifier = Modifier
                                    .background(MaterialTheme.colorScheme.outline)
                                    .height(2.dp)
                                    .width(dividerWidthDp),
                            )
                        }
                    }
                    Column(
                        modifier = Modifier.align(Alignment.CenterStart),
                    ) {

                        Text(
                            text = item.training.name,
                            fontSize = 24.sp,
                            fontWeight = FontWeight.Bold,
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            val textStyle = TextStyle(fontSize = 20.sp)
                            Text(
                                text = "${item.reps} reps",
                                style = textStyle,
                            )
                            item.weight?.let { weight ->
                                Text(
                                    text = ", $weight kg",
                                    style = textStyle,
                                )
                            }
                            Text(
                                text = ", rest ${item.interval} min",
                                style = textStyle,
                            )
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(
                        onClick = {
                            if (currentSet < item.sets) {
                                checkStatus[currentSet] = CheckType.SUCCESS
                                onSuccess(item)
                                currentSet++
                            }
                        },
                        colors = IconButtonDefaults.iconButtonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                        ),
                        enabled = currentSet < item.sets,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.size(100.dp),
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.thumb_up_24px),
                            contentDescription = null,
                            modifier = Modifier.size(70.dp),
                        )
                    }
                    Spacer(Modifier.requiredWidth(12.dp))
                    IconButton(
                        onClick = {
                            if (currentSet < item.sets) {
                                checkStatus[currentSet] = CheckType.FAIL
                                onFailure(item)
                                currentSet++
                            }
                        },
                        colors = IconButtonDefaults.iconButtonColors(
                            containerColor = MaterialTheme.colorScheme.error,
                            contentColor = MaterialTheme.colorScheme.onError,
                        ),
                        enabled = currentSet < item.sets,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.size(100.dp),
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.thumb_down_24px),
                            contentDescription = null,
                            modifier = Modifier.size(70.dp),
                        )
                    }
                }
            }
        }
    }
}

enum class CheckType {
    SUCCESS, FAIL
}

@Composable
fun FinishScreen(
    onUiAction: (HomeUiState.Finish.UiAction) -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier.fillMaxSize(),
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(
                text = "お疲れ様でした！",
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold,
            )
            Button({
                onUiAction(HomeUiState.Finish.UiAction.Reset)
            }) {
                Text(text = "リセット")
            }
        }
    }
}

@Composable
fun ErrorScreen(modifier: Modifier = Modifier) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier.fillMaxSize(),
    ) {
        Text(
            text = "エラーが発生しました。",
            fontSize = 24.sp,
            fontWeight = FontWeight.Bold,
        )
    }
}

@Composable
fun LoadingScreen(modifier: Modifier = Modifier) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier.fillMaxSize(),
    ) {
        CircularProgressIndicator()
    }
}

@Preview
@Composable
private fun HomeScreenPreview_Success() {
    SimpleWorkoutRecorderTheme {
        Surface {
            HomeScreen(
                uiState = HomeUiState.Success(
                    month = 1,
                    day = 1,
                    menu = TodayTrainingMenu(sampleTrainingMenuItems),
                ),
                onUiAction = { },
            )
        }
    }
}

@Preview
@Composable
private fun HomeScreenPreview_Finish() {
    SimpleWorkoutRecorderTheme {
        Surface {
            HomeScreen(
                uiState = HomeUiState.Finish(
                    month = 1,
                    day = 1,
                ),
                onUiAction = { },
            )
        }
    }
}
