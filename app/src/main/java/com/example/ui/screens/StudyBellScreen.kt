package com.example.ui.screens

import android.net.Uri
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
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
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
import com.example.R
import com.example.data.DailyStudyGoalDoc
import com.example.ui.components.EmeraldCard
import com.example.ui.components.EmeraldTextField
import com.example.ui.components.GoldButton
import com.example.ui.theme.NoorStudyThemeTokens
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class DayConsistencyItem(
    val dateKey: String,
    val dayShortName: String,
    val dayOfMonth: String,
    val isToday: Boolean,
    val isCompleted: Boolean
)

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

    var showAddGoalDialog by remember { mutableStateOf(false) }
    var attachmentsByGoal by remember(currentUserId) {
        mutableStateOf(loadGoalAttachments(context, currentUserId))
    }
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
                val existing = updated[goalId].orEmpty()
                updated[goalId] = listOf(saved) + existing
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

    // Auto-ring swing + scale animation matching HTML @keyframes bellRing
    val bellRotation = remember { Animatable(0f) }
    val bellScale = remember { Animatable(1f) }
    var previousTappedToday by remember { mutableStateOf(isTappedToday) }
    var manualRingTick by remember { mutableStateOf(0) }

    LaunchedEffect(isTappedToday, manualRingTick) {
        val newlyCompleted = isTappedToday && !previousTappedToday
        previousTappedToday = isTappedToday
        if (newlyCompleted || manualRingTick > 0) {
            launch {
                bellRotation.snapTo(0f)
                bellRotation.animateTo(
                    targetValue = 0f,
                    animationSpec = keyframes {
                        durationMillis = 750
                        0f at 0
                        16f at 112
                        -16f at 225
                        12f at 337
                        -10f at 450
                        6f at 562
                        0f at 750
                    }
                )
            }
            launch {
                bellScale.snapTo(1f)
                bellScale.animateTo(
                    targetValue = 1f,
                    animationSpec = keyframes {
                        durationMillis = 750
                        1f at 0
                        1.08f at 160
                        1.05f at 340
                        1.02f at 560
                        1f at 750
                    }
                )
            }
        }
    }

    val ringAccent by animateColorAsState(
        targetValue = if (isTappedToday) colors.bellGreen else colors.amberBright,
        animationSpec = tween(300),
        label = "ringAccent"
    )
    val bellButtonCd = stringResource(R.string.cd_study_bell_button)

    val completedGoalsCount = remember(dailyGoals, todayDateKey) {
        dailyGoals.count { it.completedDateKey == todayDateKey }
    }
    val allGoalsDone = dailyGoals.isNotEmpty() && completedGoalsCount == dailyGoals.size

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // =================================================================
        // 1. TODAY'S STUDY GOALS AT THE VERY TOP (+ Add Goal & per-goal Add)
        // =================================================================
        TodayStudyGoalsCard(
            todayDateKey = todayDateKey,
            goals = dailyGoals,
            attachmentsByGoal = attachmentsByGoal,
            onOpenAddGoal = { showAddGoalDialog = true },
            onToggleGoal = onToggleDailyGoal,
            onDeleteGoal = { goalId ->
                attachmentsByGoal = deleteAllAttachmentsForGoal(
                    context = context,
                    userId = currentUserId,
                    goalId = goalId,
                    currentMap = attachmentsByGoal
                )
                onDeleteDailyGoal(goalId)
            },
            onOpenAttachDialog = { goal -> attachTargetGoal = goal },
            onOpenAttachment = { attachment ->
                when (attachment.type) {
                    GoalAttachmentType.IMAGE -> previewImage = attachment
                    GoalAttachmentType.VIDEO -> previewVideo = attachment
                    GoalAttachmentType.PDF, GoalAttachmentType.DOC -> openGoalDocument(context, attachment)
                }
            },
            onRemoveAttachment = { attachment ->
                deleteGoalAttachmentFile(attachment)
                val updated = attachmentsByGoal.toMutableMap()
                val remaining = updated[attachment.goalId].orEmpty().filterNot { it.id == attachment.id }
                if (remaining.isEmpty()) {
                    updated.remove(attachment.goalId)
                } else {
                    updated[attachment.goalId] = remaining
                }
                attachmentsByGoal = updated
                saveGoalAttachments(context, currentUserId, updated)
            }
        )

        // =================================================================
        // 2. DARK BELL COMPLETION HERO BELOW GOALS (Auto-rings on completion)
        // =================================================================
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(22.dp))
                .background(
                    Brush.linearGradient(
                        colors = listOf(colors.darkHeroStart, colors.darkHeroEnd)
                    )
                )
                .padding(horizontal = 18.dp, vertical = 20.dp)
                .testTag("streak_hero_card")
        ) {
            // Top-right sound toggle
            IconButton(
                onClick = onToggleSound,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color.White.copy(alpha = 0.1f))
                    .testTag("toggle_sound_button")
            ) {
                Icon(
                    imageVector = if (soundEnabled) {
                        Icons.AutoMirrored.Outlined.VolumeUp
                    } else {
                        Icons.AutoMirrored.Outlined.VolumeOff
                    },
                    contentDescription = stringResource(R.string.cd_toggle_sound),
                    tint = if (soundEnabled) colors.bellGreen else Color.White.copy(alpha = 0.7f),
                    modifier = Modifier.size(20.dp)
                )
            }

            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .size(92.dp)
                        .scale(bellScale.value)
                        .rotate(bellRotation.value)
                        .clip(CircleShape)
                        .background(
                            if (isTappedToday) {
                                colors.bellGreen.copy(alpha = 0.24f)
                            } else {
                                colors.amberBright.copy(alpha = 0.14f)
                            }
                        )
                        .border(3.dp, ringAccent, CircleShape)
                        .semantics { contentDescription = bellButtonCd }
                        .clickable(
                            role = Role.Button,
                            onClick = {
                                manualRingTick++
                                if (!isTappedToday) {
                                    onRingStudyBell()
                                }
                            }
                        )
                        .testTag("bell_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isTappedToday) {
                            Icons.Rounded.Check
                        } else {
                            Icons.Outlined.Notifications
                        },
                        contentDescription = null,
                        tint = ringAccent,
                        modifier = Modifier.size(38.dp)
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                Text(
                    text = stringResource(R.string.streak_hero_overline),
                    color = colors.amberBright.copy(alpha = 0.9f),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp
                )

                Spacer(modifier = Modifier.height(2.dp))

                Row(
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = currentStreak.toString(),
                        color = colors.amberBright,
                        fontSize = 36.sp,
                        fontWeight = FontWeight.Black,
                        lineHeight = 38.sp,
                        style = TextStyle(fontFeatureSettings = "tnum")
                    )
                    Text(
                        text = "\uD83D\uDD25 Days",
                        color = Color.White.copy(alpha = 0.92f),
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(bottom = 4.dp)
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))

                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(Color.White.copy(alpha = 0.1f))
                        .padding(horizontal = 14.dp, vertical = 7.dp)
                        .testTag("bell_status"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (isTappedToday) {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = null,
                            tint = colors.bellGreen,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                    Text(
                        text = when {
                            isTappedToday && allGoalsDone ->
                                stringResource(R.string.bell_status_all_goals_done)
                            isTappedToday ->
                                stringResource(R.string.bell_status_done)
                            dailyGoals.isNotEmpty() ->
                                stringResource(R.string.bell_status_waiting_goals, dailyGoals.size)
                            else ->
                                stringResource(R.string.bell_status_add_or_tap)
                        },
                        color = Color.White.copy(alpha = 0.92f),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        textAlign = TextAlign.Center
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))

                // 3-Column Streak Stats Grid inside the dark bell card
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    DarkStatMiniBox(
                        label = stringResource(R.string.streak_mini_current),
                        value = currentStreak.toString(),
                        valueColor = colors.amberBright,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("stat_current_streak")
                    )
                    DarkStatMiniBox(
                        label = stringResource(R.string.streak_mini_best),
                        value = bestStreak.toString(),
                        valueColor = Color.White,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("stat_best_streak")
                    )
                    DarkStatMiniBox(
                        label = stringResource(R.string.streak_mini_total),
                        value = totalDays.toString(),
                        valueColor = colors.bellGreen,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("stat_total_days")
                    )
                }
            }
        }

        // =================================================================
        // 3. LAST 7 DAYS CONSISTENCY CARD AT THE VERY BOTTOM
        // =================================================================
        EmeraldCard(
            contentPadding = PaddingValues(18.dp),
            modifier = Modifier.testTag("last_7_days_card")
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.last_7_days_title),
                    color = colors.textPrimary,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = stringResource(R.string.daily_consistency_tap_hint),
                    color = colors.gold,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                last7Days.forEach { day ->
                    DayConsistencyColumn(
                        day = day,
                        onToggle = { onToggleCheckInDate(day.dateKey) },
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
private fun DarkStatMiniBox(
    label: String,
    value: String,
    valueColor: Color,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(Color.White.copy(alpha = 0.08f))
            .border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(14.dp))
            .padding(horizontal = 6.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp)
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
            color = Color.White.copy(alpha = 0.78f),
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.5.sp,
            maxLines = 1
        )
    }
}

