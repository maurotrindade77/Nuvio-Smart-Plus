package com.nuviosmartplus.tv

import android.graphics.Color as AndroidColor
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.PlayerView
import androidx.tv.material3.Text
import kotlinx.coroutines.delay
import java.io.IOException

private const val DemoUri = "asset:///paisagens.mp4"

@androidx.annotation.OptIn(UnstableApi::class)
@Composable
internal fun SmartPlayer(title: String, onBack: () -> Unit, source: PlaybackSource? = null) {
    val context = LocalContext.current
    val playFocus = remember { FocusRequester() }

    var resumePosition by rememberSaveable { mutableLongStateOf(0L) }
    var resumePlaying by rememberSaveable { mutableStateOf(true) }
    var player by remember { mutableStateOf<ExoPlayer?>(null) }
    var wantsPlay by remember { mutableStateOf(true) }
    var playbackState by remember { mutableStateOf(Player.STATE_IDLE) }
    var failed by remember { mutableStateOf(false) }
    var subtitleTracks by remember {
        mutableStateOf<List<Pair<TrackSelectionOverride, String>>>(emptyList())
    }
    var selectedSubtitle by remember { mutableStateOf(-1) }
    var position by remember { mutableLongStateOf(0L) }
    var duration by remember { mutableLongStateOf(0L) }

    LifecycleStartEffect(source?.id) {
        val dataSource = if (source == null) {
            DefaultDataSource.Factory(context)
        } else {
            val http = DefaultHttpDataSource.Factory().setAllowCrossProtocolRedirects(false)
            source.userAgent?.let(http::setUserAgent)
            ResolvingDataSource.Factory(http) { request ->
                // The playlist can reference segments, keys, and subtitle files by their own URLs.
                if (httpsUri(request.uri.toString()) == null) throw IOException("HTTPS necessário")
                request
            }
        }
        val instance = ExoPlayer.Builder(context)
            .setMediaSourceFactory(DefaultMediaSourceFactory(context).setDataSourceFactory(dataSource))
            .setAudioAttributes(AudioAttributes.DEFAULT, true)
            .setSeekBackIncrementMs(10_000L)
            .setSeekForwardIncrementMs(10_000L)
            .build()
        val listener = object : Player.Listener {
            override fun onEvents(player: Player, events: Player.Events) {
                wantsPlay = player.playWhenReady
                playbackState = player.playbackState
                failed = player.playerError != null
                position = player.currentPosition
                duration = player.duration.coerceAtLeast(0L)
                if (events.contains(Player.EVENT_TRACKS_CHANGED)) {
                    subtitleTracks = player.currentTracks.groups.filter { it.type == C.TRACK_TYPE_TEXT }
                        .flatMap { group ->
                            (0 until group.length).filter(group::isTrackSupported).map { index ->
                                val format = group.getTrackFormat(index)
                                val title = format.label ?: format.language ?: "Faixa ${index + 1}"
                                TrackSelectionOverride(group.mediaTrackGroup, index) to title
                            }
                        }
                }
            }
        }

        selectedSubtitle = -1
        instance.trackSelectionParameters = instance.trackSelectionParameters.buildUpon()
            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
            .build()
        instance.addListener(listener)
        val media = MediaItem.Builder().setUri(source?.url ?: DemoUri)
        if (source == null) media.setMimeType(MimeTypes.VIDEO_MP4)
        if (source?.hls == true) media.setMimeType(MimeTypes.APPLICATION_M3U8)
        media.setSubtitleConfigurations(source?.subtitles.orEmpty().distinctBy(PlaybackSubtitle::url).map { track ->
            val uri = Uri.parse(track.url)
            val mime = if (uri.path.orEmpty().endsWith(".srt", ignoreCase = true)) {
                MimeTypes.APPLICATION_SUBRIP
            } else {
                MimeTypes.TEXT_VTT
            }
            MediaItem.SubtitleConfiguration.Builder(uri).setMimeType(mime).setLanguage(track.language).build()
        })
        instance.setMediaItem(media.build(), resumePosition)
        instance.playWhenReady = resumePlaying
        instance.prepare()
        player = instance

        onStopOrDispose {
            resumePosition = instance.currentPosition
            resumePlaying = instance.playWhenReady
            instance.removeListener(listener)
            player = null
            instance.release()
        }
    }

    LaunchedEffect(player) {
        val instance = player ?: return@LaunchedEffect
        while (true) {
            delay(500)
            position = instance.currentPosition
            duration = instance.duration.coerceAtLeast(0L)
        }
    }

    val activePlayer = player
    val ended = playbackState == Player.STATE_ENDED
    val showPause = wantsPlay && playbackState != Player.STATE_IDLE && !ended
    val control = when {
        failed -> R.string.retry
        ended -> R.string.replay
        showPause -> R.string.pause
        else -> R.string.play
    }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        AndroidView(
            factory = { viewContext ->
                PlayerView(viewContext).apply {
                    useController = false
                    isFocusable = false
                    descendantFocusability = android.view.ViewGroup.FOCUS_BLOCK_DESCENDANTS
                    setShutterBackgroundColor(AndroidColor.BLACK)
                }
            },
            modifier = Modifier.fillMaxSize(),
            onRelease = { it.player = null },
            update = {
                it.player = activePlayer
                it.keepScreenOn = activePlayer != null
            },
        )
        Text(
            text = title,
            color = Color.White,
            fontSize = 20.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.align(Alignment.TopStart).padding(horizontal = 36.dp, vertical = 24.dp)
                .background(Color.Black.copy(alpha = 0.72f), RoundedCornerShape(10.dp))
                .padding(horizontal = 12.dp, vertical = 7.dp),
        )

        val status = when {
            failed -> R.string.video_error
            playbackState == Player.STATE_IDLE || playbackState == Player.STATE_BUFFERING -> R.string.loading_video
            else -> null
        }
        status?.let {
            Text(
                text = stringResource(it),
                color = Color.White,
                modifier = Modifier.align(Alignment.Center)
                    .background(Color.Black.copy(alpha = 0.85f), RoundedCornerShape(10.dp))
                    .padding(16.dp),
            )
        }

        Column(
            modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black)))
                .padding(horizontal = 36.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            val progress = if (duration > 0L) (position.toFloat() / duration).coerceIn(0f, 1f) else 0f
            Box(
                Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(50))
                    .background(Color.White.copy(alpha = 0.3f))
                    .semantics { progressBarRangeInfo = ProgressBarRangeInfo(progress, 0f..1f) },
            ) {
                Box(Modifier.fillMaxWidth(progress).height(4.dp).background(Color(0xFFD1F997)))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                TvButton(stringResource(R.string.skip_back), { activePlayer?.seekBack() })
                TvButton(
                    label = stringResource(control),
                    modifier = Modifier.focusRequester(playFocus),
                    onClick = {
                        activePlayer?.let {
                            when {
                                failed -> {
                                    it.prepare()
                                    it.play()
                                }
                                ended -> {
                                    it.seekToDefaultPosition()
                                    it.play()
                                }
                                showPause -> it.pause()
                                else -> it.play()
                            }
                        }
                    },
                )
                TvButton(stringResource(R.string.skip_forward), { activePlayer?.seekForward() })
                if (subtitleTracks.isNotEmpty()) {
                    val name = subtitleTracks.getOrNull(selectedSubtitle)?.second ?: "Off"
                    TvButton("Legendas · $name", {
                        selectedSubtitle = if (selectedSubtitle + 1 < subtitleTracks.size) selectedSubtitle + 1 else -1
                        activePlayer?.let {
                            val selection = it.trackSelectionParameters.buildUpon()
                                .clearOverridesOfType(C.TRACK_TYPE_TEXT)
                                .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, selectedSubtitle == -1)
                            subtitleTracks.getOrNull(selectedSubtitle)?.let { track ->
                                selection.setOverrideForType(track.first)
                            }
                            it.trackSelectionParameters = selection.build()
                        }
                    })
                }
                TvButton(stringResource(R.string.go_back), onBack)
            }
        }
    }
    LaunchedEffect(Unit) { playFocus.requestFocus() }
}
