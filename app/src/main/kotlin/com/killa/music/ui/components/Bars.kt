package com.killa.music.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.killa.music.ui.theme.LocalKillaColors

/** App bar with an optional back arrow and text actions (the Shell navigation bar of the original app). */
@Composable
fun KTopBar(
    title: String,
    onBack: (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
) {
    val colors = LocalKillaColors.current
    Column(Modifier.fillMaxWidth().background(colors.surface)) {
        Row(
            Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .height(56.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (onBack != null) {
                KIconButton(KIcon.Back, onClick = onBack, modifier = Modifier.padding(start = 4.dp), description = "Back")
            } else {
                androidx.compose.foundation.Image(
                    painter = androidx.compose.ui.res.painterResource(if (colors.isDark) com.killa.music.R.drawable.bird_white else com.killa.music.R.drawable.bird_blue),
                    contentDescription = "KillaMusic",
                    modifier = Modifier.padding(start = 12.dp, end = 8.dp).size(35.dp),
                )
            }
            KText(
                title,
                modifier = Modifier.weight(1f).padding(start = if (onBack != null) 4.dp else 0.dp),
                size = 19.sp,
                semibold = true,
                maxLines = 1,
            )
            actions()
        }
        Divider()
    }
}

@Composable
fun TopBarTextAction(text: String, onClick: () -> Unit) {
    Box(
        Modifier
            .fillMaxHeight()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center,
    ) {
        KText(text, size = 15.sp, semibold = true)
    }
}

data class TabDestination(val route: String, val label: String, val icon: KIcon)

@Composable
fun KTabBar(
    tabs: List<TabDestination>,
    selectedRoute: String?,
    onSelect: (String) -> Unit,
) {
    val colors = LocalKillaColors.current
    Column(Modifier.fillMaxWidth().background(colors.surface).navigationBarsPadding()) {
        Divider()
        Row(Modifier.fillMaxWidth().height(64.dp)) {
            tabs.forEach { tab ->
                val selected = tab.route == selectedRoute
                val tint = if (selected) colors.accent else colors.textMuted
                Column(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clickable { onSelect(tab.route) },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterVertically),
                ) {
                    Icon(tab.icon.vector, contentDescription = null, modifier = Modifier.size(24.dp), tint = tint)
                    KText(tab.label, size = 12.sp, semibold = selected, color = tint, maxLines = 1)
                }
            }
        }
    }
}
