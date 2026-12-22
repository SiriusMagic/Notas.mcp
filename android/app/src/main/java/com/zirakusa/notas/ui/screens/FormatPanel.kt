package com.zirakusa.notas.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.FormatListBulleted
import androidx.compose.material.icons.outlined.Checklist
import androidx.compose.material.icons.outlined.FormatBold
import androidx.compose.material.icons.outlined.FormatItalic
import androidx.compose.material.icons.outlined.FormatListNumbered
import androidx.compose.material.icons.outlined.FormatStrikethrough
import androidx.compose.material.icons.outlined.FormatUnderlined
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.automirrored.outlined.FormatAlignLeft
import androidx.compose.material.icons.automirrored.outlined.FormatAlignRight
import androidx.compose.material.icons.automirrored.outlined.FormatIndentDecrease
import androidx.compose.material.icons.automirrored.outlined.FormatIndentIncrease
import androidx.compose.material.icons.outlined.BorderColor
import androidx.compose.material.icons.outlined.FormatAlignCenter
import androidx.compose.material.icons.outlined.FormatColorReset
import androidx.compose.material.icons.outlined.FormatColorText
import androidx.compose.material.icons.outlined.FormatQuote
import androidx.compose.material.icons.outlined.FormatSize
import androidx.compose.material.icons.outlined.HorizontalRule
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.core.graphics.toColorInt
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zirakusa.notas.R
import com.zirakusa.notas.data.TextEdits
import com.zirakusa.notas.ui.Editing
import com.zirakusa.notas.ui.theme.NotesColors

/**
 * «Aa»: H1–H4 / Cuerpo for the line; B I U S, size, text colour and highlight for the selection; alignment, indent,
 * quote and divider; numbered, bullet and check lists.
 */
