package com.nuvio.tv.ui.screens.home

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import com.nuvio.tv.LocalContentFocusRequester
import com.nuvio.tv.domain.model.MetaPreview

/**
 * "Titan" home layout: a 2019-style streaming home.
 *
 *  - Backdrop art on the right, fading into black on the left and bottom.
 *  - Title, meta line and synopsis of the focused item at the top-left.
 *  - Rows of portrait posters at the bottom; the focused poster gets a white border.
 *
 * This first version renders the Continue Watching row and the catalog rows.
 * It reuses the app's own navigation callbacks, so playback, addons and sync keep working.
 */

private val TitanGreen = Color(0xFF46D369)
private val TitanRed = Color(0xFF3B82FF)
private val TitanBlue = Color(0xFF3B82FF)
private val TitanViolet = Color(0xFF6D5CFF)

private data class TitanCard(
    val key: String,
    val id: String,
    val type: String,
    val addonBaseUrl: String,
    val name: String,
    val poster: String?,
    val backdrop: String?,
    val logo: String?,
    val description: String?,
    val year: String?,
    val rating: Float?,
    val ageRating: String?,
    val genres: List<String>,
    val extra: String?,
    val progress: Float?,
    val watched: Boolean = false
)

private data class TitanRow(
    val key: String,
    val title: String,
    val cards: List<TitanCard>
)

private fun MetaPreview.toTitanCard(rowKey: String, index: Int, addonBaseUrl: String, showImdb: Boolean): TitanCard {
    val seasons = seasonCount
    val extraText = when {
        seasons != null && seasons > 0 -> if (seasons == 1) "1 Temporada" else "$seasons Temporadas"
        !runtime.isNullOrBlank() -> runtime
        else -> null
    }
    return TitanCard(
        key = "$rowKey|$index|$id",
        id = id,
        type = apiType,
        addonBaseUrl = addonBaseUrl,
        name = name,
        poster = poster,
        backdrop = backdropUrl,
        logo = logo,
        description = description,
        year = releaseInfo,
        rating = imdbRating.takeIf { showImdb },
        ageRating = ageRating,
        genres = genres,
        extra = extraText,
        progress = null
    )
}

