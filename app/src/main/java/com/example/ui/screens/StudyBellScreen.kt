package com.example.ui.screens

import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.VolumeOff
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AttachFile
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.example.R
import com.example.data.DailyStudyGoalDoc
import com.example.ui.components.EmeraldTextField
import com.example.ui.theme.NoorStudyThemeTokens
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray

data class DayConsistencyItem(
    val dateKey: String,
    val dayShortName: String,
    val dayOfMonth: String,
    val isToday: Boolean,
    val isCompleted: Boolean
)

private val IndigoAccent = Color(0xFF4F46E5)
private val IndigoSoft = Color(0xFFEEF2FF)
private val IndigoBorder = Color(0xFFC7D2FE)
private val EmeraldBright = Color(0xFF34D399)
private val EmeraldDark = Color(0xFF059669)
private val EmeraldSoft = Color(0xFFECFDF5)
private val EmeraldBorder = Color(0xFFA7F3D0)
private val AmberSoft = Color(0xFFFFFBEB)
private val AmberBorder = Color(0xFFFDE68A)
private val AmberText = Color(0xFFB45309)

private const val PREFS_GOAL_HISTORY = "noorstudy_goal_history"
private const val PREFS_GOAL_ORDER = "noorstudy_goal_order"

private fun loadCompletedGoalIdsForDate(
    context: Context,
    userId: String,
    dateKey: String
): Set<String> {
    val prefs = context.applicationContext.getSharedPreferences(PREFS_GOAL_HISTORY, Context.MODE_PRIVATE)
    val raw = prefs.getString("history_${userId}_$dateKey", null) ?: return emptySet()
    return runCatching {
        val arr = JSONArray(raw)
        buildSet {
            for (i in 0 until arr.length()) {
                val id = arr.optString(i)
                if (id.isNotBlank()) add(id)
            }
        }
    }.getOrDefault(emptySet())
}

private fun saveCompletedGoalIdsForDate(
    context: Context,
    userId: String,
    dateKey: String,
    goalIds: Set<String>
) {
    val arr = JSONArray()
    goalIds.forEach(arr::put)
    context.applicationContext
        .getSharedPreferences(PREFS_GOAL_HISTORY, Context.MODE_PRIVATE)
        .edit()
        .putString("history_${userId}_$dateKey", arr.toString())
        .apply()
}

private fun loadGoalOrder(context: Context, userId: String): List<String> {
    val prefs = context.applicationContext.getSharedPreferences(PREFS_GOAL_ORDER, Context.MODE_PRIVATE)
    val raw = prefs.getString("order_$userId", null) ?: return emptyList()
    return runCatching {
        val arr = JSONArray(raw)
        (0 until arr.length()).mapNotNull { i -> arr.optString(i).takeIf { it.isNotBlank() } }
    }.getOrDefault(emptyList())
}

private fun saveGoalOrder(context: Context, userId: String, order: List<String>) {
    val arr = JSONArray()
    order.forEach(arr::put)
    context.applicationContext
        .getSharedPreferences(PREFS_GOAL_ORDER, Context.MODE_PRIVATE)
        .edit()
        .putString("order_$userId", arr.toString())
        .apply()
}

private fun reconcileGoalOrder(
    goals: List<DailyStudyGoalDoc>,
    savedOrder: List<String>
): List<DailyStudyGoalDoc> {
    if (goals.isEmpty()) return emptyList()
    val byId = goals.associateBy { it.id }
    val ordered = mutableListOf<DailyStudyGoalDoc>()
    val seen = mutableSetOf<String>()
    for (id in savedOrder) {
        val item = byId[id]
        if (item != null && seen.add(id)) {
            ordered.add(item)
        }
    }
    for (item in goals) {
        if (seen.add(item.id)) {
            ordered.add(item)
        }
    }
    return ordered
}

private fun triggerCelebrationVibration(context: Context) {
    runCatching {
        val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            context.getSystemService(VibratorManager::class.java)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
        if (vibrator?.hasVibrator() == true) {
            val pattern = longArrayOf(0, 90, 60, 110, 60, 180)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator.vibrate(VibrationEffect.createWaveform(pattern, -1))
            } else {
                @Suppress("DEPRECATION")
                vibrator.vibrate(pattern, -1)
            }
        }
    }
}

private fun triggerLightTickVibration(context: Context) {
    runCatching {
        val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            context.getSystemService(VibratorManager::class.java)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
        if (vibrator?.hasVibrator() == true) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator.vibrate(VibrationEffect.createOneShot(20, VibrationEffect.DEFAULT_AMPLITUDE))
            } else {
                @Suppress("DEPRECATION")
                vibrator.vibrate(20)
            }
        }
    }
}

