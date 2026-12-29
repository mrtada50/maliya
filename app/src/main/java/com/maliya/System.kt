package com.maliya
import androidx.compose.animation.core.*
import androidx.compose.foundation.interaction.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight

private val base = Typography()
val AppType = base.copy(
    displaySmall = base.displaySmall.copy(fontWeight = FontWeight.ExtraBold),
    headlineSmall = base.headlineSmall.copy(fontWeight = FontWeight.Bold),
    titleLarge = base.titleLarge.copy(fontWeight = FontWeight.Bold),
    titleMedium = base.titleMedium.copy(fontWeight = FontWeight.SemiBold))

@Composable fun Modifier.bounce(source: InteractionSource): Modifier {
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.94f else 1f, spring(dampingRatio = 0.5f, stiffness = 500f), label = "press")
    return graphicsLayer { scaleX = scale; scaleY = scale }
}

@Composable fun AnimatedMoney(value: Long, style: TextStyle, color: Color) {
    var from by remember { mutableStateOf(0L) }
    var shown by remember { mutableStateOf(0L) }
    LaunchedEffect(value) {
        from = shown
        animate(0f, 1f, animationSpec = tween(700, easing = FastOutSlowInEasing)) { p, _ ->
            shown = if (p >= 1f) value else from + ((value - from) * p.toDouble()).toLong()
        }
        shown = value
    }
    Text(money(shown), style = style, color = color)
}

@Composable fun AppRail(selected: Int, select: (Int) -> Unit) {
    val titles = listOf(R.string.home, R.string.transactions, R.string.budget, R.string.savings, R.string.settings)
    val icons = listOf(R.drawable.nav_home, R.drawable.nav_list, R.drawable.nav_budget, R.drawable.nav_save, R.drawable.nav_set)
    NavigationRail { titles.forEachIndexed { i, title ->
        NavigationRailItem(selected == i, { select(i) }, { Icon(painterResource(icons[i]), null) }, label = { Text(stringResource(title)) })
    } }
}
