package com.nuviosmartplus.tv

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Border
import androidx.tv.material3.Card
import androidx.tv.material3.CardDefaults
import androidx.tv.material3.Text
import coil.compose.AsyncImage
import kotlinx.coroutines.flow.first

private data class CatalogSelection(val row: String, val title: AddonTitle)
private data class PositionedRow(val addonIndex: Int, val rowIndex: Int, val row: CatalogRow)

@Composable
internal fun NuvioBrowse(
    account: NuvioAccount,
    profile: NuvioProfile,
    onExpired: () -> Unit,
    onProfiles: () -> Unit,
) {
    val catalog = remember { AddonCatalog() }
    var rows by remember { mutableStateOf<List<PositionedRow>>(emptyList()) }
    var manifests by remember { mutableStateOf<Map<Int, AddonManifest>>(emptyMap()) }
    var busy by remember { mutableStateOf(true) }
    var notice by remember { mutableStateOf<String?>(null) }
    var refresh by remember { mutableStateOf(0) }
    var selection by remember { mutableStateOf<CatalogSelection?>(null) }
    var restore by remember { mutableStateOf<CatalogSelection?>(null) }
    val column = rememberLazyListState()
    val profilesFocus = remember { FocusRequester() }

    LaunchedEffect(refresh) {
        busy = true
        notice = null
        rows = emptyList()
        manifests = emptyMap()
        val result = tryAction {
            val addons = account.addons(profile)
            if (addons.isEmpty()) {
                notice = "Este perfil não tem addons ativos."
                return@tryAction
            }
            val loaded = catalog.load(addons, onManifest = { index, manifest ->
                manifests = manifests + (index to manifest)
            }) { addonIndex, rowIndex, row ->
                rows = (rows + PositionedRow(addonIndex, rowIndex, row))
                    .sortedWith(compareBy(PositionedRow::addonIndex, PositionedRow::rowIndex))
            }
            notice = when {
                loaded.failedRequests > 0 && rows.isEmpty() -> "Os addons não retornaram catálogos. Tente novamente."
                loaded.failedRequests > 0 -> "Alguns dos catálogos não responderam."
                rows.isEmpty() -> "Os addons deste perfil não retornaram títulos."
                else -> null
            }
        }
        when (result.exceptionOrNull()) {
            null -> Unit
            is SignInRequired -> onExpired()
            else -> notice = "Não foi possível sincronizar os addons deste perfil."
        }
        busy = false
    }

    val opened = selection
    if (opened != null) {
        val activeAddons = remember(manifests) { manifests.toSortedMap().values.toList() }
        AddonDetails(catalog, activeAddons, opened.title, busy) {
            restore = opened
            selection = null
        }
        return
    }

    BackHandler { onProfiles() }
    LazyColumn(
        modifier = Modifier.fillMaxSize().background(Ink),
        state = column,
        verticalArrangement = Arrangement.spacedBy(16.dp),
        contentPadding = PaddingValues(36.dp),
    ) {
        item(key = "profile") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(profile.name, color = Paper, fontSize = 29.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    TvButton("Trocar perfil", onProfiles, Modifier.focusRequester(profilesFocus))
                    TvButton("Atualizar catálogos", { if (!busy) refresh++ })
                }
                if (busy) Status("Carregando catálogos…")
                notice?.let { Status(it) }
            }
        }
        items(rows, key = { it.row.key }) { positioned ->
            CatalogShelf(
                positioned.row, restore?.takeIf { it.row == positioned.row.key }?.title,
                onRestored = { restore = null },
                onOpen = { title -> selection = CatalogSelection(positioned.row.key, title) },
            )
        }
    }

    LaunchedEffect(Unit) { if (restore == null) profilesFocus.requestFocus() }
    val restoreIndex = rows.indexOfFirst { it.row.key == restore?.row }
    LaunchedEffect(restore, restoreIndex) {
        if (restoreIndex >= 0) {
            if (column.layoutInfo.visibleItemsInfo.none { it.key == restore?.row }) {
                column.scrollToItem(restoreIndex + 1)
            }
        }
    }
}