@Composable
private fun TodayStudyGoalsCard(
    todayDateKey: String,
    goals: List<DailyStudyGoalDoc>,
    attachmentsByGoal: Map<String, List<GoalAttachment>>,
    onOpenAddGoal: () -> Unit,
    onToggleGoal: (DailyStudyGoalDoc) -> Unit,
    onDeleteGoal: (String) -> Unit,
    onOpenAttachDialog: (DailyStudyGoalDoc) -> Unit,
    onOpenAttachment: (GoalAttachment) -> Unit,
    onRemoveAttachment: (GoalAttachment) -> Unit
) {
    val colors = NoorStudyThemeTokens.colors
    val totalGoals = goals.size
    val completedGoals = remember(goals, todayDateKey) {
        goals.count { it.completedDateKey == todayDateKey }
    }
    val allDone = totalGoals > 0 && completedGoals == totalGoals
    val progress by animateFloatAsState(
        targetValue = if (totalGoals > 0) completedGoals.toFloat() / totalGoals.toFloat() else 0f,
        animationSpec = tween(300),
        label = "goals_progress"
    )

    EmeraldCard(
        contentPadding = PaddingValues(16.dp),
        modifier = Modifier.testTag("today_study_goals_card")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f)
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(colors.goldBadgeFill)
                        .border(1.dp, colors.goldBadgeBorder, RoundedCornerShape(10.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Flag,
                        contentDescription = null,
                        tint = colors.gold,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Text(
                    text = stringResource(R.string.goals_card_title),
                    color = colors.textPrimary,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(modifier = Modifier.width(8.dp))

            GoldButton(
                onClick = onOpenAddGoal,
                cornerRadius = 11.dp,
                minHeight = 40.dp,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                modifier = Modifier.testTag("add_daily_goal_button")
            ) {
                Icon(
                    imageVector = Icons.Outlined.Add,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = stringResource(R.string.goals_add_button),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        if (goals.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(colors.deepInset)
                    .border(1.dp, colors.insetBorder, RoundedCornerShape(14.dp))
                    .padding(14.dp)
                    .testTag("goals_empty_state")
            ) {
                Text(
                    text = stringResource(R.string.goals_empty_hint),
                    color = colors.textSecondary,
                    fontSize = 12.5.sp,
                    lineHeight = 18.sp
                )
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(colors.deepInset)
                    .border(
                        width = 1.dp,
                        color = if (allDone) colors.emerald.copy(alpha = 0.55f) else colors.insetBorder,
                        shape = RoundedCornerShape(12.dp)
                    )
                    .padding(horizontal = 12.dp, vertical = 9.dp)
            ) {
                Text(
                    text = if (allDone) {
                        stringResource(R.string.goals_progress_completed, completedGoals, totalGoals)
                    } else {
                        stringResource(R.string.goals_progress_pending, completedGoals, totalGoals)
                    },
                    color = if (allDone) colors.emerald else colors.goldBright,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    lineHeight = 16.sp,
                    modifier = Modifier.testTag("goals_progress_text")
                )
                Spacer(modifier = Modifier.height(7.dp))
                LinearProgressIndicator(
                    progress = { progress },
                    color = if (allDone) colors.emerald else colors.gold,
                    trackColor = colors.cardSurface,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(50))
                        .testTag("goals_progress_bar")
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                goals.forEach { goal ->
                    val isTickedToday = goal.completedDateKey == todayDateKey
                    DailyGoalRow(
                        goal = goal,
                        isTickedToday = isTickedToday,
                        attachments = attachmentsByGoal[goal.id].orEmpty(),
                        onToggle = { onToggleGoal(goal) },
                        onDelete = { onDeleteGoal(goal.id) },
                        onOpenAttach = { onOpenAttachDialog(goal) },
                        onOpenAttachment = onOpenAttachment,
                        onRemoveAttachment = onRemoveAttachment
                    )
                }
            }
        }
    }
}

@Composable
private fun DailyGoalRow(
    goal: DailyStudyGoalDoc,
    isTickedToday: Boolean,
    attachments: List<GoalAttachment>,
    onToggle: () -> Unit,
    onDelete: () -> Unit,
    onOpenAttach: () -> Unit,
    onOpenAttachment: (GoalAttachment) -> Unit,
    onRemoveAttachment: (GoalAttachment) -> Unit
) {
    val colors = NoorStudyThemeTokens.colors
    val checkBg by animateColorAsState(
        targetValue = if (isTickedToday) colors.emerald else colors.cardSurface,
        animationSpec = tween(220),
        label = "goal_check_bg"
    )
    val checkBorder by animateColorAsState(
        targetValue = if (isTickedToday) colors.emerald else colors.gold,
        animationSpec = tween(220),
        label = "goal_check_border"
    )
    val scale by animateFloatAsState(
        targetValue = if (isTickedToday) 1.07f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "goal_check_scale"
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(if (isTickedToday) colors.checkFill.copy(alpha = 0.5f) else colors.cardSurface)
            .border(
                width = 1.dp,
                color = if (isTickedToday) colors.emerald.copy(alpha = 0.55f) else colors.insetBorder,
                shape = RoundedCornerShape(16.dp)
            )
            .padding(start = 6.dp, top = 6.dp, bottom = if (attachments.isNotEmpty()) 10.dp else 6.dp, end = 4.dp)
            .testTag("daily_goal_row_${goal.id}"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onToggle),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onToggle)
                    .testTag("daily_goal_checkbox_${goal.id}"),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(24.dp)
                        .scale(scale)
                        .clip(RoundedCornerShape(7.dp))
                        .background(checkBg)
                        .border(1.8.dp, checkBorder, RoundedCornerShape(7.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    if (isTickedToday) {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = stringResource(R.string.cd_toggle_goal),
                            tint = colors.textOnGold,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }

            Text(
                text = goal.title,
                color = if (isTickedToday) colors.textMuted else colors.textPrimary,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                textDecoration = if (isTickedToday) TextDecoration.LineThrough else TextDecoration.None,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 4.dp)
            )

            // Side "Add" button styled like HTML .btn-attach
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(colors.goldBadgeFill)
                    .border(1.dp, colors.goldBadgeBorder, RoundedCornerShape(10.dp))
                    .clickable(onClick = onOpenAttach)
                    .defaultMinSize(minHeight = 36.dp)
                    .padding(horizontal = 10.dp, vertical = 6.dp)
                    .testTag("daily_goal_attach_${goal.id}"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.AttachFile,
                    contentDescription = null,
                    tint = colors.goldBright,
                    modifier = Modifier.size(14.dp)
                )
                Text(
                    text = stringResource(R.string.goals_attach_button),
                    color = colors.goldBright,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            IconButton(
                onClick = onDelete,
                modifier = Modifier.testTag("daily_goal_delete_${goal.id}")
            ) {
                Icon(
                    imageVector = Icons.Outlined.DeleteOutline,
                    contentDescription = stringResource(R.string.cd_delete_goal),
                    tint = colors.danger,
                    modifier = Modifier.size(18.dp)
                )
            }
        }

        if (attachments.isNotEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 10.dp, end = 8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                attachments.forEach { attachment ->
                    GoalAttachmentCard(
                        attachment = attachment,
                        onOpen = { onOpenAttachment(attachment) },
                        onRemove = { onRemoveAttachment(attachment) }
                    )
                }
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

@Composable
private fun DayConsistencyColumn(
    day: DayConsistencyItem,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = NoorStudyThemeTokens.colors
    val boxShape = RoundedCornerShape(12.dp)
    val boxBg by animateColorAsState(
        targetValue = if (day.isCompleted) colors.checkFill else colors.cardSurface,
        animationSpec = tween(220),
        label = "day_box_bg"
    )
    val boxBorder by animateColorAsState(
        targetValue = when {
            day.isCompleted -> colors.emerald
            day.isToday -> colors.gold
            else -> colors.insetBorder
        },
        animationSpec = tween(220),
        label = "day_box_border"
    )
    val toggleCd = stringResource(R.string.cd_toggle_day_checkin, day.dayShortName, day.dayOfMonth)

    Column(
        modifier = modifier
            .clip(boxShape)
            .background(boxBg)
            .border(if (day.isCompleted || day.isToday) 1.8.dp else 1.dp, boxBorder, boxShape)
            .clickable(role = Role.Button, onClick = onToggle)
            .semantics { contentDescription = toggleCd }
            .defaultMinSize(minHeight = 56.dp)
            .padding(horizontal = 2.dp, vertical = 8.dp)
            .testTag("consistency_day_${day.dateKey}"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(
            text = day.dayShortName,
            color = if (day.isToday) colors.gold else colors.textSecondary,
            fontSize = 11.sp,
            fontWeight = if (day.isToday) FontWeight.ExtraBold else FontWeight.SemiBold,
            maxLines = 1
        )
        if (day.isCompleted) {
            Icon(
                imageVector = Icons.Rounded.Check,
                contentDescription = stringResource(R.string.cd_checked_in),
                tint = colors.emerald,
                modifier = Modifier.size(18.dp)
            )
        } else {
            Text(
                text = day.dayOfMonth,
                color = if (day.isToday) colors.goldBright else colors.textPrimary,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}