@Composable fun FormatPanel(e: Editing, onDone: () -> Unit) = BottomPanel(onDone) {
    val level = e.heading
    var picking by remember { mutableStateOf<String?>(null) }
    Group {
        listOf("H1", "H2", "H3", "H4").forEachIndexed { i, label ->
            Cell(level == i + 1, { e.tool { TextEdits.togglePrefix(it, TextEdits.headings[i]) } }) {
                Text(label, fontSize = 20.sp, fontWeight = FontWeight.SemiBold, color = color(level == i + 1))
            }
        }
        Cell(level == 0, { e.tool(TextEdits::body) }) { Text(stringResource(R.string.body_text), fontSize = 16.sp, color = color(level == 0)) }
    }
    Group {
        Mark(Icons.Outlined.FormatBold, R.string.bold) { e.tool { TextEdits.wrap(it, "**") } }
        Mark(Icons.Outlined.FormatItalic, R.string.italic) { e.tool { TextEdits.wrap(it, "*") } }
        Mark(Icons.Outlined.FormatUnderlined, R.string.underline) { e.tool { TextEdits.wrap(it, "__") } }
        Mark(Icons.Outlined.FormatStrikethrough, R.string.strike) { e.tool { TextEdits.wrap(it, "~~") } }
    }
    Group {
        Cell(picking == "size", { picking = if (picking == "size") null else "size" }) { Icon(Icons.Outlined.FormatSize, stringResource(R.string.text_size), tint = color(picking == "size")) }
        Cell(picking == "color", { picking = if (picking == "color") null else "color" }) { Icon(Icons.Outlined.FormatColorText, stringResource(R.string.text_color), tint = color(picking == "color")) }
        Cell(picking == "bg", { picking = if (picking == "bg") null else "bg" }) { Icon(Icons.Outlined.BorderColor, stringResource(R.string.highlight), tint = color(picking == "bg")) }
    }
    when (picking) {
        "size" -> LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(TextEdits.sizes) { size ->
                Box(Modifier.height(44.dp).clip(RoundedCornerShape(12.dp)).background(NotesColors.Chip).clickable { e.tool { TextEdits.style(it, "size", size.toString()) } }
                    .padding(horizontal = 14.dp), contentAlignment = Alignment.Center) { Text(size.toString(), fontSize = 16.sp) }
            }
        }
        "color", "bg" -> LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            val kind = picking!!
            item {
                Box(Modifier.size(40.dp).clip(CircleShape).background(NotesColors.Chip).clickable { e.tool { TextEdits.style(it, kind, null) } },
                    contentAlignment = Alignment.Center) { Icon(Icons.Outlined.FormatColorReset, stringResource(R.string.no_color), tint = NotesColors.Muted) }
            }
            items(palette) { hex ->
                Box(Modifier.size(40.dp).clip(CircleShape).background(Color(hex.toColorInt())).border(1.dp, NotesColors.Chip, CircleShape)
                    .clickable { e.tool { TextEdits.style(it, kind, hex) } })
            }
        }
    }
    Group {
        val align = e.alignment
        Cell(align == TextEdits.Align.LEFT, { e.tool { TextEdits.align(it, TextEdits.Align.LEFT) } }) { Icon(Icons.AutoMirrored.Outlined.FormatAlignLeft, stringResource(R.string.align_left), tint = color(align == TextEdits.Align.LEFT)) }
        Cell(align == TextEdits.Align.CENTER, { e.tool { TextEdits.align(it, TextEdits.Align.CENTER) } }) { Icon(Icons.Outlined.FormatAlignCenter, stringResource(R.string.align_center), tint = color(align == TextEdits.Align.CENTER)) }
        Cell(align == TextEdits.Align.RIGHT, { e.tool { TextEdits.align(it, TextEdits.Align.RIGHT) } }) { Icon(Icons.AutoMirrored.Outlined.FormatAlignRight, stringResource(R.string.align_right), tint = color(align == TextEdits.Align.RIGHT)) }
        Mark(Icons.AutoMirrored.Outlined.FormatIndentDecrease, R.string.outdent) { e.tool { TextEdits.indent(it, -1) } }
        Mark(Icons.AutoMirrored.Outlined.FormatIndentIncrease, R.string.indent) { e.tool { TextEdits.indent(it, 1) } }
    }
    Group {
        Mark(Icons.Outlined.FormatListNumbered, R.string.numbered_list) { e.tool { TextEdits.togglePrefix(it, "1. ") } }
        Mark(Icons.AutoMirrored.Outlined.FormatListBulleted, R.string.bullet_list) { e.tool { TextEdits.togglePrefix(it, TextEdits.BULLET) } }
        Mark(Icons.Outlined.Checklist, R.string.checklist) { e.tool(TextEdits::cycleCheck) }
        Mark(Icons.Outlined.FormatQuote, R.string.quote) { e.tool { TextEdits.togglePrefix(it, TextEdits.QUOTE) } }
        Mark(Icons.Outlined.HorizontalRule, R.string.divider) { e.tool(TextEdits::divider) }
    }
}

/** Text and highlight colours offered in «Aa» (our own palette). */
val palette = listOf("#E53935", "#FB8C00", "#F5C518", "#43A047", "#00897B", "#1E88E5", "#5E35B1", "#D81B60", "#6D4C41", "#757575", "#000000", "#FFFFFF")

private fun color(on: Boolean) = if (on) NotesColors.OnAccent else NotesColors.Text

@Composable private fun Group(content: @Composable RowScope.() -> Unit) =
    Row(Modifier.height(56.dp).clip(RoundedCornerShape(16.dp)).background(NotesColors.Chip), horizontalArrangement = Arrangement.spacedBy(1.dp), content = content)

@Composable private fun RowScope.Cell(on: Boolean, onClick: () -> Unit, content: @Composable () -> Unit) =
    Box(Modifier.weight(1f).fillMaxHeight().background(if (on) NotesColors.Accent else NotesColors.Chip).clickable(onClick = onClick),
        contentAlignment = Alignment.Center) { content() }

@Composable private fun RowScope.Mark(icon: ImageVector, label: Int, onClick: () -> Unit) =
    Cell(false, onClick) { Icon(icon, stringResource(label), tint = NotesColors.Text) }
