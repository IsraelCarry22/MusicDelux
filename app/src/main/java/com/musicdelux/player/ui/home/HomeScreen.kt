package com.musicdelux.player.ui.home

import com.musicdelux.player.ui.theme.Md
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.musicdelux.player.ui.LocalContainer
import com.musicdelux.player.ui.Routes
import com.musicdelux.player.ui.components.LocalActions
import com.musicdelux.player.ui.components.SongFilter
import com.musicdelux.player.ui.theme.Palette
import kotlinx.coroutines.launch

private val TABS = listOf("Para ti", "Canciones", "Listas", "Carpetas", "Álbumes", "Artistas", "Géneros")

@Composable
fun HomeScreen() {
    val actions = LocalActions.current
    val scanning by LocalContainer.current.repository.isScanning.collectAsStateWithLifecycle()
    val pager = rememberPagerState { TABS.size }
    val scope = rememberCoroutineScope()
    val chipsState = rememberLazyListState()
    // Filtros por pestaña (se conservan al cambiar de pestaña).
    val filters = remember { mutableStateMapOf<Int, SongFilter>() }

    LaunchedEffect(pager.currentPage) {
        chipsState.animateScrollToItem((pager.currentPage - 1).coerceAtLeast(0))
    }

    androidx.compose.foundation.layout.Column(Modifier.fillMaxSize().statusBarsPadding()) {
        Row(
            Modifier.fillMaxWidth().height(60.dp).padding(start = 20.dp, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                buildAnnotatedString {
                    withStyle(SpanStyle(color = Palette.Accent)) { append("MUSIC") }
                    withStyle(SpanStyle(color = Palette.TextPrimary)) { append(" DELUX") }
                },
                fontSize = 24.sp, fontWeight = FontWeight.Black, letterSpacing = 1.sp,
                modifier = Modifier.weight(1f),
            )
            IconButton(onClick = { actions.navigate(Routes.SEARCH) }) { Icon(Md.Search, "Buscar") }
            val update by LocalContainer.current.updater.state.collectAsStateWithLifecycle()
            val coverNotice by LocalContainer.current.covers.state.collectAsStateWithLifecycle()
            IconButton(onClick = { actions.navigate(Routes.SETTINGS) }) {
                Box {
                    Icon(Md.Settings, "Ajustes")
                    // Punto de aviso cuando hay una versión nueva o portadas por mejorar
                    if (update is com.musicdelux.player.data.Updater.State.Available ||
                        coverNotice is com.musicdelux.player.data.CoverFixer.State.Notice) Box(
                        Modifier.align(Alignment.TopEnd).size(9.dp).clip(androidx.compose.foundation.shape.CircleShape).background(Palette.Accent)
                    )
                }
            }
        }

        LazyRow(
            state = chipsState,
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.padding(vertical = 6.dp),
        ) {
            itemsIndexed(TABS) { i, label ->
                val selected = pager.currentPage == i
                Box(
                    Modifier
                        .clip(RoundedCornerShape(50))
                        .background(if (selected) Palette.TextPrimary else Palette.SurfaceHigh)
                        .clickable { scope.launch { pager.animateScrollToPage(i) } }
                        .padding(horizontal = 20.dp, vertical = 10.dp)
                ) {
                    Text(
                        label, fontSize = 16.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        color = if (selected) Palette.Background else Palette.TextPrimary,
                    )
                }
            }
        }
        if (scanning) LinearProgressIndicator(Modifier.fillMaxWidth(), color = Palette.Accent, trackColor = Color.Transparent)
        else Spacer(Modifier.height(4.dp))

        HorizontalPager(state = pager, modifier = Modifier.weight(1f), beyondViewportPageCount = 1) { page ->
            val filter = filters[page] ?: SongFilter()
            val onFilter: (SongFilter) -> Unit = { filters[page] = it }
            when (page) {
                0 -> ForYouPage()
                1 -> SongsPage(filter, onFilter)
                2 -> PlaylistsPage()
                3 -> FoldersPage(filter, onFilter)
                4 -> AlbumsPage(filter, onFilter)
                5 -> ArtistsPage(filter, onFilter)
                else -> GenresPage(filter, onFilter)
            }
        }
    }
}