private fun buildTitanRows(uiState: HomeUiState): List<TitanRow> {
    val rows = ArrayList<TitanRow>()

    if (uiState.continueWatchingEnabled) {
        val cwCards = uiState.continueWatchingItems.mapNotNull { item ->
            when (item) {
                is ContinueWatchingItem.InProgress -> {
                    val p = item.progress
                    TitanCard(
                        key = "cw|${p.contentId}|${p.videoId}",
                        id = p.contentId,
                        type = p.contentType,
                        addonBaseUrl = "",
                        name = p.name,
                        poster = item.originalPoster ?: p.poster,
                        backdrop = p.backdrop ?: p.poster,
                        logo = p.logo,
                        description = item.episodeDescription,
                        year = item.releaseInfo,
                        rating = item.episodeImdbRating.takeIf { uiState.homeImdbRatingsVisibility.showRatings },
                        ageRating = null,
                        genres = item.genres,
                        extra = if (p.season != null && p.episode != null) "T${p.season}:E${p.episode}" else null,
                        progress = p.progressPercentage.coerceIn(0f, 1f)
                    )
                }
                is ContinueWatchingItem.NextUp -> {
                    val n = item.info
                    TitanCard(
                        key = "next|${n.contentId}|${n.videoId}",
                        id = n.contentId,
                        type = n.contentType,
                        addonBaseUrl = "",
                        name = n.name,
                        poster = item.originalPoster ?: n.poster,
                        backdrop = n.backdrop ?: n.thumbnail,
                        logo = n.logo,
                        description = n.episodeDescription,
                        year = n.releaseInfo,
                        rating = n.imdbRating.takeIf { uiState.homeImdbRatingsVisibility.showRatings },
                        ageRating = null,
                        genres = n.genres,
                        extra = "T${n.season}:E${n.episode}",
                        progress = null
                    )
                }
            }
        }
        if (cwCards.isNotEmpty()) {
            rows.add(TitanRow(key = "cw", title = "Continuar assistindo", cards = cwCards))
        }
    }

    val catalogSource = if (uiState.homeRows.isNotEmpty()) {
        uiState.homeRows.filterIsInstance<HomeRow.Catalog>().map { it.row }
    } else {
        uiState.catalogRows
    }
    val allCatalogCards = catalogSource.flatMap { row ->
        val rowKey = "${row.addonId}|${row.apiType}|${row.catalogId}"
        row.items.mapIndexed { i, item ->
            item.toTitanCard(
                rowKey = rowKey,
                index = i,
                addonBaseUrl = row.addonBaseUrl,
                showImdb = uiState.homeImdbRatingsVisibility.showRatings
            ).copy(watched = when {
                item.apiType.equals("movie", ignoreCase = true) -> item.id in uiState.watchedMovieIds
                item.apiType.equals("series", ignoreCase = true) || item.apiType.equals("tv", ignoreCase = true) || item.apiType.equals("anime", ignoreCase = true) -> item.id in uiState.watchedSeriesIds
                else -> false
            })
        }
    }
    val watchedCards = allCatalogCards
        .filter { it.watched }
        .distinctBy { "${it.type}|${it.id}" }
    if (watchedCards.isNotEmpty()) {
        rows.add(TitanRow(key = "watched_account", title = "Assistidos da conta", cards = watchedCards))
    }

    catalogSource.forEach { row ->
        if (row.items.isEmpty()) return@forEach
        val rowKey = "${row.addonId}|${row.apiType}|${row.catalogId}"
        rows.add(
            TitanRow(
                key = rowKey,
                title = row.catalogName,
                cards = row.items.mapIndexed { i, item ->
                    item.toTitanCard(
                        rowKey = rowKey,
                        index = i,
                        addonBaseUrl = row.addonBaseUrl,
                        showImdb = uiState.homeImdbRatingsVisibility.showRatings
                    ).copy(watched = when {
                item.apiType.equals("movie", ignoreCase = true) -> item.id in uiState.watchedMovieIds
                item.apiType.equals("series", ignoreCase = true) || item.apiType.equals("tv", ignoreCase = true) || item.apiType.equals("anime", ignoreCase = true) -> item.id in uiState.watchedSeriesIds
                else -> false
            })
                }
            )
        )
    }
    return rows
}

@OptIn(ExperimentalTvMaterial3Api::class, ExperimentalComposeUiApi::class)
@Composable
fun TitanHomeContent(
    uiState: HomeUiState,
    onNavigateToDetail: (String, String, String) -> Unit,
    modifier: Modifier = Modifier,
    onNavigateToSearch: () -> Unit = {},
    onNavigateToScout: () -> Unit = {},
    onNavigateToLibrary: () -> Unit = {},
    onNavigateToAddons: () -> Unit = {},
    onNavigateToProfiles: () -> Unit = {}
) {
    val rows = remember(uiState.homeRows, uiState.catalogRows, uiState.continueWatchingItems, uiState.continueWatchingEnabled, uiState.movieWatchedStatus, uiState.watchedMovieIds, uiState.watchedSeriesIds, uiState.homeImdbRatingsVisibility) {
        buildTitanRows(uiState)
    }
    val genres = remember(rows) {
        rows.flatMap { row -> row.cards.flatMap { it.genres } }
            .filter(String::isNotBlank)
            .distinct()
            .sorted()
    }
    var selectedGenre by remember { mutableStateOf("Todos") }
    val visibleRows = remember(rows, selectedGenre) {
        if (selectedGenre == "Todos") rows else rows.mapNotNull { row ->
            row.copy(cards = row.cards.filter { selectedGenre in it.genres })
                .takeIf { it.cards.isNotEmpty() }
        }
    }
    var focusedCard by remember { mutableStateOf<TitanCard?>(null) }
    val shown = focusedCard ?: rows.firstOrNull()?.cards?.firstOrNull()
    val listState = rememberLazyListState()
    val contentFocusRequester = LocalContentFocusRequester.current

    Box(
        modifier = modifier.fillMaxSize().background(
            Brush.radialGradient(
                colors = listOf(Color(0xFF101C3A), Color(0xFF080D1B), Color(0xFF05070F)),
                radius = 1500f
            )
        )
    ) {
        // ---- Backdrop (right side) ----
        if (shown?.backdrop != null) {
            AsyncImage(
                model = shown.backdrop,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                alignment = Alignment.TopEnd,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .fillMaxWidth(0.72f)
                    .fillMaxHeight(0.72f)
            )
        }
        // fade: left -> right
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.horizontalGradient(
                        0.0f to Color.Black,
                        0.30f to Color.Black.copy(alpha = 0.85f),
                        0.62f to Color.Transparent
                    )
                )
        )
        // fade: top -> bottom (blends the art into the rows area)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0.0f to Color.Transparent,
                        0.45f to Color.Transparent,
                        0.70f to Color.Black
                    )
                )
        )

        Column(modifier = Modifier.fillMaxSize()) {
            TitanNavigationBar(
                onSearch = onNavigateToSearch,
                onScout = onNavigateToScout,
                onLibrary = onNavigateToLibrary,
                onAddons = onNavigateToAddons,
                onProfiles = onNavigateToProfiles
            )
            // ---- Info block ----
            TitanInfo(
                card = shown,
                onOpenDetails = { card ->
                    onNavigateToDetail(card.id, card.type, card.addonBaseUrl)
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(0.42f)
                    .padding(start = 56.dp, top = 28.dp, end = 56.dp)
            )

            // ---- Rows ----
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(0.58f)
                    .focusRequester(contentFocusRequester)
                    .focusRestorer(),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                item(key = "titan_genres") {
                    TitanGenreBar(
                        genres = genres,
                        selected = selectedGenre,
                        onSelect = { selectedGenre = it }
                    )
                }
                itemsIndexed(visibleRows, key = { _, row -> row.key }) { _, row ->
                    TitanRowView(
                        row = row,
                        onFocused = { focusedCard = it },
                        onClick = { card -> onNavigateToDetail(card.id, card.type, card.addonBaseUrl) }
                    )
                }
            }
        }
    }
}


