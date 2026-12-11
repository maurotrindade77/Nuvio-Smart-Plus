package com.nuviosmartplus.tv

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.tv.material3.Border
import androidx.tv.material3.Button
import androidx.tv.material3.ButtonDefaults
import androidx.tv.material3.Card
import androidx.tv.material3.CardDefaults
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import androidx.tv.material3.darkColorScheme

internal val Ink = Color(0xFF101412)
internal val Panel = Color(0xFF202824)
internal val Paper = Color(0xFFF6F5EC)
internal val Muted = Color(0xFFBCC9BF)
internal val Mint = Color(0xFFD1F997)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowCompat.getInsetsController(window, window.decorView).apply {
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(WindowInsetsCompat.Type.systemBars())
        }
        setContent {
            MaterialTheme(
                colorScheme = darkColorScheme(
                    primary = Mint,
                    onPrimary = Ink,
                    background = Ink,
                    onBackground = Paper,
                    surface = Panel,
                    onSurface = Paper,
                ),
            ) {
                NuvioExperience()
            }
        }
    }
}

private enum class Screen { Catalog, Details, Player }

private enum class DemoTitle(
    @StringRes val title: Int,
    @StringRes val description: Int,
    @DrawableRes val cover: Int,
) {
    Aurora(R.string.title_aurora, R.string.description_aurora, R.drawable.cover_aurora),
    Dunes(R.string.title_dunes, R.string.description_dunes, R.drawable.cover_dunes),
    Coast(R.string.title_coast, R.string.description_coast, R.drawable.cover_coast),
}

@Composable
internal fun DemoExperience(onExit: () -> Unit) {
    var screen by rememberSaveable { mutableStateOf(Screen.Catalog) }
    var selected by rememberSaveable { mutableStateOf(DemoTitle.Aurora) }

    BackHandler {
        when (screen) {
            Screen.Player -> screen = Screen.Details
            Screen.Details -> screen = Screen.Catalog
            Screen.Catalog -> onExit()
        }
    }

    when (screen) {
        Screen.Catalog -> CatalogScreen(selected) { title ->
            selected = title
            screen = Screen.Details
        }

        Screen.Details -> DetailsScreen(
            title = selected,
            onPlay = { screen = Screen.Player },
            onBack = { screen = Screen.Catalog },
        )

        Screen.Player -> SmartPlayer(
            title = stringResource(selected.title),
            onBack = { screen = Screen.Details },
        )
    }
}

