package com.example.ui.screens

import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.OpenableColumns
import android.widget.MediaController
import android.widget.Toast
import android.widget.VideoView
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AttachFile
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.FileProvider
import com.example.R
import com.example.ui.theme.NoorStudyThemeTokens
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

enum class GoalAttachmentType {
    PDF,
    DOC,
    IMAGE,
    VIDEO
}

data class GoalAttachment(
    val id: String,
    val goalId: String,
    val name: String,
    val type: GoalAttachmentType,
    val localPath: String,
    val mimeType: String,
    val addedAtMillis: Long
)

private const val PREFS_GOAL_ATTACHMENTS = "noorstudy_goal_attachments"
private const val DIR_GOAL_ATTACHMENTS = "goal_attachments"

fun loadGoalAttachments(context: Context, userId: String): Map<String, List<GoalAttachment>> {
    val prefs = context.applicationContext.getSharedPreferences(PREFS_GOAL_ATTACHMENTS, Context.MODE_PRIVATE)
    val raw = prefs.getString("attachments_$userId", null) ?: return emptyMap()
    return runCatching {
        val arr = JSONArray(raw)
        val result = mutableMapOf<String, MutableList<GoalAttachment>>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val path = obj.optString("localPath", "")
            val goalId = obj.optString("goalId", "")
            if (path.isBlank() || goalId.isBlank() || !File(path).exists()) continue
            val typeName = obj.optString("type", GoalAttachmentType.DOC.name)
            val type = runCatching { GoalAttachmentType.valueOf(typeName) }
                .getOrDefault(GoalAttachmentType.DOC)
            val item = GoalAttachment(
                id = obj.optString("id", UUID.randomUUID().toString()),
                goalId = goalId,
                name = obj.optString("name", "Attachment"),
                type = type,
                localPath = path,
                mimeType = obj.optString("mimeType", "*/*"),
                addedAtMillis = obj.optLong("addedAtMillis", 0L)
            )
            result.getOrPut(goalId) { mutableListOf() }.add(item)
        }
        result.mapValues { (_, list) -> list.sortedByDescending { it.addedAtMillis } }
    }.getOrDefault(emptyMap())
}

fun saveGoalAttachments(
    context: Context,
    userId: String,
    attachmentsByGoal: Map<String, List<GoalAttachment>>
) {
    val arr = JSONArray()
    attachmentsByGoal.values.flatten().forEach { item ->
        arr.put(
            JSONObject().apply {
                put("id", item.id)
                put("goalId", item.goalId)
                put("name", item.name)
                put("type", item.type.name)
                put("localPath", item.localPath)
                put("mimeType", item.mimeType)
                put("addedAtMillis", item.addedAtMillis)
            }
        )
    }
    context.applicationContext
        .getSharedPreferences(PREFS_GOAL_ATTACHMENTS, Context.MODE_PRIVATE)
        .edit()
        .putString("attachments_$userId", arr.toString())
        .apply()
}

fun deleteGoalAttachmentFile(attachment: GoalAttachment) {
    runCatching { File(attachment.localPath).delete() }
}

fun deleteAllAttachmentsForGoal(
    context: Context,
    userId: String,
    goalId: String,
    currentMap: Map<String, List<GoalAttachment>>
): Map<String, List<GoalAttachment>> {
    currentMap[goalId].orEmpty().forEach(::deleteGoalAttachmentFile)
    val updated = currentMap.toMutableMap().apply { remove(goalId) }
    saveGoalAttachments(context, userId, updated)
    return updated
}

private fun resolveGoalUriDisplayName(context: Context, uri: Uri, fallback: String): String {
    return runCatching {
        context.contentResolver.query(
            uri,
            arrayOf(OpenableColumns.DISPLAY_NAME),
            null,
            null,
            null
        )?.use { cursor ->
            if (cursor.moveToFirst()) {
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0) cursor.getString(idx) else null
            } else {
                null
            }
        }
    }.getOrNull()?.trim()?.takeIf { it.isNotEmpty() } ?: fallback
}

