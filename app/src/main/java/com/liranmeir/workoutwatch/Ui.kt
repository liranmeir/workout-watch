package com.liranmeir.workoutwatch

import android.os.SystemClock
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.items
import androidx.wear.compose.foundation.lazy.itemsIndexed
import androidx.wear.compose.material.Button
import androidx.wear.compose.material.ButtonDefaults
import androidx.wear.compose.material.Chip
import androidx.wear.compose.material.ChipDefaults
import androidx.wear.compose.material.CircularProgressIndicator
import androidx.wear.compose.material.MaterialTheme
import androidx.wear.compose.material.Text
import kotlinx.coroutines.delay

private val Accent = Color(0xFFFFB74D)
private val Done = Color(0xFF81C784)

@Composable
fun App(vm: WorkoutViewModel, vibrate: () -> Unit) {
    val screen by vm.screen.collectAsState()
    val restEnded by vm.restEnded.collectAsState()
    LaunchedEffect(restEnded) { if (restEnded > 0) vibrate() }

    // Keep the screen on during a workout so the set and the rest timer stay visible.
    val view = LocalView.current
    val inWorkout = screen is Screen.Workout
    DisposableEffect(inWorkout) {
        view.keepScreenOn = inWorkout
        onDispose { view.keepScreenOn = false }
    }

    MaterialTheme {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            when (val s = screen) {
                Screen.NeedsSetup -> SetupScreen(onRetry = vm::reloadSettings)
                Screen.Loading -> CircularProgressIndicator()
                is Screen.Error -> Message(s.message, "נסה שוב", vm::loadHome)
                is Screen.HomeScreen -> HomeList(s.home, vm::start, vm::resume)
                is Screen.Workout -> WorkoutScreen(s, vm, vibrate)
                is Screen.Finished -> Message("כל הכבוד! ${s.doneCount}/${s.total} סטים", "סגור", vm::loadHome)
            }
        }
    }
}

@Composable
private fun SetupScreen(onRetry: () -> Unit) = Message(
    "צריך להגדיר טוקן דרך adb (ראה README)",
    "נסה שוב",
    onRetry,
)

