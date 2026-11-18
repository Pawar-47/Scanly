package com.pawar47.scanly.feature.library

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.pawar47.scanly.R
import com.pawar47.scanly.core.designsystem.ScanlyTheme
import com.pawar47.scanly.core.designsystem.components.Glyph
import com.pawar47.scanly.core.designsystem.components.SBadge
import com.pawar47.scanly.core.designsystem.components.SCard
import com.pawar47.scanly.core.designsystem.components.SText
import com.pawar47.scanly.core.designsystem.components.ScanlyIcon
import com.pawar47.scanly.core.ui.FileImage
import com.pawar47.scanly.domain.model.Document
import com.pawar47.scanly.domain.model.Formatting

/**
 * Library tile. Used by both Home (recent documents) and the full library, in grid and list
 * form, so a document looks the same wherever it appears.
 */
enum class DocumentLayout { Grid, List }

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun DocumentCard(
    document: Document,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    selectionMode: Boolean = false,
    selected: Boolean = false,
    onLongClick: (() -> Unit)? = null,
    layout: DocumentLayout = DocumentLayout.Grid,
) {
    val colors = ScanlyTheme.colors
    val shape = RoundedCornerShape(ScanlyTheme.radii.md)

    Column(
        modifier = modifier
            .clip(shape)
            .background(colors.surface)
            .border(
                width = if (selected) 2.dp else 1.dp,
                color = if (selected) colors.accent else colors.hairline,
                shape = shape,
            )
            .combinedClickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick,
                onLongClick = onLongClick,
            ),
    ) {
        when (layout) {
            DocumentLayout.Grid -> {
                Box {
                    FileImage(
                        path = document.thumbnailPath,
                        contentDescription = stringResource(R.string.cd_document_thumbnail),
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(0.78f),
                        maxDimension = 480,
                        shape = RoundedCornerShape(topStart = ScanlyTheme.radii.md, topEnd = ScanlyTheme.radii.md),
                    )
                    Row(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(ScanlyTheme.spacing.sm),
                        horizontalArrangement = Arrangement.spacedBy(ScanlyTheme.spacing.xs),
                    ) {
                        if (document.favourite) {
                            SelectionDot(filled = true, glyph = Glyph.StarFilled)
                        }
                        if (selectionMode) {
                            SelectionDot(filled = selected, glyph = if (selected) Glyph.Check else null)
                        }
                    }
                    if (document.pageCount > 1) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .padding(ScanlyTheme.spacing.sm),
                        ) {
                            SBadge(text = "${document.pageCount}", contentColor = colors.ink)
                        }
                    }
                }
                Column(modifier = Modifier.padding(ScanlyTheme.spacing.md)) {
                    SText(
                        text = document.title,
                        style = ScanlyTheme.typography.bodyStrong,
                        color = colors.ink,
                        maxLines = 2,
                    )
                    Spacer(Modifier.height(2.dp))
                    SText(
                        text = documentMeta(document),
                        style = ScanlyTheme.typography.caption,
                        color = colors.inkTertiary,
                        maxLines = 1,
                    )
                }
            }

            DocumentLayout.List -> {
                Row(
                    modifier = Modifier.padding(ScanlyTheme.spacing.md),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    FileImage(
                        path = document.thumbnailPath,
                        contentDescription = stringResource(R.string.cd_document_thumbnail),
                        modifier = Modifier
                            .size(width = 46.dp, height = 60.dp)
                            .clip(RoundedCornerShape(ScanlyTheme.radii.xs)),
                        maxDimension = 240,
                    )
                    Spacer(Modifier.size(ScanlyTheme.spacing.md))
                    Column(modifier = Modifier.weight(1f)) {
                        SText(
                            text = document.title,
                            style = ScanlyTheme.typography.bodyStrong,
                            color = colors.ink,
                            maxLines = 1,
                        )
                        Spacer(Modifier.height(2.dp))
                        SText(
                            text = documentMeta(document),
                            style = ScanlyTheme.typography.caption,
                            color = colors.inkTertiary,
                            maxLines = 1,
                        )
                    }
                    if (selectionMode) {
                        SelectionDot(filled = selected, glyph = if (selected) Glyph.Check else null)
                    } else if (document.favourite) {
                        ScanlyIcon(glyph = Glyph.StarFilled, tint = colors.amber, size = 18.dp)
                    }
                }
            }
        }
    }
}

@Composable
private fun SelectionDot(filled: Boolean, glyph: Glyph?) {
    val colors = ScanlyTheme.colors
    Box(
        modifier = Modifier
            .size(24.dp)
            .clip(CircleShape)
            .background(if (filled) colors.accent else colors.surface.copy(alpha = 0.85f))
            .border(1.dp, if (filled) colors.accent else colors.hairline, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        if (glyph != null) {
            ScanlyIcon(
                glyph = glyph,
                tint = if (filled) colors.onAccent else colors.ink,
                size = 14.dp,
                strokeWidth = 2.dp,
            )
        }
    }
}

fun documentMeta(document: Document): String {
    val pages = Formatting.pageCountLabel(document.pageCount)
    val size = Formatting.fileSize(document.sizeBytes)
    return "$pages · $size"
}