fun copyGoalAttachmentToPrivateStorage(
    context: Context,
    goalId: String,
    uri: Uri,
    fallbackType: GoalAttachmentType
): GoalAttachment? {
    return runCatching {
        val dir = File(context.filesDir, DIR_GOAL_ATTACHMENTS).apply { mkdirs() }
        val resolvedMime = context.contentResolver.getType(uri)?.trim().orEmpty()
        val inferredType = when {
            resolvedMime.equals("application/pdf", ignoreCase = true) -> GoalAttachmentType.PDF
            resolvedMime.startsWith("image/", ignoreCase = true) -> GoalAttachmentType.IMAGE
            resolvedMime.startsWith("video/", ignoreCase = true) -> GoalAttachmentType.VIDEO
            else -> fallbackType
        }
        val fallbackName = when (inferredType) {
            GoalAttachmentType.PDF -> "Study Document.pdf"
            GoalAttachmentType.DOC -> "Study File"
            GoalAttachmentType.IMAGE -> "Study Photo"
            GoalAttachmentType.VIDEO -> "Study Video"
        }
        val displayName = resolveGoalUriDisplayName(context, uri, fallbackName)
        val extFromName = displayName.substringAfterLast('.', "").lowercase()
            .takeIf { it.isNotEmpty() && it.length <= 5 && it.all(Char::isLetterOrDigit) }
        val ext = extFromName ?: when (inferredType) {
            GoalAttachmentType.PDF -> "pdf"
            GoalAttachmentType.IMAGE -> "jpg"
            GoalAttachmentType.VIDEO -> "mp4"
            GoalAttachmentType.DOC -> "bin"
        }
        val finalMime = resolvedMime.ifBlank {
            when (inferredType) {
                GoalAttachmentType.PDF -> "application/pdf"
                GoalAttachmentType.IMAGE -> "image/*"
                GoalAttachmentType.VIDEO -> "video/mp4"
                GoalAttachmentType.DOC -> "*/*"
            }
        }
        val id = UUID.randomUUID().toString()
        val targetFile = File(dir, "goal_${System.currentTimeMillis()}_${id.take(8)}.$ext")
        context.contentResolver.openInputStream(uri)?.use { input ->
            targetFile.outputStream().use { output ->
                input.copyTo(output)
            }
        } ?: return null

        GoalAttachment(
            id = id,
            goalId = goalId,
            name = displayName,
            type = inferredType,
            localPath = targetFile.absolutePath,
            mimeType = finalMime,
            addedAtMillis = System.currentTimeMillis()
        )
    }.getOrNull()
}

