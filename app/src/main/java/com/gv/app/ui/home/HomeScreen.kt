package com.gv.app.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.List
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.FitnessCenter
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.gv.app.BuildConfig
import com.gv.app.data.local.ThemePreference
import com.gv.app.ui.calendar.CalendarScreen
import com.gv.app.ui.common.SettingsViewModel
import com.gv.app.ui.common.SyncStatusBanner
import com.gv.app.ui.domotics.LightsScreen
import com.gv.app.ui.fitness.FitnessScreen
import com.gv.app.ui.money.MoneyScreen
import com.gv.app.ui.otros.OtrosScreen
import com.gv.app.ui.rutas.RutasScreen
import com.gv.app.ui.tasks.TasksScreen
import com.gv.app.ui.theme.GvColors
import com.gv.app.ui.theme.LocalSpacing

/**
 * The bottom bar, in the order the web's nav reads: Tasks first (it is where the app opens),
 * then Money, Calendar and Fitness, with everything secondary under Otros.
 */
private enum class HomeTab(val label: String, val icon: ImageVector) {
    TASKS("Tasks", Icons.AutoMirrored.Outlined.List),
    FINANCE("Finance", Icons.Outlined.AccountBalanceWallet),
    CALENDAR("Calendar", Icons.Outlined.CalendarMonth),
    FITNESS("Fitness", Icons.Outlined.FitnessCenter),
    OTROS("Otros", Icons.Outlined.MoreHoriz),

    // The `semiprivate` flavour's tabs: only what the semiprivate token may reach.
    LIGHTS("Lights", Icons.Outlined.Lightbulb),
    RUTAS("Rutas", Icons.Outlined.Map),
}

private val homeTabs: List<HomeTab> =
    if (BuildConfig.SEMIPRIVATE) {
        listOf(HomeTab.LIGHTS, HomeTab.RUTAS)
    } else {
        listOf(HomeTab.TASKS, HomeTab.FINANCE, HomeTab.CALENDAR, HomeTab.FITNESS, HomeTab.OTROS)
    }

@Composable
fun HomeScreen() {
    var selected by rememberSaveable { mutableStateOf(homeTabs.first()) }
    HomeFrame(
        title = selected.label,
        bottomBar = { GvNavigationBar(selected = selected, onSelect = { selected = it }) },
    ) {
        when (selected) {
            HomeTab.TASKS -> TasksScreen()
            HomeTab.FINANCE -> MoneyScreen()
            HomeTab.CALENDAR -> CalendarScreen()
            HomeTab.FITNESS -> FitnessScreen()
            HomeTab.OTROS -> OtrosScreen()
            HomeTab.LIGHTS -> LightsScreen()
            HomeTab.RUTAS -> RutasScreen()
        }
    }
}

@Composable
private fun HomeFrame(
    title: String,
    bottomBar: @Composable () -> Unit,
    content: @Composable () -> Unit,
) {
    Scaffold(containerColor = GvColors.Bg, bottomBar = bottomBar) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            TopBar(title = title)
            SyncStatusBanner()
            Box(modifier = Modifier.weight(1f)) { content() }
        }
    }
}

@Composable
private fun TopBar(title: String, settings: SettingsViewModel = viewModel()) {
    val spacing = LocalSpacing.current
    val theme by settings.theme.collectAsStateWithLifecycle()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(GvColors.BgLight)
            .padding(start = spacing.xl, end = spacing.sm, top = spacing.xs, bottom = spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(title, style = MaterialTheme.typography.titleMedium, color = GvColors.Text)
        IconButton(onClick = settings::cycleTheme) {
            // Show the mode you'd switch to: in light → moon, otherwise → sun.
            Icon(
                imageVector = if (theme == ThemePreference.LIGHT) Icons.Outlined.DarkMode else Icons.Outlined.LightMode,
                contentDescription = if (theme == ThemePreference.LIGHT) "Switch to dark" else "Switch to light",
                tint = GvColors.TextMuted,
            )
        }
    }
}

@Composable
private fun GvNavigationBar(
    selected: HomeTab,
    onSelect: (HomeTab) -> Unit,
) {
    NavigationBar(
        containerColor = GvColors.BgLight,
        contentColor = GvColors.Text,
    ) {
        homeTabs.forEach { tab ->
            NavigationBarItem(
                selected = selected == tab,
                onClick = { onSelect(tab) },
                icon = { Icon(tab.icon, contentDescription = tab.label) },
                // A label that does not fit is clipped rather than wrapped onto a second line,
                // which would shove the bar taller.
                label = { Text(tab.label, maxLines = 1, softWrap = false) },
                colors = NavigationBarItemDefaults.colors(
                    selectedIconColor = GvColors.Primary,
                    selectedTextColor = GvColors.Primary,
                    indicatorColor = GvColors.Primary.copy(alpha = 0.10f),
                    unselectedIconColor = GvColors.TextMuted,
                    unselectedTextColor = GvColors.TextMuted,
                ),
            )
        }
    }
}