@Composable
private fun TitanNavigationBar(
    onSearch: () -> Unit,
    onScout: () -> Unit,
    onLibrary: () -> Unit,
    onAddons: () -> Unit,
    onProfiles: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color(0xCC05070F))
            .padding(horizontal = 48.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        Text(
            text = "LDL FLIX",
            color = Color(0xFF55C7FF),
            fontSize = 23.sp,
            fontWeight = FontWeight.Black,
            letterSpacing = 3.sp
        )
        Spacer(modifier = Modifier.width(18.dp))
        TitanNavAction("Início", enabled = false) {}
        TitanNavAction("Scout") { onScout() }
        TitanNavAction("Minha Lista") { onLibrary() }
        Spacer(modifier = Modifier.weight(1f))
        TitanNavAction("Buscar") { onSearch() }
        TitanNavAction("Addons") { onAddons() }
        TitanNavAction("Perfil") { onProfiles() }
    }
}

@Composable
private fun TitanNavAction(label: String, enabled: Boolean = true, onClick: () -> Unit) {
    Text(
        text = label,
        color = if (enabled) Color(0xFFDCE7FF) else Color.White,
        fontSize = 14.sp,
        fontWeight = if (enabled) FontWeight.Medium else FontWeight.Bold,
        modifier = Modifier
            .background(
                if (enabled) Color(0x223B82FF) else Color(0x446D5CFF),
                RoundedCornerShape(22.dp)
            )
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 9.dp)
    )
}

