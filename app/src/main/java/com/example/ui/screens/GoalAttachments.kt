package com.example.ui.screens

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import android.widget.MediaController
import android.widget.VideoView
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.VideoFile
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.graphics.vector.ImageVector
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
import java.util.Locale
import java.util.UUID

internal data class GoalAttachment(
    val id: String,
    val goalId: String,
    val type: String, // "PDF", "DOC", "IMAGE", "VIDEO"
    val title: String,
    val mimeType: String,
    val uriString: String = "",
    val localPath: String = "",
    val addedAtMillis: Long = System.currentTimeMillis()
) {
    companion object {
        const val TYPE_PDF = "PDF"
        const val TYPE_DOC = "DOC"
        const val TYPE_IMAGE = "IMAGE"
        const val TYPE_VIDEO = "VIDEO"
    }
}

private const val PREFS_GOAL_ATTACHMENTS = "noorstudy_goal_attachments"
private const val GOAL_ATTACHMENTS_DIR = "goal_attachments"

internal fun loadGoalAttachments(
    context: Context,
    userId: String
): Map<String, List<GoalAttachment>> {
    val prefs = context.applicationContext.getSharedPreferences(PREFS_GOAL_ATTACHMENTS, Context.MODE_PRIVATE)
    val raw = prefs.getString("attachments_$userId", null) ?: return emptyMap()
    return runCatching {
        val arr = JSONArray(raw)
        val list = (0 until arr.length()).mapNotNull { i ->
            val obj = arr.optJSONObject(i) ?: return@mapNotNull null
            val goalId = obj.optString("goalId", "")
            val localPath = obj.optString("localPath", "")
            val uriString = obj.optString("uriString", "")
            if (goalId.isBlank()) return@mapNotNull null
            if (localPath.isNotBlank() && !File(localPath).exists() && uriString.isBlank()) {
                return@mapNotNull null
            }
            GoalAttachment(
                id = obj.optString("id", UUID.randomUUID().toString()),
                goalId = goalId,
                type = obj.optString("type", GoalAttachment.TYPE_DOC),
                title = obj.optString("title", "Attachment"),
                mimeType = obj.optString("mimeType", "*/*"),
                uriString = uriString,
                localPath = localPath,
                addedAtMillis = obj.optLong("addedAtMillis", 0L)
            )
        }
        list.groupBy { it.goalId }
    }.getOrDefault(emptyMap())
}