@Composable
private fun CatalogShelf(
    row: CatalogRow,
    restore: AddonTitle?,
    onRestored: () -> Unit,
    onOpen: (AddonTitle) -> Unit,
) {
    val focus = remember { FocusRequester() }
    val list = rememberLazyListState()
    val restoreIndex = row.titles.indexOfFirst { it.cardKey() == restore?.cardKey() }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(row.label, color = Paper, fontSize = 19.sp)
        LazyRow(state = list, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            items(row.titles, key = { it.cardKey() }) { title ->
                val modifier = if (title.cardKey() == restore?.cardKey()) Modifier.focusRequester(focus) else Modifier
                val shape = RoundedCornerShape(10.dp)
                Card(
                    onClick = { onOpen(title) },
                    modifier = modifier.width(138.dp),
                    colors = CardDefaults.colors(containerColor = Panel, focusedContainerColor = Mint,
                        focusedContentColor = Ink, contentColor = Paper),
                    shape = CardDefaults.shape(shape),
                    border = CardDefaults.border(focusedBorder = Border(BorderStroke(3.dp, Mint), shape = shape)),
                    scale = CardDefaults.scale(focusedScale = 1f),
                ) {
                    if (title.poster != null) {
                        AsyncImage(
                            model = title.poster,
                            contentDescription = null,
                            modifier = Modifier.fillMaxWidth().height(164.dp).clip(shape)
                                .background(Color(0xff293530)),
                            contentScale = ContentScale.Crop,
                        )
                    }
                    Text(
                        title.name,
                        modifier = Modifier.padding(10.dp),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }

    LaunchedEffect(restoreIndex, restore) {
        if (restoreIndex >= 0 && restore != null) {
            val key = restore.cardKey()
            if (list.layoutInfo.visibleItemsInfo.none { it.key == key }) list.scrollToItem(restoreIndex)
            snapshotFlow { list.layoutInfo.visibleItemsInfo.any { it.key == key } }.first { it }
            if (focus.requestFocus(FocusDirection.Enter)) onRestored()
        }
    }
}

private fun AddonTitle.cardKey(): String = "$type\u0000$id"

@Composable
private fun AddonDetails(
    catalog: AddonCatalog,
    addons: List<AddonManifest>,
    title: AddonTitle,
    syncing: Boolean,
    onCatalog: () -> Unit,
) {
    var details by remember { mutableStateOf<TitleDetails?>(null) }
    var episode by remember { mutableStateOf<AddonEpisode?>(null) }
    var lastEpisodeId by remember { mutableStateOf<String?>(null) }
    var source by remember { mutableStateOf<PlaybackSource?>(null) }
    var lastSource by remember { mutableStateOf<String?>(null) }
    var sources by remember { mutableStateOf<SourceResult?>(null) }
    var resolving by remember { mutableStateOf(false) }
    var retry by remember { mutableStateOf(0) }
    val backFocus = remember { FocusRequester() }
    val preferredFocus = remember { FocusRequester() }
    val contentId = episode?.id ?: title.id.takeUnless { title.type == "series" }
    val onBack = {
        when {
            source != null -> source = null
            episode != null -> {
                episode = null
                sources = null
                lastSource = null
            }
            else -> onCatalog()
        }
    }
    BackHandler { onBack() }

    LaunchedEffect(addons, retry) { details = catalog.details(addons, title) }
    LaunchedEffect(episode?.id, addons, retry) {
        if (contentId != null) {
            resolving = true
            sources = catalog.sources(addons, title.type, contentId)
            resolving = false
        }
    }

    val playing = source
    if (playing != null) {
        SmartPlayer(episode?.name ?: title.name, onBack, playing)
        return
    }

    val available = sources?.sources.orEmpty()
    val preferredSource = available.firstOrNull { it.id == lastSource }
    val preferredEpisode = details?.episodes.orEmpty().firstOrNull { it.id == lastEpisodeId }
    TvPage(episode?.let { "${title.name} · ${it.name}" } ?: title.name) {
        (details?.description ?: title.description)?.let { description ->
            Text(description, color = Muted, maxLines = 5, overflow = TextOverflow.Ellipsis)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            TvButton("Voltar", onBack, Modifier.focusRequester(backFocus))
            TvButton("Atualizar fontes", { if (!resolving) retry++ })
        }

        if (contentId == null) {
            if (details == null || syncing) Status("Carregando episódios…")
            details?.episodes.orEmpty().forEach { item ->
                TvButton(item.name, {
                    sources = null
                    lastEpisodeId = item.id
                    episode = item
                }, if (item == preferredEpisode) Modifier.focusRequester(preferredFocus) else Modifier)
            }
            if (details?.episodes?.isEmpty() == true && !syncing) Status("Nenhum addon retornou episódios.")
        } else {
            if (resolving || syncing) Status("Procurando fontes…")
            if (sources != null && !resolving && !syncing && available.isEmpty()) {
                Status(if (sources?.failedAddons == 0) "Nenhuma fonte direta compatível para este título."
                    else "Alguns addons não responderam. Tente atualizar as fontes.")
            }
            available.forEach { item ->
                TvButton(item.label, {
                    lastSource = item.id
                    source = item
                }, if (item == preferredSource) Modifier.focusRequester(preferredFocus) else Modifier)
            }
        }
    }
    LaunchedEffect(playing, contentId, preferredSource?.id, preferredEpisode?.id) {
        if (playing == null) {
            if (preferredSource != null || (contentId == null && preferredEpisode != null)) {
                preferredFocus.requestFocus()
            } else {
                backFocus.requestFocus()
            }
        }
    }
}