@Composable
private fun TitanInfo(card: TitanCard?, onOpenDetails: (TitanCard) -> Unit, modifier: Modifier = Modifier) {
    Column(modifier = modifier, verticalArrangement = Arrangement.Top) {
        if (card == null) return@Column

        if (!card.logo.isNullOrBlank()) {
            AsyncImage(
                model = card.logo,
                contentDescription = card.name,
                contentScale = ContentScale.Fit,
                alignment = Alignment.CenterStart,
                modifier = Modifier
                    .width(280.dp)
                    .height(74.dp)
            )
        } else {
            Text(
                text = card.name,
                color = Color.White,
                fontSize = 34.sp,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth(0.55f)
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (card.rating != null) {
                Text(
                    text = "★ " + String.format("%.1f", card.rating),
                    color = TitanGreen,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            if (!card.year.isNullOrBlank()) {
                Text(text = card.year, color = Color(0xFFE5E5E5), fontSize = 13.sp)
            }
            if (!card.ageRating.isNullOrBlank()) {
                Box(
                    modifier = Modifier
                        .background(Color(0xFF4D4D4D), RoundedCornerShape(2.dp))
                        .padding(horizontal = 6.dp, vertical = 1.dp)
                ) {
                    Text(text = card.ageRating, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }
            if (!card.extra.isNullOrBlank()) {
                Text(text = card.extra, color = Color(0xFFE5E5E5), fontSize = 13.sp)
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        if (card.genres.isNotEmpty()) {
            Text(
                text = card.genres.take(3).joinToString("  •  "),
                color = Color(0xFFB8B8B8),
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(bottom = 5.dp)
            )
        }

        if (!card.description.isNullOrBlank()) {
            Text(
                text = card.description,
                color = Color(0xFFF2F2F2),
                fontSize = 14.sp,
                lineHeight = 19.sp,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth(0.42f)
            )
        }

        Spacer(modifier = Modifier.height(14.dp))
        Box(
            modifier = Modifier
                .background(Color.White, RoundedCornerShape(4.dp))
                .clickable { onOpenDetails(card) }
                .padding(horizontal = 20.dp, vertical = 10.dp)
        ) {
            Text(
                text = "Ver detalhes",
                color = Color.Black,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}


@Composable
private fun TitanGenreBar(
    genres: List<String>,
    selected: String,
    onSelect: (String) -> Unit
) {
    LazyRow(
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 48.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item(key = "all_genres") {
            TitanGenreChip("Tudo", selected == "Todos") { onSelect("Todos") }
        }
        itemsIndexed(genres, key = { _, genre -> genre }) { _, genre ->
            TitanGenreChip(genre, selected == genre) { onSelect(genre) }
        }
    }
}

@Composable
private fun TitanGenreChip(label: String, selected: Boolean, onClick: () -> Unit) {
    Text(
        text = label,
        color = Color.White,
        fontSize = 13.sp,
        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
        modifier = Modifier
            .background(
                if (selected) Brush.horizontalGradient(listOf(TitanBlue, TitanViolet)) else Brush.horizontalGradient(
                    listOf(Color(0x332E3B5D), Color(0x332E3B5D))
                ),
                RoundedCornerShape(22.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 9.dp)
    )
}

@Composable
private fun TitanRowView(
    row: TitanRow,
    onFocused: (TitanCard) -> Unit,
    onClick: (TitanCard) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = row.title,
            color = Color(0xFFE5E5E5),
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(start = 56.dp, bottom = 6.dp)
        )
        LazyRow(
            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 56.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            itemsIndexed(row.cards, key = { _, card -> card.key }) { _, card ->
                TitanPoster(card = card, onFocused = onFocused, onClick = onClick)
            }
        }
    }
}

@Composable
private fun TitanPoster(
    card: TitanCard,
    onFocused: (TitanCard) -> Unit,
    onClick: (TitanCard) -> Unit
) {
    var hasFocus by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(2.dp)

    Box(
        modifier = Modifier
            .width(128.dp)
            .height(190.dp)
            .onFocusChanged {
                hasFocus = it.isFocused
                if (it.isFocused) onFocused(card)
            }
            .border(
                width = if (hasFocus) 3.dp else 0.dp,
                color = if (hasFocus) Color.White else Color.Transparent,
                shape = shape
            )
            .padding(if (hasFocus) 3.dp else 0.dp)
            .background(Color(0xFF2A2A2A), shape)
            .clickable { onClick(card) }
    ) {
        AsyncImage(
            model = card.poster ?: card.backdrop,
            contentDescription = card.name,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
        if (card.watched) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(5.dp)
                    .background(Color(0xDD46D369), RoundedCornerShape(20.dp))
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            ) {
                Text(text = "✓", color = Color.Black, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }
        }
        if (card.progress != null) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .height(4.dp)
                    .background(Color(0x55FFFFFF))
            )
            Box(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth(card.progress)
                    .height(4.dp)
                    .background(TitanRed)
            )
        }
    }
}
