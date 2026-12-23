package com.zirakusa.notas.ui.screens

import com.zirakusa.notas.IconCard
import com.zirakusa.familia.hub.HubIpc
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.layout.ColumnScope
import com.zirakusa.familia.ui.FamiliaGroup
import com.zirakusa.familia.ui.FamiliaSwitch
import com.zirakusa.notas.ui.NotesState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zirakusa.notas.R
import com.zirakusa.notas.ui.theme.Accent
import com.zirakusa.notas.ui.theme.NotesColors
import com.zirakusa.notas.ui.theme.ThemeMode
import androidx.compose.runtime.saveable.rememberSaveable
import com.zirakusa.familia.ui.FamiliaPage
import com.zirakusa.familia.ui.FamiliaPageScreen
import com.zirakusa.familia.ui.FamiliaSettingsRows
import com.zirakusa.familia.ui.FamiliaMcp
import com.zirakusa.familia.ui.LookPage
import com.zirakusa.familia.ui.ThemeChoices
import com.zirakusa.familia.ui.AccentChoices

/**
 * «Ajustes»: the family's settings from Stone (module `familia`): Temas y personalización (Sistema, Claro u Oscuro and
 * the accent, plus «Mío»), Pantalla inmersiva, Idioma, Conexión IPC con Gateway Hub, Opiniones y sugerencias and Sobre Notas.
 */
@Composable fun SettingsScreen(state: NotesState, onMcp: () -> Unit, onBack: () -> Unit) =
    SettingsScreen(state.themeMode, state.accent, state::changeTheme, state::changeAccent, onMcp, onBack, state.openHub, { state.openHub = false }) {
        FamiliaGroup {
            FamiliaSwitch(stringResource(R.string.card_colors), stringResource(R.string.card_colors_text), state.cardColors, state::changeCardColors)
            FamiliaSwitch(stringResource(R.string.watermark), stringResource(R.string.watermark_text), state.watermark, state::changeWatermark)
            FamiliaSwitch(stringResource(R.string.weekly), stringResource(R.string.weekly_text_setting), state.weekly, state::changeWeekly)
        }
    }

@Composable fun SettingsScreen(mode: ThemeMode, accent: Accent, onMode: (ThemeMode) -> Unit, onAccent: (Accent) -> Unit, onMcp: () -> Unit, onBack: () -> Unit,
    openHub: Boolean = false, hubOpened: () -> Unit = {}, extra: @Composable ColumnScope.() -> Unit = {}) {
    var page by rememberSaveable { mutableStateOf<FamiliaPage?>(null) }
    LaunchedEffect(openHub) { if (openHub) { page = FamiliaPage.HUB; hubOpened() } }
    LaunchedEffect(Unit) { HubIpc.refresh() }
    page?.let { shown ->
        FamiliaPageScreen(shown, { page = it }) {
            LookPage(theme = {
                Text(stringResource(R.string.theme_hint), color = NotesColors.Muted, fontSize = 14.sp)
                ThemeChoices(listOf(stringResource(R.string.theme_system), stringResource(R.string.theme_light), stringResource(R.string.theme_dark)),
                    mode.ordinal) { onMode(ThemeMode.entries[it]) }
            }, accent = {
                AccentChoices(Accent.entries.map { it.color }, Accent.entries.map { stringResource(accentNames.getValue(it)) }, accent.ordinal) {
                    onAccent(Accent.entries[it])
                }
            }, icon = { IconCard(NotesColors.Card, NotesColors.Text, NotesColors.Muted, NotesColors.Accent) },
                onReset = { onMode(ThemeMode.DARK); onAccent(Accent.AMARILLO) })
        }
        return
    }
    Column(Modifier.fillMaxSize().background(NotesColors.Background).systemBarsPadding().padding(16.dp).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            RoundButton(Icons.AutoMirrored.Outlined.ArrowBack, stringResource(R.string.back), onClick = onBack)
            Text(stringResource(R.string.settings), Modifier.padding(start = 16.dp), fontSize = 26.sp)
        }
        extra()
        val status = stringResource(if (HubIpc.enabled) com.zirakusa.familia.R.string.familia_hub_status_on else R.string.mcp_status_off)
        FamiliaSettingsRows({ page = it }, FamiliaMcp(HubIpc.enabled, status, ipc = true) { page = FamiliaPage.HUB })
    }
}

private val accentNames = mapOf(
    Accent.AMARILLO to R.string.accent_yellow, Accent.NARANJA to R.string.accent_orange, Accent.ROSA to R.string.accent_pink,
    Accent.MORADO to R.string.accent_purple, Accent.AZUL to R.string.accent_blue, Accent.VERDE to R.string.accent_green,
)
