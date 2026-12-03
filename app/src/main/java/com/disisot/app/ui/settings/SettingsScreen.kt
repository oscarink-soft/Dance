package com.disisot.app.ui.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.disisot.app.BuildConfig
import com.disisot.app.R
import com.disisot.app.data.settings.ThemeMode
import com.disisot.app.ui.components.AdaptiveBox
import com.disisot.app.ui.components.BackTextButton
import com.disisot.app.ui.components.Kicker
import com.disisot.app.ui.components.TopRow
import com.disisot.app.ui.components.horizontalMargin
import com.disisot.app.ui.theme.DanceTheme
import com.disisot.app.ui.theme.Spacing

@Composable
fun SettingsRoute(
    onBack: () -> Unit,
    viewModel: SettingsViewModel = viewModel(factory = SettingsViewModel.Factory),
) {
    val themeMode by viewModel.themeMode.collectAsStateWithLifecycle()
    SettingsScreen(themeMode = themeMode, onThemeChange = viewModel::setThemeMode, onBack = onBack)
}

@Composable
fun SettingsScreen(
    themeMode: ThemeMode,
    onThemeChange: (ThemeMode) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    versionName: String = BuildConfig.VERSION_NAME,
) {
    AdaptiveBox(
        modifier = modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing),
    ) {
        val margin = horizontalMargin()
        Column(Modifier.fillMaxSize()) {
            TopRow(
                modifier = Modifier.padding(start = margin - Spacing.sm, end = margin),
                start = { BackTextButton(stringResource(R.string.action_back), onBack) },
            )
            Column(
                Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = margin)
                    .widthIn(max = 640.dp),
            ) {
                Spacer(Modifier.height(Spacing.lg))
                Text(
                    text = stringResource(R.string.settings_title),
                    style = MaterialTheme.typography.displaySmall,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Spacer(Modifier.height(Spacing.xxl))
                Kicker(stringResource(R.string.settings_theme))
                Spacer(Modifier.height(Spacing.sm))
                Column(Modifier.selectableGroup()) {
                    HorizontalDivider(color = DanceTheme.colors.line)
                    ThemeOption(
                        title = stringResource(R.string.theme_light),
                        description = stringResource(R.string.theme_light_description),
                        selected = themeMode == ThemeMode.LIGHT,
                        onSelect = { onThemeChange(ThemeMode.LIGHT) },
                    )
                    HorizontalDivider(color = DanceTheme.colors.line)
                    ThemeOption(
                        title = stringResource(R.string.theme_dark),
                        description = stringResource(R.string.theme_dark_description),
                        selected = themeMode == ThemeMode.DARK,
                        onSelect = { onThemeChange(ThemeMode.DARK) },
                    )
                    HorizontalDivider(color = DanceTheme.colors.line)
                }
                Spacer(Modifier.height(Spacing.xxxl))
                Kicker(stringResource(R.string.settings_about))
                Spacer(Modifier.height(Spacing.md))
                Text(
                    text = stringResource(R.string.settings_version, versionName),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Spacer(Modifier.height(Spacing.xs))
                Text(
                    text = stringResource(R.string.settings_fonts),
                    style = MaterialTheme.typography.bodyMedium,
                    color = DanceTheme.colors.muted,
                )
                Spacer(Modifier.height(Spacing.xxl))
            }
        }
    }
}

@Composable
private fun ThemeOption(title: String, description: String, selected: Boolean, onSelect: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .selectable(selected = selected, onClick = onSelect, role = Role.RadioButton)
            .padding(vertical = Spacing.lg),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.onBackground)
            Spacer(Modifier.height(Spacing.xs))
            Text(text = description, style = MaterialTheme.typography.bodyMedium, color = DanceTheme.colors.muted)
        }
        Spacer(Modifier.width(Spacing.lg))
        RadioButton(
            selected = selected,
            onClick = null,
            colors = RadioButtonDefaults.colors(
                selectedColor = DanceTheme.colors.brandText,
                unselectedColor = DanceTheme.colors.muted,
            ),
        )
    }
}