@Suppress("UNUSED_PARAMETER")
@Composable
fun StudyBellScreen(
    currentUserId: String,
    todayDateKey: String,
    dailyGoals: List<DailyStudyGoalDoc>,
    currentStreak: Int,
    bestStreak: Int,
    totalDays: Int,
    isTappedToday: Boolean,
    soundEnabled: Boolean,
    last7Days: List<DayConsistencyItem>,
    onAddDailyGoal: (String) -> Unit,
    onToggleDailyGoal: (DailyStudyGoalDoc) -> Unit,
    onDeleteDailyGoal: (String) -> Unit,
    onToggleCheckInDate: (String) -> Unit,
    onRingStudyBell: () -> Unit,
    onToggleSound: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = NoorStudyThemeTokens.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    // Automatic local-midnight renewal: only auto-advances when user was on previous "today"
    var lastKnownToday by remember { mutableStateOf(todayDateKey) }
    var selectedDateKey by remember { mutableStateOf(todayDateKey) }
    LaunchedEffect(todayDateKey) {
        if (todayDateKey.isNotBlank() && todayDateKey != lastKnownToday) {
            if (selectedDateKey == lastKnownToday) {
                selectedDateKey = todayDateKey
            }
            lastKnownToday = todayDateKey
        }
    }

    val isViewingToday = selectedDateKey == todayDateKey
    val inspectedDay = remember(last7Days, selectedDateKey) {
        last7Days.find { it.dateKey == selectedDateKey }
    }
    val inspectedDateLabel = inspectedDay?.let { "${it.dayShortName}, ${it.dayOfMonth}" } ?: selectedDateKey

    // Persisted goal ordering (shared list order across Move Up/Down & drag-and-drop)
    var savedGoalOrder by remember(currentUserId) {
        mutableStateOf(loadGoalOrder(context, currentUserId))
    }
    val orderedGoals = remember(dailyGoals, savedGoalOrder) {
        reconcileGoalOrder(dailyGoals, savedGoalOrder)
    }

    fun applyNewGoalOrder(newOrderIds: List<String>) {
        savedGoalOrder = newOrderIds
        saveGoalOrder(context, currentUserId, newOrderIds)
    }

    fun moveGoalByDelta(index: Int, delta: Int) {
        val targetIndex = index + delta
        if (index !in orderedGoals.indices || targetIndex !in orderedGoals.indices) return
        val mutable = orderedGoals.map { it.id }.toMutableList()
        val moved = mutable.removeAt(index)
        mutable.add(targetIndex, moved)
        applyNewGoalOrder(mutable)
        triggerLightTickVibration(context)
    }

    // Keep today's checked goal IDs cached locally for past-day history inspection
    LaunchedEffect(currentUserId, todayDateKey, dailyGoals) {
        if (todayDateKey.isNotBlank()) {
            val doneToday = dailyGoals
                .filter { it.completedDateKey == todayDateKey }
                .map { it.id }
                .toSet()
            saveCompletedGoalIdsForDate(context, currentUserId, todayDateKey, doneToday)
        }
    }

    // Reactive per-date checked set for past dates (never snaps back to Today!)
    var pastCheckedIds by remember(currentUserId, selectedDateKey) {
        mutableStateOf(
            if (isViewingToday) emptySet()
            else loadCompletedGoalIdsForDate(context, currentUserId, selectedDateKey)
        )
    }

    val checkedIdsForSelectedDate = remember(isViewingToday, dailyGoals, todayDateKey, pastCheckedIds) {
        if (isViewingToday) {
            dailyGoals.filter { it.completedDateKey == todayDateKey }.map { it.id }.toSet()
        } else {
            pastCheckedIds
        }
    }

    var showAddGoalDialog by remember { mutableStateOf(false) }
    var goalPendingDelete by remember { mutableStateOf<DailyStudyGoalDoc?>(null) }
    var attachmentPendingDelete by remember { mutableStateOf<GoalAttachment?>(null) }

    var attachmentsByGoal by remember(currentUserId) {
        mutableStateOf(loadGoalAttachments(context, currentUserId))
    }
    var sheetGoal by remember { mutableStateOf<DailyStudyGoalDoc?>(null) }
    var attachTargetGoal by remember { mutableStateOf<DailyStudyGoalDoc?>(null) }
    var activePickerGoalId by remember { mutableStateOf<String?>(null) }
    var previewImage by remember { mutableStateOf<GoalAttachment?>(null) }
    var previewVideo by remember { mutableStateOf<GoalAttachment?>(null) }

    fun savePickedAttachment(goalId: String, uri: Uri, fallbackType: GoalAttachmentType) {
        scope.launch {
            Toast.makeText(context, context.getString(R.string.goal_attach_saving), Toast.LENGTH_SHORT).show()
            val saved = withContext(Dispatchers.IO) {
                copyGoalAttachmentToPrivateStorage(context, goalId, uri, fallbackType)
            }
            if (saved != null) {
                val updated = attachmentsByGoal.toMutableMap()
                updated[goalId] = listOf(saved) + updated[goalId].orEmpty()
                attachmentsByGoal = updated
                saveGoalAttachments(context, currentUserId, updated)
                Toast.makeText(context, context.getString(R.string.goal_attach_saved), Toast.LENGTH_SHORT).show()
            } else {
                Toast.makeText(context, context.getString(R.string.goal_attach_failed), Toast.LENGTH_SHORT).show()
            }
        }
    }

    val documentPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        val goalId = activePickerGoalId
        activePickerGoalId = null
        if (uri != null && goalId != null) {
            savePickedAttachment(goalId, uri, GoalAttachmentType.DOC)
        }
    }

    val imagePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        val goalId = activePickerGoalId
        activePickerGoalId = null
        if (uri != null && goalId != null) {
            savePickedAttachment(goalId, uri, GoalAttachmentType.IMAGE)
        }
    }

    val videoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        val goalId = activePickerGoalId
        activePickerGoalId = null
        if (uri != null && goalId != null) {
            savePickedAttachment(goalId, uri, GoalAttachmentType.VIDEO)
        }
    }

    val totalGoals = orderedGoals.size
    val completedGoalsCount = remember(orderedGoals, checkedIdsForSelectedDate) {
        orderedGoals.count { it.id in checkedIdsForSelectedDate }
    }
    val allGoalsDoneForDate = totalGoals > 0 && completedGoalsCount == totalGoals
    val displayCompleted = if (isViewingToday) isTappedToday else (inspectedDay?.isCompleted == true)

    // Energetic auto-ring animation matching HTML @keyframes loudBellRing (950ms)
    // + horizontal locked nudge when tapping an incomplete bell (320ms)
    val bellRotation = remember { Animatable(0f) }
    val bellScale = remember { Animatable(1f) }
    val bellLockedNudgeX = remember { Animatable(0f) }
    var previousCompletedForSelected by remember(selectedDateKey) { mutableStateOf(displayCompleted) }
    var celebrateTick by remember { mutableStateOf(0) }
    var lockedNudgeTick by remember { mutableStateOf(0) }

    LaunchedEffect(displayCompleted, selectedDateKey) {
        val newlyCompleted = displayCompleted && !previousCompletedForSelected
        previousCompletedForSelected = displayCompleted
        if (newlyCompleted) {
            celebrateTick++
            triggerCelebrationVibration(context)
        }
    }

    LaunchedEffect(celebrateTick) {
        if (celebrateTick > 0) {
            launch {
                bellRotation.snapTo(0f)
                bellRotation.animateTo(
                    targetValue = 0f,
                    animationSpec = keyframes {
                        durationMillis = 950
                        0f at 0
                        22f at 95
                        -20f at 209
                        18f at 323
                        -16f at 437
                        12f at 551
                        -8f at 684
                        4f at 817
                        0f at 950
                    }
                )
            }
            launch {
                bellScale.snapTo(1f)
                bellScale.animateTo(
                    targetValue = 1f,
                    animationSpec = keyframes {
                        durationMillis = 950
                        1f at 0
                        1.12f at 150
                        1.10f at 323
                        1.08f at 437
                        1.06f at 551
                        1.03f at 684
                        1.01f at 817
                        1f at 950
                    }
                )
            }
        }
    }

    LaunchedEffect(lockedNudgeTick) {
        if (lockedNudgeTick > 0) {
            bellLockedNudgeX.snapTo(0f)
            bellLockedNudgeX.animateTo(
                targetValue = 0f,
                animationSpec = keyframes {
                    durationMillis = 320
                    0f at 0
                    -6f at 80
                    6f at 160
                    -3.5f at 240
                    0f at 320
                }
            )
        }
    }

    fun handleToggleGoalForSelectedDate(goal: DailyStudyGoalDoc) {
        if (isViewingToday) {
            val wasChecked = goal.completedDateKey == todayDateKey
            onToggleDailyGoal(goal)
            // Strict goal-only: if unchecking a goal on a completed Today, unmark Today too
            if (wasChecked && isTappedToday) {
                onToggleCheckInDate(todayDateKey)
            }
        } else {
            // Stay pinned on past date! Never snap back to Today.
            val currentSet = pastCheckedIds
            val nextSet = if (goal.id in currentSet) currentSet - goal.id else currentSet + goal.id
            pastCheckedIds = nextSet
            saveCompletedGoalIdsForDate(context, currentUserId, selectedDateKey, nextSet)

            val allNowDone = orderedGoals.isNotEmpty() && orderedGoals.all { it.id in nextSet }
            val wasDateCompleted = inspectedDay?.isCompleted == true
            if (allNowDone && !wasDateCompleted) {
                // Auto-mark this past date complete (ViewModel plays loud 3-strike metallic bell)
                onToggleCheckInDate(selectedDateKey)
                Toast.makeText(
                    context,
                    context.getString(R.string.bell_past_day_completed_toast, inspectedDateLabel),
                    Toast.LENGTH_SHORT
                ).show()
            } else if (!allNowDone && wasDateCompleted) {
                // Strict goal-only: unchecking a goal unmarks the past date
                onToggleCheckInDate(selectedDateKey)
            }
        }
    }

    fun handleBellTap() {
        if (displayCompleted) {
            // STRICT UNDO: Uncheck all goals for selectedDate, remove completion, recalculate streaks, stay on selectedDate!
            if (isViewingToday) {
                orderedGoals
                    .filter { it.completedDateKey == todayDateKey }
                    .forEach { goal -> onToggleDailyGoal(goal) }
                saveCompletedGoalIdsForDate(context, currentUserId, todayDateKey, emptySet())
                onToggleCheckInDate(todayDateKey)
            } else {
                pastCheckedIds = emptySet()
                saveCompletedGoalIdsForDate(context, currentUserId, selectedDateKey, emptySet())
                onToggleCheckInDate(selectedDateKey)
            }
            Toast.makeText(
                context,
                context.getString(R.string.bell_undo_toast, inspectedDateLabel),
                Toast.LENGTH_SHORT
            ).show()
        } else {
            // NEVER complete by tapping the bell — play locked nudge & show clear toast!
            lockedNudgeTick++
            triggerLightTickVibration(context)
            val msg = if (totalGoals == 0) {
                context.getString(R.string.bell_no_goals_toast)
            } else {
                val left = (totalGoals - completedGoalsCount).coerceAtLeast(1)
                context.getString(R.string.bell_incomplete_toast, left)
            }
            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
        }
    }

    val rawRingProgress = when {
        displayCompleted -> 1f
        totalGoals > 0 -> completedGoalsCount.toFloat() / totalGoals.toFloat()
        else -> 0f
    }
    val animatedRingProgress by animateFloatAsState(
        targetValue = rawRingProgress.coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 450),
        label = "bell_ring_progress"
    )
    val bellButtonCd = stringResource(R.string.cd_study_bell_button)

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // =================================================================
        // 1. COMPACT TODAY'S STUDY GOALS CARD (AT THE VERY TOP)
        // =================================================================
        GoalsTopCard(
            goals = orderedGoals,
            isViewingToday = isViewingToday,
            inspectedDateLabel = inspectedDateLabel,
            checkedIds = checkedIdsForSelectedDate,
            attachmentsByGoal = attachmentsByGoal,
            onJumpToToday = { selectedDateKey = todayDateKey },
            onOpenAddGoal = { showAddGoalDialog = true },
            onToggleGoal = ::handleToggleGoalForSelectedDate,
            onMoveGoal = ::moveGoalByDelta,
            onOpenAttachmentsSheet = { goal -> sheetGoal = goal },
            onRequestDeleteGoal = { goal -> goalPendingDelete = goal }
        )

        // =================================================================
        // 2. SEAMLESS LIGHT-THEME BELL & STREAK CARD WITH CIRCULAR RING
        // =================================================================
        val streakCardBg = if (displayCompleted) {
            Brush.verticalGradient(colors = listOf(Color.White, Color(0xFFF0FDF9)))
        } else {
            Brush.verticalGradient(colors = listOf(Color.White, Color(0xFFF8FAFC)))
        }
        val streakCardBorder = if (displayCompleted) EmeraldBorder else colors.cardBorder

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(22.dp))
                .background(streakCardBg)
                .border(1.dp, streakCardBorder, RoundedCornerShape(22.dp))
                .padding(horizontal = 16.dp, vertical = 18.dp)
                .testTag("streak_hero_card")
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.bell_section_eyebrow),
                    color = colors.textMuted,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 0.8.sp
                )

                Row(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(50))
                        .background(if (soundEnabled) colors.cardSurface else colors.buttonSurface)
                        .border(1.dp, colors.cardBorder, RoundedCornerShape(50))
                        .clickable(onClick = onToggleSound)
                        .padding(horizontal = 11.dp, vertical = 6.dp)
                        .testTag("toggle_sound_button"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(
                        imageVector = if (soundEnabled) {
                            Icons.AutoMirrored.Outlined.VolumeUp
                        } else {
                            Icons.AutoMirrored.Outlined.VolumeOff
                        },
                        contentDescription = stringResource(R.string.cd_toggle_sound),
                        tint = if (soundEnabled) colors.textPrimary else colors.textMuted,
                        modifier = Modifier.size(15.dp)
                    )
                    Text(
                        text = if (soundEnabled) {
                            stringResource(R.string.bell_sound_on)
                        } else {
                            stringResource(R.string.bell_sound_muted)
                        },
                        color = if (soundEnabled) colors.textSecondary else colors.textMuted,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .size(112.dp)
                        .graphicsLayer {
                            translationX = bellLockedNudgeX.value * density
                        }
                        .clip(CircleShape)
                        .semantics { contentDescription = bellButtonCd }
                        .clickable(
                            role = Role.Button,
                            onClick = ::handleBellTap
                        )
                        .testTag("bell_button"),
                    contentAlignment = Alignment.Center
                ) {
                    val ringBrush = if (displayCompleted) {
                        Brush.linearGradient(colors = listOf(colors.bellGreen, EmeraldBright))
                    } else {
                        Brush.linearGradient(colors = listOf(colors.gold, IndigoAccent))
                    }
                    Canvas(modifier = Modifier.size(112.dp)) {
                        val strokeWidth = 7.dp.toPx()
                        val inset = strokeWidth / 2f
                        drawArc(
                            color = Color(0xFFE2E8F0),
                            startAngle = -90f,
                            sweepAngle = 360f,
                            useCenter = false,
                            topLeft = Offset(inset, inset),
                            size = Size(size.width - strokeWidth, size.height - strokeWidth),
                            style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                        )
                        if (animatedRingProgress > 0f) {
                            drawArc(
                                brush = ringBrush,
                                startAngle = -90f,
                                sweepAngle = 360f * animatedRingProgress,
                                useCenter = false,
                                topLeft = Offset(inset, inset),
                                size = Size(size.width - strokeWidth, size.height - strokeWidth),
                                style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                            )
                        }
                    }

                    val innerBg by animateColorAsState(
                        targetValue = if (displayCompleted) EmeraldSoft else Color(0xFFF1F5F9),
                        animationSpec = tween(250),
                        label = "bell_inner_bg"
                    )
                    val innerTint by animateColorAsState(
                        targetValue = if (displayCompleted) EmeraldDark else colors.textMuted,
                        animationSpec = tween(250),
                        label = "bell_inner_tint"
                    )

                    // Soft emerald outer glow halo when completed (matches HTML box-shadow)
                    if (displayCompleted) {
                        Box(
                            modifier = Modifier
                                .size(90.dp)
                                .clip(CircleShape)
                                .background(colors.bellGreen.copy(alpha = 0.12f))
                        )
                    }

                    Box(
                        modifier = Modifier
                            .size(78.dp)
                            .scale(bellScale.value)
                            .clip(CircleShape)
                            .background(innerBg),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (displayCompleted) {
                                Icons.Rounded.Check
                            } else {
                                Icons.Outlined.Notifications
                            },
                            contentDescription = null,
                            tint = innerTint,
                            modifier = Modifier
                                .size(34.dp)
                                .rotate(bellRotation.value)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                Text(
                    text = when {
                        !isViewingToday && displayCompleted -> stringResource(R.string.bell_status_history_done)
                        !isViewingToday -> stringResource(R.string.bell_status_history_missed)
                        displayCompleted -> stringResource(R.string.bell_status_done_title)
                        totalGoals > 0 -> stringResource(R.string.bell_status_pending_title)
                        else -> stringResource(R.string.bell_status_empty_title)
                    },
                    color = if (displayCompleted) EmeraldDark else colors.textPrimary,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.ExtraBold,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(3.dp))

                Text(
                    text = when {
                        displayCompleted -> stringResource(R.string.bell_tap_to_undo_hint)
                        !isViewingToday && totalGoals > 0 -> stringResource(R.string.bell_status_waiting_goals, totalGoals)
                        !isViewingToday -> inspectedDateLabel
                        totalGoals > 0 -> stringResource(R.string.bell_status_waiting_goals, totalGoals)
                        else -> stringResource(R.string.bell_status_add_or_tap)
                    },
                    color = if (displayCompleted) EmeraldDark else colors.textSecondary,
                    fontSize = 12.sp,
                    fontWeight = if (displayCompleted) FontWeight.Bold else FontWeight.Normal,
                    textAlign = TextAlign.Center,
                    lineHeight = 17.sp,
                    modifier = Modifier
                        .padding(horizontal = 12.dp)
                        .testTag("bell_status")
                )

                if (displayCompleted) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(50))
                            .background(colors.dangerSoft)
                            .border(1.dp, Color(0xFFFECACA), RoundedCornerShape(50))
                            .clickable(role = Role.Button, onClick = ::handleBellTap)
                            .padding(horizontal = 12.dp, vertical = 5.dp)
                            .testTag("bell_undo_pill"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "↺ ${stringResource(R.string.bell_undo_pill_label)}",
                            color = colors.danger,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))
            HorizontalDivider(thickness = 1.dp, color = colors.cardBorder)
            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(9.dp)
            ) {
                PastelStatTile(
                    label = stringResource(R.string.streak_mini_current),
                    value = currentStreak.toString(),
                    bgColor = AmberSoft,
                    borderColor = AmberBorder,
                    valueColor = AmberText,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("stat_current_streak")
                )
                PastelStatTile(
                    label = stringResource(R.string.streak_mini_best),
                    value = bestStreak.toString(),
                    bgColor = colors.goldBadgeFill,
                    borderColor = colors.goldBadgeBorder,
                    valueColor = colors.goldBright,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("stat_best_streak")
                )
                PastelStatTile(
                    label = stringResource(R.string.streak_mini_total),
                    value = totalDays.toString(),
                    bgColor = EmeraldSoft,
                    borderColor = EmeraldBorder,
                    valueColor = EmeraldDark,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("stat_total_days")
                )
            }
        }

        // =================================================================
        // 3. LAST 7 DAYS CARD (INSPECT DATE ONLY — NO AUTO-COMPLETE!)
        // =================================================================
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(22.dp))
                .background(colors.cardSurface)
                .border(1.dp, colors.cardBorder, RoundedCornerShape(22.dp))
                .padding(16.dp)
                .testTag("last_7_days_card")
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.last_7_days_title),
                    color = colors.textPrimary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.ExtraBold
                )
                Text(
                    text = stringResource(R.string.days_inspect_hint),
                    color = colors.gold,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                last7Days.forEach { day ->
                    DayInspectChip(
                        day = day,
                        isSelected = day.dateKey == selectedDateKey,
                        onSelect = { selectedDateKey = day.dateKey },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }

    if (showAddGoalDialog) {
        AddDailyGoalDialog(
            onDismiss = { showAddGoalDialog = false },
            onConfirm = { title ->
                onAddDailyGoal(title)
                showAddGoalDialog = false
            }
        )
    }

    val pendingDelete = goalPendingDelete
    if (pendingDelete != null) {
        ConfirmDeleteGoalDialog(
            goalTitle = pendingDelete.title,
            onDismiss = { goalPendingDelete = null },
            onConfirm = {
                val id = pendingDelete.id
                goalPendingDelete = null
                attachmentsByGoal = deleteAllAttachmentsForGoal(
                    context = context,
                    userId = currentUserId,
                    goalId = id,
                    currentMap = attachmentsByGoal
                )
                applyNewGoalOrder(savedGoalOrder.filterNot { it == id })
                onDeleteDailyGoal(id)
            }
        )
    }

    val pendingAttachDelete = attachmentPendingDelete
    if (pendingAttachDelete != null) {
        ConfirmDeleteAttachmentDialog(
            attachmentName = pendingAttachDelete.name,
            onDismiss = { attachmentPendingDelete = null },
            onConfirm = {
                val target = pendingAttachDelete
                attachmentPendingDelete = null
                deleteGoalAttachmentFile(target)
                val updated = attachmentsByGoal.toMutableMap()
                val remaining = updated[target.goalId].orEmpty().filterNot { it.id == target.id }
                if (remaining.isEmpty()) updated.remove(target.goalId) else updated[target.goalId] = remaining
                attachmentsByGoal = updated
                saveGoalAttachments(context, currentUserId, updated)
            }
        )
    }

    val activeSheetGoal = sheetGoal
    if (activeSheetGoal != null) {
        GoalAttachmentsSheet(
            goalTitle = activeSheetGoal.title,
            attachments = attachmentsByGoal[activeSheetGoal.id].orEmpty(),
            onDismiss = { sheetGoal = null },
            onAddClick = { attachTargetGoal = activeSheetGoal },
            onOpenAttachment = { attachment ->
                when (attachment.type) {
                    GoalAttachmentType.IMAGE -> previewImage = attachment
                    GoalAttachmentType.VIDEO -> previewVideo = attachment
                    GoalAttachmentType.PDF, GoalAttachmentType.DOC -> openGoalDocument(context, attachment)
                }
            },
            onRemoveAttachment = { attachment ->
                attachmentPendingDelete = attachment
            }
        )
    }

    val targetGoal = attachTargetGoal
    if (targetGoal != null) {
        GoalAttachmentPickerDialog(
            goalTitle = targetGoal.title,
            onDismiss = { attachTargetGoal = null },
            onPickDocument = {
                activePickerGoalId = targetGoal.id
                attachTargetGoal = null
                documentPickerLauncher.launch(
                    arrayOf(
                        "application/pdf",
                        "application/msword",
                        "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
                        "application/vnd.ms-powerpoint",
                        "application/vnd.openxmlformats-officedocument.presentationml.presentation",
                        "text/plain"
                    )
                )
            },
            onPickImage = {
                activePickerGoalId = targetGoal.id
                attachTargetGoal = null
                imagePickerLauncher.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                )
            },
            onPickVideo = {
                activePickerGoalId = targetGoal.id
                attachTargetGoal = null
                videoPickerLauncher.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
                )
            }
        )
    }

    val activeImage = previewImage
    if (activeImage != null) {
        GoalImagePreviewDialog(
            attachment = activeImage,
            onDismiss = { previewImage = null }
        )
    }

    val activeVideo = previewVideo
    if (activeVideo != null) {
        GoalVideoPreviewDialog(
            attachment = activeVideo,
            onDismiss = { previewVideo = null }
        )
    }
}