@Composable
private fun CatalogScreen(selected: DemoTitle, onOpen: (DemoTitle) -> Unit) {
    val selectedFocus = remember { FocusRequester() }
    BoxWithConstraints(Modifier.fillMaxSize().background(Ink)) {
        val compact = maxHeight < 500.dp || maxWidth < 820.dp
        val side = maxWidth * 0.06f
        val edge = maxHeight * 0.065f
        Image(
            painter = painterResource(R.drawable.cover_aurora),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            alignment = Alignment.TopCenter,
            modifier = Modifier.fillMaxWidth().heightIn(max = maxHeight * 0.70f),
        )
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(
                    0f to Ink.copy(alpha = 0.32f),
                    0.40f to Ink.copy(alpha = 0.86f),
                    0.69f to Ink,
                ),
            ),
        )
        Column(
            Modifier.fillMaxSize().padding(horizontal = side, vertical = edge),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Brand()
            Column(verticalArrangement = Arrangement.spacedBy(if (compact) 3.dp else 6.dp)) {
                Text(
                    text = stringResource(R.string.catalog_heading),
                    fontFamily = FontFamily.Serif,
                    fontSize = if (compact) 36.sp else 50.sp,
                    lineHeight = if (compact) 42.sp else 56.sp,
                    color = Paper,
                )
                Text(
                    text = stringResource(R.string.catalog_intro),
                    fontSize = if (compact) 15.sp else 18.sp,
                    color = Muted,
                )
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(if (compact) 14.dp else 22.dp),
            ) {
                DemoTitle.entries.forEach { title ->
                    val shape = RoundedCornerShape(15.dp)
                    val label = stringResource(title.title)
                    Card(
                        onClick = { onOpen(title) },
                        modifier = Modifier
                            .weight(1f)
                            .then(if (title == selected) Modifier.focusRequester(selectedFocus) else Modifier),
                        shape = CardDefaults.shape(shape),
                        colors = CardDefaults.colors(
                            containerColor = Panel,
                            contentColor = Paper,
                            focusedContainerColor = Mint,
                            focusedContentColor = Ink,
                        ),
                        scale = CardDefaults.scale(focusedScale = 1.045f),
                        border = CardDefaults.border(
                            focusedBorder = Border(
                                border = androidx.compose.foundation.BorderStroke(3.dp, Mint),
                                shape = shape,
                            ),
                        ),
                    ) {
                        Image(
                            painter = painterResource(title.cover),
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxWidth().aspectRatio(if (compact) 2.05f else 1.90f),
                        )
                        Text(
                            text = label,
                            modifier = Modifier.padding(
                                horizontal = if (compact) 10.dp else 16.dp,
                                vertical = if (compact) 8.dp else 12.dp,
                            ),
                            fontSize = if (compact) 14.sp else 18.sp,
                            maxLines = 1,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }
            Text(
                text = stringResource(R.string.catalog_hint),
                fontSize = if (compact) 12.sp else 14.sp,
                color = Muted,
            )
        }
    }
    LaunchedEffect(selected) { selectedFocus.requestFocus() }
}

@Composable
private fun Brand() {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Image(painterResource(R.drawable.app_icon), null, Modifier.size(34.dp))
        Text(
            text = stringResource(R.string.app_name),
            color = Paper,
            fontWeight = FontWeight.SemiBold,
            fontSize = 19.sp,
        )
    }
}

@Composable
private fun DetailsScreen(title: DemoTitle, onPlay: () -> Unit, onBack: () -> Unit) {
    val playFocus = remember { FocusRequester() }

    BoxWithConstraints(Modifier.fillMaxSize().background(Ink)) {
        val compact = maxHeight < 500.dp || maxWidth < 820.dp
        val shape = RoundedCornerShape(20.dp)
        Column(
            Modifier.fillMaxSize().padding(horizontal = maxWidth * 0.06f, vertical = maxHeight * 0.065f),
        ) {
            Brand()
            Row(
                Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(if (compact) 20.dp else 34.dp),
            ) {
                Column(
                    Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(if (compact) 10.dp else 16.dp),
                ) {
                    Text(
                        text = stringResource(title.title),
                        color = Paper,
                        fontFamily = FontFamily.Serif,
                        fontSize = if (compact) 36.sp else 50.sp,
                        lineHeight = if (compact) 40.sp else 54.sp,
                    )
                    Text(
                        text = stringResource(R.string.demo_metadata),
                        color = Mint,
                        fontSize = if (compact) 14.sp else 16.sp,
                    )
                    Text(
                        text = stringResource(title.description),
                        color = Muted,
                        fontSize = if (compact) 15.sp else 18.sp,
                        lineHeight = if (compact) 21.sp else 26.sp,
                    )
                    TvButton(stringResource(R.string.play_demo), onPlay, Modifier.focusRequester(playFocus))
                    TvButton(stringResource(R.string.go_back), onBack)
                }
                Image(
                    painter = painterResource(title.cover),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .weight(1.1f)
                        .aspectRatio(1.55f)
                        .clip(shape)
                        .border(1.dp, Muted.copy(alpha = 0.28f), shape),
                )
            }
        }
    }
    LaunchedEffect(Unit) { playFocus.requestFocus() }
}

@Composable
internal fun TvButton(label: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Button(
        onClick = onClick,
        modifier = modifier,
        colors = ButtonDefaults.colors(
            containerColor = Panel,
            contentColor = Paper,
            focusedContainerColor = Mint,
            focusedContentColor = Ink,
        ),
    ) {
        Text(label)
    }
}