fun openGoalDocument(context: Context, attachment: GoalAttachment) {
    val file = File(attachment.localPath)
    if (!file.exists()) {
        Toast.makeText(context, context.getString(R.string.goal_attach_missing_file), Toast.LENGTH_SHORT).show()
        return
    }
    runCatching {
        val contentUri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(contentUri, attachment.mimeType.ifBlank { "*/*" })
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }.onFailure {
        Toast.makeText(context, context.getString(R.string.folders_open_error), Toast.LENGTH_SHORT).show()
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GoalAttachmentsSheet(
    goalTitle: String,
    attachments: List<GoalAttachment>,
    onDismiss: () -> Unit,
    onAddClick: () -> Unit,
    onOpenAttachment: (GoalAttachment) -> Unit,
    onRemoveAttachment: (GoalAttachment) -> Unit
) {
    val colors = NoorStudyThemeTokens.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colors.cardSurface,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp)
                .testTag("goal_attachments_sheet"),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.goals_sheet_title),
                        color = colors.textPrimary,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Text(
                        text = goalTitle,
                        color = colors.textSecondary,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Spacer(modifier = Modifier.width(8.dp))

                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(colors.gold)
                        .clickable(onClick = onAddClick)
                        .defaultMinSize(minHeight = 38.dp)
                        .padding(horizontal = 12.dp, vertical = 7.dp)
                        .testTag("goal_sheet_add_button"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Add,
                        contentDescription = null,
                        tint = colors.textOnGold,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = stringResource(R.string.goals_attach_button),
                        color = colors.textOnGold,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            HorizontalDivider(thickness = 1.dp, color = colors.cardBorder)

            if (attachments.isEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(colors.deepInset)
                        .border(1.dp, colors.insetBorder, RoundedCornerShape(16.dp))
                        .padding(vertical = 26.dp, horizontal = 16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.AttachFile,
                        contentDescription = null,
                        tint = colors.textMuted,
                        modifier = Modifier.size(28.dp)
                    )
                    Text(
                        text = stringResource(R.string.goals_sheet_empty),
                        color = colors.textSecondary,
                        fontSize = 12.5.sp,
                        textAlign = TextAlign.Center,
                        lineHeight = 18.sp
                    )
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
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
}

@Composable
fun ConfirmDeleteGoalDialog(
    goalTitle: String,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    val colors = NoorStudyThemeTokens.colors
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.cardSurface,
        shape = RoundedCornerShape(22.dp),
        icon = {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(colors.dangerSoft),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.DeleteOutline,
                    contentDescription = null,
                    tint = colors.danger,
                    modifier = Modifier.size(24.dp)
                )
            }
        },
        title = {
            Text(
                text = stringResource(R.string.dialog_delete_goal_title),
                color = colors.textPrimary,
                fontSize = 17.sp,
                fontWeight = FontWeight.ExtraBold,
                textAlign = TextAlign.Center
            )
        },
        text = {
            Text(
                text = stringResource(R.string.dialog_delete_goal_desc, goalTitle),
                color = colors.textSecondary,
                fontSize = 13.sp,
                textAlign = TextAlign.Center,
                lineHeight = 18.sp
            )
        },
        confirmButton = {
            TextButton(
                onClick = onConfirm,
                modifier = Modifier.testTag("dialog_delete_goal_confirm")
            ) {
                Text(
                    text = stringResource(R.string.action_delete),
                    color = colors.danger,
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
fun ConfirmDeleteAttachmentDialog(
    attachmentName: String,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    val colors = NoorStudyThemeTokens.colors
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.cardSurface,
        shape = RoundedCornerShape(22.dp),
        icon = {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(colors.dangerSoft),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.DeleteOutline,
                    contentDescription = null,
                    tint = colors.danger,
                    modifier = Modifier.size(24.dp)
                )
            }
        },
        title = {
            Text(
                text = stringResource(R.string.dialog_delete_attachment_title),
                color = colors.textPrimary,
                fontSize = 17.sp,
                fontWeight = FontWeight.ExtraBold,
                textAlign = TextAlign.Center
            )
        },
        text = {
            Text(
                text = stringResource(R.string.dialog_delete_attachment_desc, attachmentName),
                color = colors.textSecondary,
                fontSize = 13.sp,
                textAlign = TextAlign.Center,
                lineHeight = 18.sp
            )
        },
        confirmButton = {
            TextButton(
                onClick = onConfirm,
                modifier = Modifier.testTag("dialog_delete_attachment_confirm")
            ) {
                Text(
                    text = stringResource(R.string.action_delete),
                    color = colors.danger,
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
fun GoalAttachmentPickerDialog(
    goalTitle: String,
    onDismiss: () -> Unit,
    onPickDocument: () -> Unit,
    onPickImage: () -> Unit,
    onPickVideo: () -> Unit
) {
    val colors = NoorStudyThemeTokens.colors
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.cardSurface,
        titleContentColor = colors.textPrimary,
        textContentColor = colors.textSecondary,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = stringResource(R.string.goal_attach_dialog_title),
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 18.sp
                )
                Text(
                    text = goalTitle,
                    color = colors.textSecondary,
                    fontSize = 12.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                AttachmentOptionRow(
                    icon = Icons.Outlined.PictureAsPdf,
                    iconBg = colors.dangerSoft,
                    iconTint = colors.danger,
                    title = stringResource(R.string.goal_attach_option_pdf),
                    subtitle = stringResource(R.string.goal_attach_option_pdf_desc),
                    onClick = onPickDocument,
                    modifier = Modifier.testTag("goal_attach_pick_pdf")
                )
                AttachmentOptionRow(
                    icon = Icons.Outlined.Image,
                    iconBg = colors.skySoft,
                    iconTint = colors.sky,
                    title = stringResource(R.string.goal_attach_option_image),
                    subtitle = stringResource(R.string.goal_attach_option_image_desc),
                    onClick = onPickImage,
                    modifier = Modifier.testTag("goal_attach_pick_image")
                )
                AttachmentOptionRow(
                    icon = Icons.Outlined.VideoLibrary,
                    iconBg = colors.purpleSoft,
                    iconTint = colors.purple,
                    title = stringResource(R.string.goal_attach_option_video),
                    subtitle = stringResource(R.string.goal_attach_option_video_desc),
                    onClick = onPickVideo,
                    modifier = Modifier.testTag("goal_attach_pick_video")
                )
            }
        },
        confirmButton = {},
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
private fun AttachmentOptionRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    iconBg: Color,
    iconTint: Color,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = NoorStudyThemeTokens.colors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(colors.deepInset)
            .border(1.dp, colors.insetBorder, RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .defaultMinSize(minHeight = 56.dp)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(iconBg),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(20.dp)
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = colors.textPrimary,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = subtitle,
                color = colors.textSecondary,
                fontSize = 11.5.sp
            )
        }
    }
}

@Composable
fun GoalAttachmentCard(
    attachment: GoalAttachment,
    onOpen: () -> Unit,
    onRemove: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = NoorStudyThemeTokens.colors
    val (icon, tint, softBg, typeLabel) = when (attachment.type) {
        GoalAttachmentType.PDF -> Quad(Icons.Outlined.PictureAsPdf, colors.danger, colors.dangerSoft, "PDF")
        GoalAttachmentType.DOC -> Quad(Icons.Outlined.Description, colors.gold, colors.goldBadgeFill, "DOC")
        GoalAttachmentType.IMAGE -> Quad(Icons.Outlined.Image, colors.sky, colors.skySoft, "PHOTO")
        GoalAttachmentType.VIDEO -> Quad(Icons.Outlined.PlayArrow, colors.purple, colors.purpleSoft, "VIDEO")
    }

    val thumbnailBitmap by produceState<android.graphics.Bitmap?>(
        initialValue = null,
        key1 = attachment.localPath,
        key2 = attachment.type
    ) {
        if (attachment.type == GoalAttachmentType.IMAGE) {
            value = withContext(Dispatchers.IO) {
                runCatching {
                    val opts = BitmapFactory.Options().apply { inSampleSize = 4 }
                    BitmapFactory.decodeFile(attachment.localPath, opts)
                }.getOrNull()
            }
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(colors.buttonSurface)
            .border(1.dp, colors.insetBorder, RoundedCornerShape(14.dp))
            .clickable(onClick = onOpen)
            .padding(start = 10.dp, top = 6.dp, bottom = if (thumbnailBitmap != null) 10.dp else 6.dp, end = 2.dp)
            .testTag("goal_attachment_card_${attachment.id}"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(softBg),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = typeLabel,
                    tint = tint,
                    modifier = Modifier.size(18.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = attachment.name,
                    color = colors.textPrimary,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = typeLabel,
                    color = tint,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 0.5.sp
                )
            }
            IconButton(
                onClick = onRemove,
                modifier = Modifier.testTag("goal_attachment_delete_${attachment.id}")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = stringResource(R.string.goal_attach_remove),
                    tint = colors.textMuted,
                    modifier = Modifier.size(17.dp)
                )
            }
        }

        val bmp = thumbnailBitmap
        if (bmp != null) {
            Image(
                bitmap = bmp.asImageBitmap(),
                contentDescription = attachment.name,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(end = 8.dp)
                    .height(140.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color.Black)
            )
        }
    }
}

private data class Quad<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)

@Composable
fun GoalImagePreviewDialog(
    attachment: GoalAttachment,
    onDismiss: () -> Unit
) {
    val bitmap by produceState<android.graphics.Bitmap?>(initialValue = null, key1 = attachment.localPath) {
        value = withContext(Dispatchers.IO) {
            runCatching { BitmapFactory.decodeFile(attachment.localPath) }.getOrNull()
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.94f))
                .padding(16.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = attachment.name,
                        color = Color.White,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.16f))
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = stringResource(R.string.cd_close),
                            tint = Color.White
                        )
                    }
                }

                val bmp = bitmap
                if (bmp != null) {
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = attachment.name,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(420.dp)
                            .clip(RoundedCornerShape(16.dp))
                    )
                } else {
                    Text(
                        text = stringResource(R.string.goal_attach_missing_file),
                        color = Color.White.copy(alpha = 0.8f),
                        fontSize = 14.sp,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    }
}

@Composable
fun GoalVideoPreviewDialog(
    attachment: GoalAttachment,
    onDismiss: () -> Unit
) {
    val colors = NoorStudyThemeTokens.colors
    var playbackError by remember { mutableStateOf(false) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.94f))
                .padding(16.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = attachment.name,
                        color = Color.White,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.16f))
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = stringResource(R.string.cd_close),
                            tint = Color.White
                        )
                    }
                }

                if (playbackError || !File(attachment.localPath).exists()) {
                    Text(
                        text = stringResource(R.string.goal_attach_video_error),
                        color = colors.amberBright,
                        fontSize = 13.5.sp,
                        textAlign = TextAlign.Center
                    )
                } else {
                    AndroidView(
                        factory = { ctx ->
                            VideoView(ctx).apply {
                                val controller = MediaController(ctx)
                                controller.setAnchorView(this)
                                setMediaController(controller)
                                setVideoPath(attachment.localPath)
                                setOnPreparedListener { mp ->
                                    mp.isLooping = false
                                    start()
                                }
                                setOnErrorListener { _, _, _ ->
                                    playbackError = true
                                    true
                                }
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(340.dp)
                            .clip(RoundedCornerShape(16.dp))
                    )
                }
            }
        }
    }
}
