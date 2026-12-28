package com.example.ui.screens

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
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
import kotlinx.coroutines.delay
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
    var attachingForGoal by remember { mutableStateOf<DailyStudyGoalDoc?>(null) }
    var pendingPickerGoalId by remember { mutableStateOf<String?>(null) }
    var previewImageAttachment by remember { mutableStateOf<GoalAttachment?>(null) }
    var previewVideoAttachment by remember { mutableStateOf<GoalAttachment?>(null) }
    var openErrorBanner by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(openErrorBanner) {
        if (!openErrorBanner.isNullOrBlank()) {
            delay(3000L)
            openErrorBanner = null
        }
    }

    fun persistNewAttachment(goalId: String, attachment: GoalAttachment) {
        val currentList = attachmentsByGoal[goalId].orEmpty()
        val updatedMap = attachmentsByGoal.toMutableMap().apply {
            put(goalId, currentList + attachment)
        }
        attachmentsByGoal = updatedMap
        saveGoalAttachments(context, currentUserId, updatedMap)
    }

    fun removeAttachment(attachment: GoalAttachment) {
        deleteGoalAttachmentFile(attachment)
        val remaining = attachmentsByGoal[attachment.goalId].orEmpty()
            .filterNot { it.id == attachment.id }
        val updatedMap = attachmentsByGoal.toMutableMap().apply {
            if (remaining.isEmpty()) remove(attachment.goalId) else put(attachment.goalId, remaining)
        }
        attachmentsByGoal = updatedMap
        saveGoalAttachments(context, currentUserId, updatedMap)
    }

    val openDocErrorText = stringResource(R.string.goal_attach_open_error)

    val pdfDocPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        val goalId = pendingPickerGoalId
        pendingPickerGoalId = null
        if (uri != null && !goalId.isNullOrBlank()) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            scope.launch {
                val saved = withContext(Dispatchers.IO) {
                    copyGoalAttachmentToPrivateStorage(context, goalId, uri)
                }
                if (saved != null) {
                    persistNewAttachment(goalId, saved)
                } else {
                    openErrorBanner = openDocErrorText
                }
            }
        }
    }

    val imagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        val goalId = pendingPickerGoalId
        pendingPickerGoalId = null
        if (uri != null && !goalId.isNullOrBlank()) {
            scope.launch {
                val saved = withContext(Dispatchers.IO) {
                    copyGoalAttachmentToPrivateStorage(context, goalId, uri, GoalAttachment.TYPE_IMAGE)
                }
                if (saved != null) {
                    persistNewAttachment(goalId, saved)
                } else {
                    openErrorBanner = openDocErrorText
                }
            }
        }
    }

    val videoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        val goalId = pendingPickerGoalId
        pendingPickerGoalId = null
        if (uri != null && !goalId.isNullOrBlank()) {
            scope.launch {
                val saved = withContext(Dispatchers.IO) {
                    copyGoalAttachmentToPrivateStorage(context, goalId, uri, GoalAttachment.TYPE_VIDEO)
                }
                if (saved != null) {
                    persistNewAttachment(goalId, saved)
                } else {
                    openErrorBanner = openDocErrorText
                }
            }
        }
    }

    // Track bell auto-ring animation when today flips to completed
    val bellRotation = remember { Animatable(0f) }
    val bellScale = remember { Animatable(1f) }
    var previousTappedState by remember { mutableStateOf(isTappedToday) }

    LaunchedEffect(isTappedToday) {
        if (isTappedToday && !previousTappedState) {
            // Play celebratory ring swing + gentle pulse
            launch {
                bellScale.animateTo(1.12f, spring(stiffness = Spring.StiffnessMediumLow))
                bellScale.animateTo(1f, spring(stiffness = Spring.StiffnessLow))
            }
            val swings = listOf(-18f, 18f, -14f, 14f, -8f, 8f, 0f)
            swings.forEach { target ->
                bellRotation.animateTo(target, tween(durationMillis = 70))
            }
        }
        previousTappedState = isTappedToday
    }

    val totalGoals = dailyGoals.size
    val completedGoals = remember(dailyGoals, todayDateKey) {
        dailyGoals.count { it.completedDateKey == todayDateKey }
    }
    val allGoalsDone = totalGoals > 0 && completedGoals == totalGoals

    val ringAccent by animateColorAsState(
        targetValue = if (isTappedToday) colors.bellGreen else colors.amberBright,
        animationSpec = tween(300),
        label = "ringAccent"
    )
    val bellButtonCd = stringResource(R.string.cd_study_bell_button)

    val bellStatusText = when {
        isTappedToday && allGoalsDone -> stringResource(R.string.bell_status_all_goals_done)
        isTappedToday -> stringResource(R.string.bell_status_done)
        totalGoals > 0 -> stringResource(R.string.bell_status_waiting_goals, completedGoals, totalGoals)
        else -> stringResource(R.string.bell_status_add_or_tap)
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // =================================================================
        // 1. TOP SECTION: Add Goals & Today's Study Goals (with Attachments)
        // =================================================================
        TodayStudyGoalsCard(
            todayDateKey = todayDateKey,
            goals = dailyGoals,
            attachmentsByGoal = attachmentsByGoal,
            onOpenAddGoal = { showAddGoalDialog = true },
            onToggleGoal = onToggleDailyGoal,
            onDeleteGoal = { goalId ->
                attachmentsByGoal[goalId].orEmpty().forEach(::deleteGoalAttachmentFile)
                val updatedMap = attachmentsByGoal.toMutableMap().apply { remove(goalId) }
                attachmentsByGoal = updatedMap
                saveGoalAttachments(context, currentUserId, updatedMap)
                onDeleteDailyGoal(goalId)
            },
            onOpenAttachDialog = { goal -> attachingForGoal = goal },
            onOpenAttachment = { attachment ->
                when (attachment.type) {
                    GoalAttachment.TYPE_IMAGE -> previewImageAttachment = attachment
                    GoalAttachment.TYPE_VIDEO -> previewVideoAttachment = attachment
                    else -> {
                        val opened = openGoalDocument(context, attachment)
                        if (!opened) openErrorBanner = openDocErrorText
                    }
                }
            },
            onRemoveAttachment = ::removeAttachment
        )

        if (!openErrorBanner.isNullOrBlank()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(colors.dangerSoft)
                    .border(1.dp, colors.danger.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
                    .padding(horizontal = 12.dp, vertical = 9.dp)
            ) {
                Text(
                    text = openErrorBanner.orEmpty(),
                    color = colors.danger,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        // =================================================================
        // 2. AUTO-RINGING STUDY BELL & CURRENT STREAK HERO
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
                .padding(18.dp)
                .testTag("streak_hero_card")
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.streak_hero_overline),
                            color = colors.amberBright.copy(alpha = 0.9f),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.sp
                        )
                        Row(
                            verticalAlignment = Alignment.Bottom,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = currentStreak.toString(),
                                color = colors.amberBright,
                                fontSize = 40.sp,
                                fontWeight = FontWeight.Black,
                                lineHeight = 42.sp,
                                style = TextStyle(fontFeatureSettings = "tnum")
                            )
                            Text(
                                text = "\uD83D\uDD25 Days",
                                color = Color.White.copy(alpha = 0.9f),
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(bottom = 5.dp)
                            )
                        }
                        Text(
                            text = stringResource(R.string.streak_hero_meta, bestStreak, totalDays),
                            color = Color.White.copy(alpha = 0.72f),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }

                    // Circular Study Bell (auto-rings when all goals above are completed!)
                    Box(
                        modifier = Modifier
                            .size(96.dp)
                            .scale(bellScale.value)
                            .clip(CircleShape)
                            .background(
                                if (isTappedToday) {
                                    colors.bellGreen.copy(alpha = 0.22f)
                                } else {
                                    Color.White.copy(alpha = 0.08f)
                                }
                            )
                            .border(3.dp, ringAccent, CircleShape)
                            .semantics { contentDescription = bellButtonCd }
                            .clickable(
                                enabled = !isTappedToday,
                                role = Role.Button,
                                onClick = onRingStudyBell
                            )
                            .testTag("bell_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = if (isTappedToday) {
                                    Icons.Rounded.Check
                                } else {
                                    Icons.Outlined.Notifications
                                },
                                contentDescription = null,
                                tint = ringAccent,
                                modifier = Modifier
                                    .size(30.dp)
                                    .rotate(bellRotation.value)
                            )
                            Spacer(modifier = Modifier.height(3.dp))
                            Text(
                                text = if (isTappedToday) "DONE" else "CHECK IN",
                                color = ringAccent,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = 0.6.sp
                            )
                        }
                    }
                }

                // Bottom Hero Row: Status Pill + Sound Toggle
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(50))
                            .background(Color.White.copy(alpha = 0.1f))
                            .padding(horizontal = 12.dp, vertical = 7.dp)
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
                            text = bellStatusText,
                            color = Color.White.copy(alpha = 0.92f),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Spacer(modifier = Modifier.width(8.dp))

                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color.White.copy(alpha = 0.12f))
                            .clickable(onClick = onToggleSound)
                            .testTag("toggle_sound_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (soundEnabled) {
                                Icons.AutoMirrored.Outlined.VolumeUp
                            } else {
                                Icons.AutoMirrored.Outlined.VolumeOff
                            },
                            contentDescription = stringResource(R.string.cd_toggle_sound),
                            tint = if (soundEnabled) colors.bellGreen else Color.White.copy(alpha = 0.65f),
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }

        // =================================================================
        // 3. 3-COLUMN STREAK STATS ROW
        // =================================================================
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Max),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            StatSummaryCard(
                label = stringResource(R.string.stat_current_streak),
                value = currentStreak.toString(),
                emoji = "\uD83D\uDD25",
                valueColor = colors.amber,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .testTag("stat_current_streak")
            )
            StatSummaryCard(
                label = stringResource(R.string.stat_best_streak),
                value = bestStreak.toString(),
                emoji = "\uD83C\uDFC6",
                valueColor = colors.textPrimary,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .testTag("stat_best_streak")
            )
            StatSummaryCard(
                label = stringResource(R.string.stat_total_days),
                value = totalDays.toString(),
                emoji = "\uD83D\uDCDA",
                valueColor = colors.emerald,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .testTag("stat_total_days")
            )
        }

        // =================================================================
        // 4. BOTTOM SECTION: Last 7 Days (moved to very bottom)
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

            Spacer(modifier = Modifier.height(16.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                last7Days.forEach { day ->
                    DayConsistencyColumn(
                        day = day,
                        onToggle = { onToggleCheckInDate(day.dateKey) }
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

    val activeAttachGoal = attachingForGoal
    if (activeAttachGoal != null) {
        GoalAttachmentPickerDialog(
            goalTitle = activeAttachGoal.title,
            onPickPdfOrDoc = {
                pendingPickerGoalId = activeAttachGoal.id
                attachingForGoal = null
                pdfDocPicker.launch(
                    arrayOf(
                        "application/pdf",
                        "application/msword",
                        "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
                        "application/vnd.ms-powerpoint",
                        "application/vnd.openxmlformats-officedocument.presentationml.presentation",
                        "text/plain",
                        "*/*"
                    )
                )
            },
            onPickPhoto = {
                pendingPickerGoalId = activeAttachGoal.id
                attachingForGoal = null
                imagePicker.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                )
            },
            onPickVideo = {
                pendingPickerGoalId = activeAttachGoal.id
                attachingForGoal = null
                videoPicker.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
                )
            },
            onDismiss = { attachingForGoal = null }
        )
    }

    val imgPreview = previewImageAttachment
    if (imgPreview != null) {
        GoalImagePreviewDialog(
            attachment = imgPreview,
            onDismiss = { previewImageAttachment = null }
        )
    }

    val vidPreview = previewVideoAttachment
    if (vidPreview != null) {
        GoalVideoPreviewDialog(
            attachment = vidPreview,
            onDismiss = { previewVideoAttachment = null }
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
                        .size(36.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(colors.goldBadgeFill)
                        .border(1.dp, colors.goldBadgeBorder, RoundedCornerShape(10.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Flag,
                        contentDescription = null,
                        tint = colors.gold,
                        modifier = Modifier.size(19.dp)
                    )
                }
                Text(
                    text = stringResource(R.string.goals_card_title),
                    color = colors.textPrimary,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(modifier = Modifier.width(8.dp))

            GoldButton(
                onClick = onOpenAddGoal,
                cornerRadius = 11.dp,
                minHeight = 44.dp,
                contentPadding = PaddingValues(horizontal = 13.dp, vertical = 8.dp),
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
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        if (goals.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(colors.deepInset)
                    .border(1.dp, colors.insetBorder, RoundedCornerShape(12.dp))
                    .clickable(onClick = onOpenAddGoal)
                    .padding(14.dp)
                    .testTag("goals_empty_state")
            ) {
                Text(
                    text = stringResource(R.string.goals_empty_hint),
                    color = colors.textSecondary,
                    fontSize = 13.sp,
                    lineHeight = 19.sp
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

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                goals.forEach { goal ->
                    val isTickedToday = goal.completedDateKey == todayDateKey
                    DailyGoalRow(
                        goal = goal,
                        isTickedToday = isTickedToday,
                        attachments = attachmentsByGoal[goal.id].orEmpty(),
                        onToggle = { onToggleGoal(goal) },
                        onDelete = { onDeleteGoal(goal.id) },
                        onAddAttachment = { onOpenAttachDialog(goal) },
                        onOpenAttachment = onOpenAttachment,
                        onRemoveAttachment = onRemoveAttachment
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DailyGoalRow(
    goal: DailyStudyGoalDoc,
    isTickedToday: Boolean,
    attachments: List<GoalAttachment>,
    onToggle: () -> Unit,
    onDelete: () -> Unit,
    onAddAttachment: () -> Unit,
    onOpenAttachment: (GoalAttachment) -> Unit,
    onRemoveAttachment: (GoalAttachment) -> Unit
) {
    val colors = NoorStudyThemeTokens.colors
    val checkBg by animateColorAsState(
        targetValue = if (isTickedToday) colors.emerald else colors.deepInset,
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
            .clip(RoundedCornerShape(14.dp))
            .background(if (isTickedToday) colors.checkFill.copy(alpha = 0.55f) else colors.deepInset)
            .border(
                width = 1.dp,
                color = if (isTickedToday) colors.emerald.copy(alpha = 0.55f) else colors.insetBorder,
                shape = RoundedCornerShape(14.dp)
            )
            .padding(start = 6.dp, top = 6.dp, bottom = if (attachments.isNotEmpty()) 10.dp else 6.dp, end = 6.dp)
            .testTag("daily_goal_row_${goal.id}")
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
                    .padding(end = 6.dp)
            )

            // Side "Add" button to attach PDF, document, photo, or video to this goal
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(colors.goldBadgeFill)
                    .border(1.dp, colors.goldBadgeBorder, RoundedCornerShape(10.dp))
                    .clickable(onClick = onAddAttachment)
                    .defaultMinSize(minHeight = 36.dp)
                    .padding(horizontal = 9.dp, vertical = 6.dp)
                    .testTag("daily_goal_attach_${goal.id}"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.AttachFile,
                    contentDescription = stringResource(R.string.goal_attach_dialog_title),
                    tint = colors.gold,
                    modifier = Modifier.size(14.dp)
                )
                Text(
                    text = stringResource(R.string.goals_attach_button),
                    color = colors.gold,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            IconButton(
                onClick = onDelete,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("daily_goal_delete_${goal.id}")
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
            FlowRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 12.dp, end = 6.dp, top = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                attachments.forEach { item ->
                    GoalAttachmentChip(
                        attachment = item,
                        onOpen = { onOpenAttachment(item) },
                        onRemove = { onRemoveAttachment(item) }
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
private fun StatSummaryCard(
    label: String,
    value: String,
    emoji: String,
    valueColor: Color,
    modifier: Modifier = Modifier
) {
    val colors = NoorStudyThemeTokens.colors
    EmeraldCard(
        modifier = modifier,
        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = label,
            color = colors.textSecondary,
            fontSize = 12.5.sp,
            lineHeight = 16.sp,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(10.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = value,
                color = valueColor,
                fontSize = 24.sp,
                fontWeight = FontWeight.ExtraBold,
                style = TextStyle(fontFeatureSettings = "tnum")
            )
            Text(
                text = emoji,
                fontSize = 19.sp
            )
        }
    }
}

@Composable
private fun DayConsistencyColumn(
    day: DayConsistencyItem,
    onToggle: () -> Unit
) {
    val colors = NoorStudyThemeTokens.colors
    val boxShape = RoundedCornerShape(12.dp)
    val boxBg by animateColorAsState(
        targetValue = if (day.isCompleted) colors.checkFill else colors.deepInset,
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
        modifier = Modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable(role = Role.Button, onClick = onToggle)
            .semantics { contentDescription = toggleCd }
            .padding(horizontal = 2.dp, vertical = 4.dp)
            .testTag("consistency_day_${day.dateKey}"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = day.dayShortName,
            color = if (day.isToday) colors.gold else colors.textSecondary,
            fontSize = 12.sp,
            fontWeight = if (day.isToday) FontWeight.Bold else FontWeight.Medium
        )
        Box(
            modifier = Modifier
                .size(42.dp)
                .clip(boxShape)
                .background(boxBg)
                .border(if (day.isCompleted || day.isToday) 1.5.dp else 1.dp, boxBorder, boxShape),
            contentAlignment = Alignment.Center
        ) {
            if (day.isCompleted) {
                Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = stringResource(R.string.cd_checked_in),
                    tint = colors.emerald,
                    modifier = Modifier.size(19.dp)
                )
            } else {
                Text(
                    text = day.dayOfMonth,
                    color = if (day.isToday) colors.goldBright else colors.textSecondary,
                    fontSize = 13.sp,
                    fontWeight = if (day.isToday) FontWeight.Bold else FontWeight.Medium
                )
            }
        }
    }
}
