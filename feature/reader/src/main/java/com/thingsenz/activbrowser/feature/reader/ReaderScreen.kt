package com.thingsenz.activbrowser.feature.reader

import android.R
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.TextDecrease
import androidx.compose.material.icons.filled.TextIncrease
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.times
import com.thingsenz.activbrowser.core.data.Article
import com.thingsenz.activbrowser.core.ui.IconAction
import com.thingsenz.activbrowser.core.ui.ScreenFrame

@Composable
fun ReaderScreen(
    article: Article,
    textScale: Int,
    onResize: (by: Int) -> Unit,
    onBack: () -> Unit
) {
    val scale = textScale / 100f
    ScreenFrame(
        title = "Reader",
        onBack = onBack,
        actions = {
            IconAction(Icons.Default.TextDecrease,"Smaller text") { onResize(-10) }
            IconAction(Icons.Default.TextIncrease,"Larger text") { onResize(+10) }
        }
    ) {
        Box(Modifier.fillMaxSize(), Alignment.TopCenter) {
            SelectionContainer {
                LazyColumn(
                    Modifier.widthIn(max = 680.dp),
                    contentPadding = PaddingValues(24.dp)
                ) {
                    item {
                        Text(article.title, style = MaterialTheme.typography.headlineMedium.scaled(scale))
                        if (article.byline.isNotEmpty())
                                Text(article.byline, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    items(article.blocks) {
                        Block(it,scale)
                    }
                }
            }
        }
    }
}

@Composable
private fun Block(block: Article.Block, scale: Float) {
    val type = MaterialTheme.typography
    val style = when (block.tag) {
        "h1", "h2" -> type.titleLarge
        "h3", "h4" -> type.titleMedium
        "pre" -> type.bodyMedium.copy(fontFamily = FontFamily.Monospace)
        "blockquote" -> type.bodyLarge.copy(fontStyle = FontStyle.Italic)
        else -> type.bodyLarge
    }
    Text(
        if (block.tag == "li") "•  ${block.text}" else block.text,
        Modifier.padding(top = 16.dp), style = style.scaled(scale),
    )
}

private fun TextStyle.scaled(scale: Float) = copy(fontSize = scale * fontSize, lineHeight = scale * lineHeight)
