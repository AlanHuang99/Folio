package com.folio.reader.ui.screens.reader

import android.graphics.Color
import android.text.method.LinkMovementMethod
import android.util.TypedValue
import android.widget.TextView
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.text.HtmlCompat

/** Renders article HTML with Android's standard semantic spans and tappable links. */
@Composable
fun HtmlText(html: String, modifier: Modifier = Modifier) {
    val textColor = MaterialTheme.colorScheme.onSurface.toArgb()
    val linkColor = MaterialTheme.colorScheme.primary.toArgb()
    val bodyStyle = MaterialTheme.typography.bodyLarge
    val textSizeSp = bodyStyle.fontSize.value
    val lineSpacingMultiplier = bodyStyle.lineHeight.value / textSizeSp

    AndroidView(
        modifier = modifier,
        factory = { context ->
            TextView(context).apply {
                setBackgroundColor(Color.TRANSPARENT)
                includeFontPadding = false
                linksClickable = true
                movementMethod = LinkMovementMethod.getInstance()
            }
        },
        update = { view ->
            view.text = HtmlCompat.fromHtml(html, HtmlCompat.FROM_HTML_MODE_COMPACT)
            view.setTextColor(textColor)
            view.setLinkTextColor(linkColor)
            view.setTextSize(TypedValue.COMPLEX_UNIT_SP, textSizeSp)
            view.setLineSpacing(0f, lineSpacingMultiplier)
        },
    )
}
