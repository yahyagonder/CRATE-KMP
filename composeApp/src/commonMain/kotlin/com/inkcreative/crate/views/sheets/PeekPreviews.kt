//
//  PeekPreviews.kt
//  crate
//
//  Preview renderers used by the PEEK sheet.
//

package com.inkcreative.crate.views.sheets

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.inkcreative.crate.designsystem.CrateIcons
import com.inkcreative.crate.designsystem.CrateType
import com.inkcreative.crate.designsystem.LocalCrateTheme
import com.inkcreative.crate.designsystem.TextSize
import com.inkcreative.crate.models.PeekContent
import com.inkcreative.crate.platform.decodePlatformImage
import com.inkcreative.crate.utilities.L

@Composable
fun PeekContentView(content: PeekContent) {
    when (content) {
        is PeekContent.Text -> TextPreview(content.text)
        is PeekContent.Binary -> HexDumpPreview(content.label, content.bytes)
        is PeekContent.Image -> ImagePreview(content.data)
        is PeekContent.Unavailable -> PeekPlaceholder(CrateIcons.Cube, content.reason)
    }
}

@Composable
fun PeekPlaceholder(symbol: ImageVector, message: String) {
    val theme = LocalCrateTheme.current
    Column(
        Modifier.fillMaxWidth().defaultMinSize(minHeight = 140.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterVertically)
    ) {
        Icon(symbol, contentDescription = null, modifier = Modifier.size(30.dp), tint = theme.accent)
        Text(message, style = CrateType.mono(TextSize.CAPTION, FontWeight.SemiBold), color = theme.secondaryText, textAlign = TextAlign.Center)
    }
}

@Composable
private fun TextPreview(text: String) {
    val theme = LocalCrateTheme.current
    val lines = remember(text) { text.split('\n').take(400) }
    val style = CrateType.mono(TextSize.CAPTION)
    SelectionContainer {
        Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
            lines.forEachIndexed { number, line ->
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        (number + 1).toString().padStart(3, '0'),
                        modifier = Modifier.width(28.dp),
                        style = style,
                        color = theme.secondaryText.copy(alpha = 0.7f),
                        textAlign = TextAlign.End,
                        maxLines = 1,
                        softWrap = false
                    )
                    Text(line.ifEmpty { " " }, modifier = Modifier.weight(1f), style = style, color = theme.primaryText)
                }
            }
        }
    }
}

@Composable
private fun HexDumpPreview(label: String, bytes: ByteArray) {
    val theme = LocalCrateTheme.current
    val rows = remember(bytes) {
        (0 until minOf(bytes.size, 512) step 8).map { offset ->
            val chunk = bytes.copyOfRange(offset, minOf(offset + 8, bytes.size))
            Triple(
                offset.toString(16).uppercase().padStart(6, '0'),
                chunk.joinToString(" ") { (it.toInt() and 0xFF).toString(16).uppercase().padStart(2, '0') }.padEnd(23),
                chunk.map { byte -> (byte.toInt() and 0xFF).let { if (it in 0x20..0x7E) it.toChar() else '.' } }.joinToString("")
            )
        }
    }
    val style = CrateType.mono(TextSize.CAPTION2)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(L("TYPE: %s", label), style = CrateType.mono(TextSize.CAPTION, FontWeight.Bold), color = theme.accent)
        SelectionContainer {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                for ((offset, hex, ascii) in rows) {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(offset, style = style, color = theme.secondaryText, maxLines = 1, softWrap = false)
                        Text(hex, style = style, color = theme.primaryText, maxLines = 1, softWrap = false)
                        Text(ascii, style = style, color = theme.secondaryText, maxLines = 1, softWrap = false)
                    }
                }
            }
        }
    }
}

@Composable
private fun ImagePreview(data: ByteArray) {
    val bitmap = remember(data) { decodePlatformImage(data) }
    if (bitmap != null) {
        Image(bitmap, contentDescription = null, modifier = Modifier.fillMaxWidth().heightIn(max = 360.dp), contentScale = ContentScale.Fit)
    } else {
        PeekPlaceholder(CrateIcons.Photo, L("IMAGE CODEC UNSUPPORTED"))
    }
}
