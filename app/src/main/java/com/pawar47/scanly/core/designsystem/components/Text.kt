package com.pawar47.scanly.core.designsystem.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import com.pawar47.scanly.core.designsystem.ScanlyTheme

/**
 * Scanly's text primitive.
 *
 * Built on `BasicText` rather than Material's `Text` so that type, colour and tracking come
 * exclusively from the design system — there is no Material text ramp underneath.
 */
@Composable
fun SText(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = ScanlyTheme.typography.body,
    color: Color = ScanlyTheme.colors.ink,
    textAlign: TextAlign? = null,
    maxLines: Int = Int.MAX_VALUE,
    minLines: Int = 1,
    overflow: TextOverflow = TextOverflow.Ellipsis,
    softWrap: Boolean = true,
    onTextLayout: ((TextLayoutResult) -> Unit)? = null,
) {
    val resolved = style.copy(color = color)
    BasicText(
        text = text,
        modifier = modifier,
        style = if (textAlign != null) resolved.copy(textAlign = textAlign) else resolved,
        onTextLayout = onTextLayout,
        overflow = overflow,
        softWrap = softWrap,
        maxLines = maxLines,
        minLines = minLines,
    )
}

@Composable
fun SAnnotatedText(
    text: AnnotatedString,
    modifier: Modifier = Modifier,
    style: TextStyle = ScanlyTheme.typography.body,
    color: Color = ScanlyTheme.colors.ink,
    maxLines: Int = Int.MAX_VALUE,
    overflow: TextOverflow = TextOverflow.Ellipsis,
) {
    BasicText(
        text = text,
        modifier = modifier,
        style = style.copy(color = color),
        overflow = overflow,
        maxLines = maxLines,
    )
}

/**
 * Selectable body text for OCR results and document information. Long-press selection and
 * copy work exactly as users expect from a system text view.
 */
@Composable
fun SSelectableText(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = ScanlyTheme.typography.body,
    color: Color = ScanlyTheme.colors.ink,
) {
    SelectionContainer {
        Box(modifier) {
            BasicText(
                text = text,
                style = style.copy(color = color),
            )
        }
    }
}