@Composable
private fun GoalsTopCard(
    goals: List<DailyStudyGoalDoc>,
    isViewingToday: Boolean,
    inspectedDateLabel: String,
    checkedIds: Set<String>,
    attachmentsByGoal: Map<String, List<GoalAttachment>>,
    onJumpToToday: () -> Unit,
    onOpenAddGoal: () -> Unit,
    onToggleGoal: (DailyStudyGoalDoc) -> Unit,
    onMoveGoal: (index: Int, delta: Int) -> Unit,
    onOpenAttachmentsSheet: (DailyStudyGoalDoc) -> Unit,
    onRequestDeleteGoal: (DailyStudyGoalDoc) -> Unit
) {
    val colors = NoorStudyThemeTokens.colors
    val density = LocalDensity.current
    val rowSwapThresholdPx = with(density) { 64.dp.toPx() }
    var draggingGoalId by remember { mutableStateOf<String?>(null) }
    var dragOffsetY by remember { mutableFloatStateOf(0f) }

    val totalGoals = goals.size
    val completedGoals = remember(goals, checkedIds) {
        goals.count { it.id in checkedIds }
    }
    val allDone = totalGoals > 0 && completedGoals == totalGoals
    val percent = if (totalGoals > 0) ((completedGoals * 100f) / totalGoals).toInt() else 0
    val animatedProgress by animateFloatAsState(
        targetValue = if (totalGoals > 0) completedGoals.toFloat() / totalGoals.toFloat() else 0f,
        animationSpec = tween(durationMillis = 350),
        label = "goals_progress_fill"
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(colors.cardSurface)
            .border(1.dp, colors.cardBorder, RoundedCornerShape(22.dp))
            .padding(16.dp)
            .testTag("today_study_goals_card"),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.weight(1f)
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(colors.goldBadgeFill),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Flag,
                        contentDescription = null,
                        tint = colors.gold,
                        modifier = Modifier.size(19.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (isViewingToday) {
                            stringResource(R.string.goals_card_title)
                        } else {
                            stringResource(R.string.goals_past_card_title)
                        },
                        color = colors.textPrimary,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = when {
                            !isViewingToday -> inspectedDateLabel
                            totalGoals == 0 -> stringResource(R.string.goals_subtitle_empty)
                            else -> stringResource(R.string.goals_subtitle_count, totalGoals)
                        },
                        color = colors.textMuted,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Spacer(modifier = Modifier.width(8.dp))

            Row(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(12.dp))
                    .background(Brush.linearGradient(colors = listOf(colors.gold, IndigoAccent)))
                    .clickable(onClick = onOpenAddGoal)
                    .padding(horizontal = 13.dp, vertical = 9.dp)
                    .testTag("add_daily_goal_button"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.Add,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = stringResource(R.string.goals_add_button),
                    color = Color.White,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        if (!isViewingToday) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(AmberSoft)
                    .border(1.dp, AmberBorder, RoundedCornerShape(12.dp))
                    .padding(horizontal = 12.dp, vertical = 8.dp)
                    .testTag("goals_history_banner"),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.goals_history_banner, inspectedDateLabel),
                    color = AmberText,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(colors.goldBadgeFill)
                        .border(1.dp, colors.goldBadgeBorder, RoundedCornerShape(50))
                        .clickable(onClick = onJumpToToday)
                        .padding(horizontal = 11.dp, vertical = 5.dp)
                        .testTag("goals_jump_today_button")
                ) {
                    Text(
                        text = stringResource(R.string.goals_jump_today),
                        color = colors.goldBright,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        if (goals.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(colors.deepInset)
                    .border(1.dp, colors.cardBorder, RoundedCornerShape(14.dp))
                    .padding(vertical = 18.dp, horizontal = 14.dp)
                    .testTag("goals_empty_state"),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = stringResource(R.string.goals_empty_hint),
                    color = colors.textMuted,
                    fontSize = 13.sp,
                    textAlign = TextAlign.Center,
                    lineHeight = 19.sp
                )
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(colors.deepInset)
                    .border(1.dp, colors.cardBorder, RoundedCornerShape(14.dp))
                    .padding(horizontal = 12.dp, vertical = 10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.goals_progress_left, completedGoals, totalGoals),
                        color = colors.textBody,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.testTag("goals_progress_text")
                    )
                    Text(
                        text = if (allDone) {
                            stringResource(R.string.goals_progress_all_done)
                        } else {
                            stringResource(R.string.goals_progress_percent, percent)
                        },
                        color = if (allDone) EmeraldDark else colors.gold,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
                Spacer(modifier = Modifier.height(7.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(50))
                        .background(colors.cardBorder)
                        .testTag("goals_progress_bar")
                ) {
                    if (animatedProgress > 0f) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(animatedProgress)
                                .height(6.dp)
                                .clip(RoundedCornerShape(50))
                                .background(
                                    if (allDone) {
                                        Brush.horizontalGradient(listOf(colors.bellGreen, EmeraldBright))
                                    } else {
                                        Brush.horizontalGradient(listOf(colors.gold, IndigoAccent))
                                    }
                                )
                        )
                    }
                }
            }

            if (goals.size > 1) {
                Text(
                    text = stringResource(R.string.goals_reorder_hint),
                    color = colors.textMuted,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.padding(horizontal = 2.dp)
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                goals.forEachIndexed { index, goal ->
                    val isChecked = goal.id in checkedIds
                    val fileCount = attachmentsByGoal[goal.id]?.size ?: 0
                    val isDragging = draggingGoalId == goal.id
                    CompactGoalRow(
                        goal = goal,
                        isChecked = isChecked,
                        fileCount = fileCount,
                        canMoveUp = index > 0,
                        canMoveDown = index < goals.lastIndex,
                        isDragging = isDragging,
                        dragTranslationY = if (isDragging) dragOffsetY else 0f,
                        onToggle = { onToggleGoal(goal) },
                        onMoveUp = { onMoveGoal(index, -1) },
                        onMoveDown = { onMoveGoal(index, 1) },
                        onOpenSheet = { onOpenAttachmentsSheet(goal) },
                        onDelete = { onRequestDeleteGoal(goal) },
                        modifier = Modifier.pointerInput(goal.id, goals.size) {
                            detectDragGesturesAfterLongPress(
                                onDragStart = {
                                    draggingGoalId = goal.id
                                    dragOffsetY = 0f
                                },
                                onDragEnd = {
                                    draggingGoalId = null
                                    dragOffsetY = 0f
                                },
                                onDragCancel = {
                                    draggingGoalId = null
                                    dragOffsetY = 0f
                                },
                                onDrag = { change, dragAmount ->
                                    change.consume()
                                    dragOffsetY += dragAmount.y
                                    val currentIndex = goals.indexOfFirst { it.id == goal.id }
                                    if (currentIndex >= 0) {
                                        if (dragOffsetY > rowSwapThresholdPx && currentIndex < goals.lastIndex) {
                                            onMoveGoal(currentIndex, 1)
                                            dragOffsetY -= rowSwapThresholdPx
                                        } else if (dragOffsetY < -rowSwapThresholdPx && currentIndex > 0) {
                                            onMoveGoal(currentIndex, -1)
                                            dragOffsetY += rowSwapThresholdPx
                                        }
                                    }
                                }
                            )
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun CompactGoalRow(
    goal: DailyStudyGoalDoc,
    isChecked: Boolean,
    fileCount: Int,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    isDragging: Boolean,
    dragTranslationY: Float,
    onToggle: () -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onOpenSheet: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = NoorStudyThemeTokens.colors
    val rowBg by animateColorAsState(
        targetValue = if (isChecked) EmeraldSoft else colors.cardSurface,
        animationSpec = tween(200),
        label = "goal_row_bg"
    )
    val rowBorder by animateColorAsState(
        targetValue = when {
            isDragging -> colors.gold
            isChecked -> EmeraldBorder
            else -> colors.cardBorder
        },
        animationSpec = tween(200),
        label = "goal_row_border"
    )
    val checkBg by animateColorAsState(
        targetValue = if (isChecked) colors.bellGreen else Color.White,
        animationSpec = tween(180),
        label = "goal_chk_bg"
    )
    val checkBorder by animateColorAsState(
        targetValue = if (isChecked) colors.bellGreen else Color(0xFFCBD5E1),
        animationSpec = tween(180),
        label = "goal_chk_border"
    )
    val checkScale by animateFloatAsState(
        targetValue = if (isChecked) 1.06f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "goal_chk_scale"
    )

    Row(
        modifier = modifier
            .fillMaxWidth()
            .zIndex(if (isDragging) 10f else 0f)
            .graphicsLayer {
                translationY = dragTranslationY
                alpha = if (isDragging) 0.72f else 1f
                scaleX = if (isDragging) 1.02f else 1f
                scaleY = if (isDragging) 1.02f else 1f
                shadowElevation = if (isDragging) 16f else 0f
            }
            .clip(RoundedCornerShape(16.dp))
            .background(rowBg)
            .border(if (isDragging) 1.5.dp else 1.dp, rowBorder, RoundedCornerShape(16.dp))
            .padding(start = 6.dp, end = 2.dp, top = 4.dp, bottom = 4.dp)
            .testTag("daily_goal_row_${goal.id}"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Left-side compact Move Up (▲) & Move Down (▼) controls matching HTML .reorder-col
        if (canMoveUp || canMoveDown) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(3.dp),
                modifier = Modifier.padding(end = 2.dp)
            ) {
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .size(22.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(if (canMoveUp) colors.deepInset else Color.Transparent)
                        .border(
                            width = 1.dp,
                            color = if (canMoveUp) colors.cardBorder else Color.Transparent,
                            shape = RoundedCornerShape(6.dp)
                        )
                        .clickable(enabled = canMoveUp, onClick = onMoveUp)
                        .testTag("daily_goal_up_${goal.id}"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.KeyboardArrowUp,
                        contentDescription = stringResource(R.string.cd_move_goal_up),
                        tint = if (canMoveUp) colors.textSecondary else colors.textMuted.copy(alpha = 0.28f),
                        modifier = Modifier.size(15.dp)
                    )
                }
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .size(22.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(if (canMoveDown) colors.deepInset else Color.Transparent)
                        .border(
                            width = 1.dp,
                            color = if (canMoveDown) colors.cardBorder else Color.Transparent,
                            shape = RoundedCornerShape(6.dp)
                        )
                        .clickable(enabled = canMoveDown, onClick = onMoveDown)
                        .testTag("daily_goal_down_${goal.id}"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.KeyboardArrowDown,
                        contentDescription = stringResource(R.string.cd_move_goal_down),
                        tint = if (canMoveDown) colors.textSecondary else colors.textMuted.copy(alpha = 0.28f),
                        modifier = Modifier.size(15.dp)
                    )
                }
            }
        }

        Row(
            modifier = Modifier
                .weight(1f)
                .clickable(onClick = onToggle),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .testTag("daily_goal_checkbox_${goal.id}"),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(22.dp)
                        .scale(checkScale)
                        .clip(RoundedCornerShape(7.dp))
                        .background(checkBg)
                        .border(2.dp, checkBorder, RoundedCornerShape(7.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    if (isChecked) {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = stringResource(R.string.cd_toggle_goal),
                            tint = Color.White,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }
            }

            Text(
                text = goal.title,
                color = if (isChecked) EmeraldDark else colors.textPrimary,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                textDecoration = if (isChecked) TextDecoration.LineThrough else TextDecoration.None,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 4.dp)
            )
        }

        // Compact Attach Pill (opens GoalAttachmentsSheet)
        Row(
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .clip(RoundedCornerShape(50))
                .background(if (fileCount > 0) IndigoSoft else colors.goldBadgeFill)
                .border(
                    width = 1.dp,
                    color = if (fileCount > 0) IndigoBorder else colors.goldBadgeBorder,
                    shape = RoundedCornerShape(50)
                )
                .clickable(onClick = onOpenSheet)
                .padding(horizontal = 9.dp, vertical = 6.dp)
                .testTag("daily_goal_attach_${goal.id}"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Icon(
                imageVector = Icons.Outlined.AttachFile,
                contentDescription = null,
                tint = if (fileCount > 0) IndigoAccent else colors.goldBright,
                modifier = Modifier.size(14.dp)
            )
            Text(
                text = if (fileCount > 0) {
                    stringResource(R.string.goals_files_pill_count, fileCount)
                } else {
                    stringResource(R.string.goals_attach_button)
                },
                color = if (fileCount > 0) IndigoAccent else colors.goldBright,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1
            )
        }

        IconButton(
            onClick = onDelete,
            modifier = Modifier.testTag("daily_goal_delete_${goal.id}")
        ) {
            Icon(
                imageVector = Icons.Outlined.DeleteOutline,
                contentDescription = stringResource(R.string.cd_delete_goal),
                tint = Color(0xFF94A3B8),
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
private fun PastelStatTile(
    label: String,
    value: String,
    bgColor: Color,
    borderColor: Color,
    valueColor: Color,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(bgColor)
            .border(1.dp, borderColor, RoundedCornerShape(14.dp))
            .padding(horizontal = 6.dp, vertical = 11.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(
            text = value,
            color = valueColor,
            fontSize = 20.sp,
            fontWeight = FontWeight.Black,
            style = TextStyle(fontFeatureSettings = "tnum")
        )
        Text(
            text = label.uppercase(),
            color = Color(0xFF64748B),
            fontSize = 10.sp,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = 0.6.sp,
            maxLines = 1
        )
    }
}

@Composable
private fun DayInspectChip(
    day: DayConsistencyItem,
    isSelected: Boolean,
    onSelect: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = NoorStudyThemeTokens.colors
    val shape = RoundedCornerShape(14.dp)
    val bgColor = when {
        isSelected && day.isCompleted -> Color(0xFFD1FAE5)
        isSelected -> colors.goldBadgeFill
        day.isCompleted -> EmeraldSoft
        else -> colors.cardSurface
    }
    val borderColor = when {
        isSelected && day.isCompleted -> EmeraldDark
        isSelected -> colors.gold
        day.isCompleted -> EmeraldBorder
        else -> colors.cardBorder
    }
    val wkColor = when {
        isSelected && day.isCompleted -> EmeraldDark
        isSelected -> colors.goldBright
        else -> colors.textMuted
    }

    Column(
        modifier = modifier
            .clip(shape)
            .background(bgColor)
            .border(if (isSelected) 2.dp else 1.dp, borderColor, shape)
            .clickable(role = Role.Button, onClick = onSelect)
            .defaultMinSize(minHeight = 62.dp)
            .padding(horizontal = 2.dp, vertical = 8.dp)
            .testTag("consistency_day_${day.dateKey}"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Text(
            text = day.dayShortName,
            color = wkColor,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1
        )
        Text(
            text = day.dayOfMonth,
            color = colors.textPrimary,
            fontSize = 15.sp,
            fontWeight = FontWeight.Black,
            maxLines = 1
        )
        Box(
            modifier = Modifier.height(14.dp),
            contentAlignment = Alignment.Center
        ) {
            if (day.isCompleted) {
                Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = stringResource(R.string.cd_checked_in),
                    tint = EmeraldDark,
                    modifier = Modifier.size(13.dp)
                )
            } else {
                Text(
                    text = "·",
                    color = colors.textMuted,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
private fun AddDailyGoalDialog(
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    val colors = NoorStudyThemeTokens.colors
    var goalInput by remember { mutableStateOf("") }
    val suggestions = listOf("2 hrs Physics", "Revise Notes", "Solve 20 MCQs", "Chemistry Formulas")

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.cardSurface,
        shape = RoundedCornerShape(22.dp),
        titleContentColor = colors.textPrimary,
        textContentColor = colors.textSecondary,
        title = {
            Text(
                text = stringResource(R.string.dialog_add_goal_title),
                fontWeight = FontWeight.ExtraBold,
                fontSize = 18.sp
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                EmeraldTextField(
                    value = goalInput,
                    onValueChange = { goalInput = it },
                    placeholder = stringResource(R.string.placeholder_goal_title),
                    modifier = Modifier.testTag("dialog_goal_title_input")
                )

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = stringResource(R.string.goals_quick_suggestions),
                        color = colors.textSecondary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        suggestions.forEach { idea ->
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(colors.buttonSurface)
                                    .border(1.dp, colors.buttonBorder, RoundedCornerShape(50))
                                    .clickable { goalInput = idea }
                                    .padding(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                Text(
                                    text = idea,
                                    color = colors.textBody,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    if (goalInput.isNotBlank()) {
                        onConfirm(goalInput)
                    }
                },
                enabled = goalInput.isNotBlank(),
                modifier = Modifier.testTag("dialog_goal_save_button")
            ) {
                Text(
                    text = stringResource(R.string.btn_save),
                    color = if (goalInput.isNotBlank()) colors.gold else colors.textMuted,
                    fontWeight = FontWeight.Bold
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(
                    text = stringResource(R.string.action_cancel),
                    color = colors.textSecondary
                )
            }
        }
    )
}