@Composable
private fun Message(text: String, action: String, onAction: () -> Unit) {
    Column(
        Modifier.padding(horizontal = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(text, textAlign = TextAlign.Center)
        Spacer(Modifier.height(10.dp))
        Chip(onClick = onAction, label = { Text(action) }, colors = ChipDefaults.secondaryChipColors())
    }
}

@Composable
private fun HomeList(home: Home, onStart: (Int) -> Unit, onResume: (Int) -> Unit) {
    ScalingLazyColumn(Modifier.fillMaxSize()) {
        item { Text("אימונים", style = MaterialTheme.typography.title3) }
        home.openSession?.let { open ->
            item {
                Chip(
                    onClick = { onResume(open.id) },
                    label = { Text("המשך: ${open.name}", maxLines = 2) },
                    colors = ChipDefaults.primaryChipColors(backgroundColor = Accent, contentColor = Color.Black),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
        items(home.workouts) { w ->
            val sub = if (w.today) "היום" else w.day?.let { "יום $it" }
            val colors = if (w.today && home.openSession == null) ChipDefaults.primaryChipColors() else ChipDefaults.secondaryChipColors()
            if (sub != null) {
                Chip(
                    onClick = { onStart(w.id) },
                    label = { Text(w.name, maxLines = 2) },
                    secondaryLabel = { Text(sub) },
                    colors = colors,
                    modifier = Modifier.fillMaxWidth(),
                )
            } else {
                Chip(
                    onClick = { onStart(w.id) },
                    label = { Text(w.name, maxLines = 2) },
                    colors = colors,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

@Composable
private fun WorkoutScreen(w: Screen.Workout, vm: WorkoutViewModel, vibrate: () -> Unit) {
    var showList by remember { mutableStateOf(false) }
    when {
        showList -> StepList(w, onPick = { vm.goTo(it); showList = false }, onFinish = vm::finish, onClose = { showList = false })
        w.allDone -> Message("כל הסטים סומנו 💪", "סיים אימון", vm::finish)
        w.restUntil != null -> RestScreen(w, vm)
        else -> StepScreen(w, vm, vibrate, onList = { showList = true })
    }
}

@Composable
private fun StepScreen(w: Screen.Workout, vm: WorkoutViewModel, vibrate: () -> Unit, onList: () -> Unit) {
    val step = w.step ?: return
    val weight = w.weights[step.exerciseId]

    Column(
        Modifier
            .fillMaxSize()
            .padding(horizontal = 14.dp, vertical = 18.dp)
            // Swipe between steps: right-to-left = next, left-to-right = previous.
            .pointerInput(w.index) {
                var dx = 0f
                detectHorizontalDragGestures(
                    onDragStart = { dx = 0f },
                    onDragEnd = {
                        if (dx < -60) vm.goTo(w.index + 1) else if (dx > 60) vm.goTo(w.index - 1)
                    },
                ) { _, amount -> dx += amount }
            },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            "${w.doneCount}/${w.steps.size} · ${step.section}" + if (step.done) " · ✓" else "",
            fontSize = 11.sp,
            color = if (step.done) Done else MaterialTheme.colors.onSurfaceVariant,
            modifier = Modifier.pointerInput(Unit) { detectTapGesturesCompat(onList) },
        )
        Text(
            step.name,
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            stepSubtitle(step.setNumber, step.totalSets, step.reps, step.isCheck),
            fontSize = 13.sp,
            color = Accent,
            textAlign = TextAlign.Center,
        )
        w.pendingError?.let { Text(it, fontSize = 10.sp, color = MaterialTheme.colors.error, textAlign = TextAlign.Center) }

        if (!step.isCheck && step.timedSeconds == null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                SmallButton("−") { vm.changeWeight(false) }
                Text(
                    "${fmtWeight(weight)} ק״ג",
                    fontSize = 15.sp,
                    modifier = Modifier.width(76.dp),
                    textAlign = TextAlign.Center,
                )
                SmallButton("+") { vm.changeWeight(true) }
            }
        } else if (step.timedSeconds != null) {
            HoldTimer(step.timedSeconds * step.timedRounds, key = step.key, onDone = vibrate)
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            SmallButton("☰", onList)
            Button(
                onClick = vm::completeStep,
                colors = ButtonDefaults.primaryButtonColors(backgroundColor = Done, contentColor = Color.Black),
                modifier = Modifier.size(ButtonDefaults.LargeButtonSize),
            ) { Text("✓", fontSize = 24.sp) }
        }
    }
}

/** Tap helper without pulling in another dependency. */
private suspend fun androidx.compose.ui.input.pointer.PointerInputScope.detectTapGesturesCompat(onTap: () -> Unit) =
    androidx.compose.foundation.gestures.detectTapGestures(onTap = { onTap() })

@Composable
private fun SmallButton(label: String, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        colors = ButtonDefaults.secondaryButtonColors(),
        modifier = Modifier.size(ButtonDefaults.ExtraSmallButtonSize),
    ) { Text(label, fontSize = 16.sp) }
}

/** Countdown for timed holds (plank etc.). Tap to start; vibrates at zero. */
@Composable
private fun HoldTimer(totalSeconds: Int, key: String, onDone: () -> Unit) {
    var endsAt by remember(key) { mutableLongStateOf(0L) }
    var now by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    LaunchedEffect(endsAt) {
        if (endsAt == 0L) return@LaunchedEffect
        while (true) {
            now = SystemClock.elapsedRealtime()
            if (now >= endsAt) {
                onDone()
                endsAt = 0L
                break
            }
            delay(200)
        }
    }
    val running = endsAt != 0L
    val left = if (running) (endsAt - now + 999) / 1000 else totalSeconds.toLong()
    Chip(
        onClick = { endsAt = if (running) 0L else SystemClock.elapsedRealtime() + totalSeconds * 1000L },
        label = { Text(if (running) fmtClock(left) else "▶ ${fmtClock(left)}", fontSize = 15.sp) },
        colors = ChipDefaults.secondaryChipColors(),
    )
}

@Composable
private fun RestScreen(w: Screen.Workout, vm: WorkoutViewModel) {
    val until = w.restUntil ?: return
    val prev = w.steps.lastOrNull { it.done && it.restSec > 0 }
    val total = (prev?.restSec ?: 60) * 1000L
    var now by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    LaunchedEffect(until) {
        while (true) {
            now = SystemClock.elapsedRealtime()
            if (now >= until) {
                vm.onRestOver()
                break
            }
            delay(200)
        }
    }
    val leftMs = (until - now).coerceAtLeast(0)
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        CircularProgressIndicator(
            progress = (leftMs.toFloat() / total).coerceIn(0f, 1f),
            modifier = Modifier.fillMaxSize().padding(4.dp),
            indicatorColor = Accent,
            strokeWidth = 6.dp,
        )
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text("מנוחה", fontSize = 13.sp, color = MaterialTheme.colors.onSurfaceVariant)
            Text(fmtClock((leftMs + 999) / 1000), fontSize = 40.sp, fontWeight = FontWeight.Bold)
            w.step?.let {
                Text(
                    "הבא: ${it.name}",
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 28.dp),
                )
            }
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SmallButton("+15") { vm.extendRest(15) }
                SmallButton("⏭") { vm.skipRest() }
            }
        }
    }
}

@Composable
private fun StepList(w: Screen.Workout, onPick: (Int) -> Unit, onFinish: () -> Unit, onClose: () -> Unit) {
    ScalingLazyColumn(Modifier.fillMaxSize()) {
        item { Text(w.state.session.name, style = MaterialTheme.typography.title3, textAlign = TextAlign.Center) }
        itemsIndexed(w.steps) { i, s ->
            Chip(
                onClick = { onPick(i) },
                label = { Text((if (s.done) "✓ " else "") + s.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                secondaryLabel = { Text(stepSubtitle(s.setNumber, s.totalSets, s.reps, s.isCheck), maxLines = 1) },
                colors = when {
                    i == w.index -> ChipDefaults.primaryChipColors()
                    s.done -> ChipDefaults.childChipColors()
                    else -> ChipDefaults.secondaryChipColors()
                },
                modifier = Modifier.fillMaxWidth(),
            )
        }
        item {
            Chip(
                onClick = onFinish,
                label = { Text("סיים אימון") },
                colors = ChipDefaults.primaryChipColors(backgroundColor = Accent, contentColor = Color.Black),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        item { Chip(onClick = onClose, label = { Text("חזרה") }, colors = ChipDefaults.secondaryChipColors()) }
    }
}