internal fun saveGoalAttachments(
    context: Context,
    userId: String,
    grouped: Map<String, List<GoalAttachment>>
) {
    val arr = JSONArray()
    grouped.values.flatten().forEach { item ->
        arr.put(
            JSONObject().apply {
                put("id", item.id)
                put("goalId", item.goalId)
                put("type", item.type)
                put("title", item.title)
                put("mimeType", item.mimeType)
                put("uriString", item.uriString)
                put("localPath", item.localPath)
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

internal fun deleteGoalAttachmentFile(item: GoalAttachment) {
    if (item.localPath.isNotBlank()) {
        runCatching { File(item.localPath).delete() }
    }
}

internal fun resolveGoalUriDisplayName(context: Context, uri: Uri): String {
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
    }.getOrNull()?.trim().orEmpty()
}

internal fun copyGoalAttachmentToPrivateStorage(
    context: Context,
    goalId: String,
    uri: Uri,
    forcedType: String? = null
): GoalAttachment? {
    return runCatching {
        val rawName = resolveGoalUriDisplayName(context, uri)
        val mime = runCatching { context.contentResolver.getType(uri) }.getOrNull().orEmpty()
            .ifBlank { "*/*" }
        val resolvedType = forcedType ?: when {
            mime.startsWith("image/", ignoreCase = true) -> GoalAttachment.TYPE_IMAGE
            mime.startsWith("video/", ignoreCase = true) -> GoalAttachment.TYPE_VIDEO
            mime.contains("pdf", ignoreCase = true) || rawName.endsWith(".pdf", ignoreCase = true) ->
                GoalAttachment.TYPE_PDF
            else -> GoalAttachment.TYPE_DOC
        }
        val extFromMime = MimeTypeMap.getSingleton().getExtensionFromMimeType(mime).orEmpty()
        val extFromName = rawName.substringAfterLast('.', "").takeIf { it.length in 1..6 }.orEmpty()
        val ext = extFromName.ifBlank {
            extFromMime.ifBlank {
                when (resolvedType) {
                    GoalAttachment.TYPE_PDF -> "pdf"
                    GoalAttachment.TYPE_IMAGE -> "jpg"
                    GoalAttachment.TYPE_VIDEO -> "mp4"
                    else -> "bin"
                }
            }
        }.lowercase(Locale.US)

        val dir = File(context.filesDir, GOAL_ATTACHMENTS_DIR).apply { mkdirs() }
        val id = UUID.randomUUID().toString()
        val safeTarget = File(dir, "goal_${System.currentTimeMillis()}_${id.take(6)}.$ext")
        context.contentResolver.openInputStream(uri)?.use { input ->
            safeTarget.outputStream().use { output ->
                input.copyTo(output)
            }
        } ?: return null

        val defaultTitle = when (resolvedType) {
            GoalAttachment.TYPE_PDF -> "PDF Document"
            GoalAttachment.TYPE_IMAGE -> "Study Photo"
            GoalAttachment.TYPE_VIDEO -> "Study Video"
            else -> "Study Document"
        }
        GoalAttachment(
            id = id,
            goalId = goalId,
            type = resolvedType,
            title = rawName.ifBlank { defaultTitle },
            mimeType = mime,
            uriString = uri.toString(),
            localPath = safeTarget.absolutePath,
            addedAtMillis = System.currentTimeMillis()
        )
    }.getOrNull()
}

internal fun openGoalDocument(context: Context, attachment: GoalAttachment): Boolean {
    return runCatching {
        val targetUri: Uri = if (attachment.localPath.isNotBlank() && File(attachment.localPath).exists()) {
            FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                File(attachment.localPath)
            )
        } else if (attachment.uriString.isNotBlank()) {
            Uri.parse(attachment.uriString)
        } else {
            return false
        }
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(targetUri, attachment.mimeType.ifBlank { "*/*" })
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
        true
    }.getOrDefault(false)
}

@Composable
internal fun GoalAttachmentPickerDialog(
    goalTitle: String,
    onPickPdfOrDoc: () -> Unit,
    onPickPhoto: () -> Unit,
    onPickVideo: () -> Unit,
    onDismiss: () -> Unit
) {
    val colors = NoorStudyThemeTokens.colors
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.cardSurface,
        titleContentColor = colors.textPrimary,
        textContentColor = colors.textSecondary,
        shape = RoundedCornerShape(22.dp),
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = stringResource(R.string.goal_attach_dialog_title),
                    fontSize = 17.sp,
                    fontWeight = FontWeight.ExtraBold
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
                    title = stringResource(R.string.goal_attach_pdf_doc),
                    subtitle = stringResource(R.string.goal_attach_pdf_doc_sub),
                    onClick = onPickPdfOrDoc,
                    modifier = Modifier.testTag("goal_attach_option_doc")
                )
                AttachmentOptionRow(
                    icon = Icons.Outlined.Image,
                    iconBg = colors.skySoft,
                    iconTint = colors.sky,
                    title = stringResource(R.string.goal_attach_photo),
                    subtitle = stringResource(R.string.goal_attach_photo_sub),
                    onClick = onPickPhoto,
                    modifier = Modifier.testTag("goal_attach_option_photo")
                )
                AttachmentOptionRow(
                    icon = Icons.Outlined.VideoFile,
                    iconBg = colors.purpleSoft,
                    iconTint = colors.purple,
                    title = stringResource(R.string.goal_attach_video),
                    subtitle = stringResource(R.string.goal_attach_video_sub),
                    onClick = onPickVideo,
                    modifier = Modifier.testTag("goal_attach_option_video")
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
    icon: ImageVector,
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
internal fun GoalAttachmentChip(
    attachment: GoalAttachment,
    onOpen: () -> Unit,
    onRemove: () -> Unit
) {
    val colors = NoorStudyThemeTokens.colors
    val (icon, tint, bg) = when (attachment.type) {
        GoalAttachment.TYPE_PDF -> Triple(Icons.Outlined.PictureAsPdf, colors.danger, colors.dangerSoft)
        GoalAttachment.TYPE_IMAGE -> Triple(Icons.Outlined.Image, colors.sky, colors.skySoft)
        GoalAttachment.TYPE_VIDEO -> Triple(Icons.Outlined.VideoFile, colors.purple, colors.purpleSoft)
        else -> Triple(Icons.Outlined.Description, colors.gold, colors.goldBadgeFill)
    }

    Row(
        modifier = Modifier
            .widthIn(max = 220.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(bg)
            .border(1.dp, tint.copy(alpha = 0.25f), RoundedCornerShape(10.dp))
            .clickable(onClick = onOpen)
            .padding(start = 8.dp, end = 2.dp, top = 4.dp, bottom = 4.dp)
            .testTag("goal_attachment_chip_${attachment.id}"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(15.dp)
        )
        Text(
            text = attachment.title,
            color = colors.textPrimary,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false)
        )
        Box(
            modifier = Modifier
                .size(24.dp)
                .clip(CircleShape)
                .clickable(onClick = onRemove)
                .testTag("goal_attachment_remove_${attachment.id}"),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.Close,
                contentDescription = stringResource(R.string.goal_attach_remove),
                tint = colors.textMuted,
                modifier = Modifier.size(13.dp)
            )
        }
    }
}

@Composable
internal fun GoalImagePreviewDialog(
    attachment: GoalAttachment,
    onDismiss: () -> Unit
) {
    val bitmap by produceState<Bitmap?>(initialValue = null, attachment.localPath) {
        value = withContext(Dispatchers.IO) {
            if (attachment.localPath.isBlank()) null
            else runCatching { BitmapFactory.decodeFile(attachment.localPath) }.getOrNull()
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
                .padding(16.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = attachment.title,
                        color = Color.White,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .size(48.dp)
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

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .padding(vertical = 16.dp),
                    contentAlignment = Alignment.Center
                ) {
                    val bmp = bitmap
                    if (bmp != null) {
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = attachment.title,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(RoundedCornerShape(14.dp))
                        )
                    } else {
                        Text(
                            text = stringResource(R.string.goal_attach_open_error),
                            color = Color.White.copy(alpha = 0.8f),
                            fontSize = 13.5.sp,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun GoalVideoPreviewDialog(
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
                        text = attachment.title,
                        color = Color.White,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .size(48.dp)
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

                if (playbackError || attachment.localPath.isBlank()) {
                    Text(
                        text = stringResource(R.string.goal_attach_open_error),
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
