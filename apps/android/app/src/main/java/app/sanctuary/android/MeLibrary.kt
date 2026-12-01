package app.sanctuary.android

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.sanctuary.android.data.CommitmentStatus
import app.sanctuary.android.data.FavoriteItemType
import app.sanctuary.android.ui.sanctuaryStrings
import app.sanctuary.android.ui.theme.*
import coil3.compose.SubcomposeAsyncImage

internal data class MeLibraryEntry(
    val id: String,
    val type: FavoriteItemType,
    val title: String,
    val imageUrl: String?,
    val destination: String
)

internal fun NovenaProgressUiState.libraryEntries(): List<MeLibraryEntry> =
    favorites.sortedByDescending { it.createdAt }.map { favorite ->
        val id = favorite.itemId
        val fallback = id.replace("_", " ").replace("-", " ").replaceFirstChar { it.uppercase() }
        when (favorite.itemType) {
            FavoriteItemType.Novena -> MeLibraryEntry(id, favorite.itemType, novenaTitles[id] ?: fallback, novenaImages[id], id)
            FavoriteItemType.Saint -> MeLibraryEntry(id, favorite.itemType, saintNames[id] ?: fallback, saintImages[id], saintSlugs[id] ?: id)
            FavoriteItemType.Prayer -> MeLibraryEntry(id, favorite.itemType, prayerTitles[id] ?: fallback, prayerImages[id], prayerSlugs[id] ?: id)
        }
    }

internal fun completedLibraryDays(days: List<Int>, total: Int): Int =
    days.filter { it in 1..total.coerceAtLeast(1) }.distinct().size

@Composable
internal fun MeLibrary(
    progress: NovenaProgressUiState,
    onOpenNovena: (String) -> Unit,
    onOpenSaint: (String) -> Unit,
    onOpenPrayer: (String) -> Unit
) {
    val l10n = sanctuaryStrings()
    val active = progress.commitments.filter { it.status == CommitmentStatus.Active }.sortedByDescending { it.updatedAt }
    Column(verticalArrangement = Arrangement.spacedBy(24.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(vertical = 8.dp)) {
            LibraryHeading(l10n.t("me.inProgress"), active.size)
            if (active.isEmpty()) Text(l10n.t("me.noInProgress"), color = SanctuaryMuted, fontSize = 15.sp)
            active.forEach { commitment ->
                val total = (progress.novenaDurations[commitment.novenaId] ?: 9).coerceAtLeast(1)
                val completed = completedLibraryDays(commitment.completedDays, total)
                val title = progress.novenaTitles[commitment.novenaId]
                    ?: commitment.novenaId.replace("_", " ").replace("-", " ").replaceFirstChar { it.uppercase() }
                Surface(
                    onClick = { onOpenNovena(commitment.novenaId) },
                    color = SanctuaryCard, shape = RoundedCornerShape(20.dp),
                    border = BorderStroke(1.dp, SanctuaryCardBorder), modifier = Modifier.fillMaxWidth()
                ) {
                    Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        LibraryArtwork(progress.novenaImages[commitment.novenaId], FavoriteItemType.Novena,
                            Modifier.width(64.dp).height(82.dp))
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                            Text(title, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Color.White)
                            Text("${l10n.t("calendar.dayNumberPrefix")} ${commitment.currentDay.coerceIn(1, total)} / $total",
                                color = SanctuaryMuted, fontSize = 14.sp)
                            LinearProgressIndicator(progress = { completed.toFloat() / total },
                                modifier = Modifier.fillMaxWidth().semantics {
                                    contentDescription = l10n.t("me.completedDays")
                                    stateDescription = "$completed / $total"
                                }, color = SanctuaryTabActive, trackColor = SanctuaryCardSoft, drawStopIndicator = {})
                        }
                        Icon(Icons.Filled.ChevronRight, contentDescription = null, tint = SanctuaryTabActive)
                    }
                }
            }
        }
        MeFavoritesLibrary(progress.libraryEntries()) { entry ->
            when (entry.type) {
                FavoriteItemType.Novena -> onOpenNovena(entry.destination)
                FavoriteItemType.Saint -> onOpenSaint(entry.destination)
                FavoriteItemType.Prayer -> onOpenPrayer(entry.destination)
            }
        }
    }
}

@Composable
internal fun MeFavoritesLibrary(entries: List<MeLibraryEntry>, onOpen: (MeLibraryEntry) -> Unit) {
    val l10n = sanctuaryStrings()
    var filterName by rememberSaveable { mutableStateOf<String?>(null) }
    var showAll by rememberSaveable { mutableStateOf(false) }
    val filter = FavoriteItemType.entries.firstOrNull { it.name == filterName }
    val filtered = entries.filter { filter == null || it.type == filter }
    val needsList = LocalDensity.current.fontScale >= 1.4f
    val asList = showAll || needsList
    val shelfState = rememberLazyListState()
    LaunchedEffect(filterName, asList) { shelfState.scrollToItem(0) }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(vertical = 8.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) { LibraryHeading(l10n.t("me.library"), entries.size) }
            if (entries.isNotEmpty() && !needsList) TextButton(onClick = { showAll = !showAll }) {
                Text(l10n.t(if (showAll) "me.showShelf" else "me.seeAll"), color = SanctuaryTabActive)
            }
        }
        if (entries.isEmpty()) {
            Text(l10n.t("me.libraryEmpty"), fontSize = 15.sp, color = SanctuaryMuted)
        } else {
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                (listOf(null, FavoriteItemType.Novena, FavoriteItemType.Saint, FavoriteItemType.Prayer)).forEach { type ->
                    val selected = type == filter
                    val label = if (type == null) l10n.t("me.all") else libraryCategory(type)
                    val count = entries.count { type == null || it.type == type }
                    Surface(
                        onClick = { filterName = type?.name }, shape = RoundedCornerShape(50),
                        color = if (selected) SanctuaryTabActive else SanctuaryCardSoft,
                        modifier = Modifier.semantics { this.selected = selected }.testTag("library-filter-${type?.name ?: "All"}")
                    ) {
                        Text("$label · $count", color = if (selected) SanctuaryGradientTop else Color.White,
                            fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp))
                    }
                }
            }
            when {
                filtered.isEmpty() -> Text(l10n.t("me.libraryCategoryEmpty"), color = SanctuaryMuted, fontSize = 15.sp)
                asList -> Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.testTag("library-list")) {
                    filtered.forEach { entry -> LibraryFavorite(entry, true) { onOpen(entry) } }
                }
                else -> LazyRow(state = shelfState, horizontalArrangement = Arrangement.spacedBy(14.dp),
                    contentPadding = PaddingValues(bottom = 4.dp), modifier = Modifier.testTag("library-shelf")) {
                    items(filtered, key = { "${it.type}:${it.id}" }) { entry ->
                        Box(Modifier.width(164.dp)) { LibraryFavorite(entry, false) { onOpen(entry) } }
                    }
                }
            }
        }
    }
}

@Composable
private fun LibraryHeading(title: String, count: Int) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.semantics(mergeDescendants = true) {}) {
        Text(title, fontSize = 24.sp, fontWeight = FontWeight.Bold, color = Color.White, modifier = Modifier.weight(1f, fill = false))
        Text("$count", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = SanctuaryMuted)
    }
}

@Composable
private fun libraryCategory(type: FavoriteItemType): String = sanctuaryStrings().t(when (type) {
    FavoriteItemType.Novena -> "tab.novenas"
    FavoriteItemType.Saint -> "tab.saints"
    FavoriteItemType.Prayer -> "home.prayers"
})

@Composable
private fun LibraryFavorite(entry: MeLibraryEntry, asRow: Boolean, onClick: () -> Unit) {
    if (asRow) {
        Surface(onClick = onClick, color = SanctuaryCard, border = BorderStroke(1.dp, SanctuaryCardBorder),
            shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth()) {
            Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                LibraryArtwork(entry.imageUrl, entry.type, Modifier.width(56.dp).height(70.dp))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(entry.title, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, color = Color.White)
                    Text(libraryCategory(entry.type), fontSize = 13.sp, color = SanctuaryMuted)
                }
                Icon(Icons.Filled.ChevronRight, contentDescription = null, tint = SanctuaryTabActive)
            }
        }
    } else {
        Column(Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick),
            verticalArrangement = Arrangement.spacedBy(8.dp)) {
            LibraryArtwork(entry.imageUrl, entry.type, Modifier.fillMaxWidth().height(120.dp))
            Text(entry.title, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Color.White,
                maxLines = 3, overflow = TextOverflow.Ellipsis)
            Text(libraryCategory(entry.type), fontSize = 13.sp, color = SanctuaryMuted)
        }
    }
}

@Composable
private fun LibraryArtwork(imageUrl: String?, type: FavoriteItemType, modifier: Modifier) {
    val model = imageUrl?.takeIf { it.isNotBlank() }?.let {
        if (it.startsWith("http://") || it.startsWith("https://")) it
        else "${BuildConfig.API_BASE_URL.trimEnd('/')}/$it"
    }
    val fallback: @Composable () -> Unit = {
        Box(Modifier.fillMaxSize().background(Brush.linearGradient(listOf(SanctuaryCardSoft, SanctuaryGradientTop))),
            contentAlignment = Alignment.Center) {
            Icon(when (type) {
                FavoriteItemType.Novena -> Icons.Filled.MenuBook
                FavoriteItemType.Saint -> Icons.Filled.Person
                FavoriteItemType.Prayer -> Icons.Filled.Favorite
            }, contentDescription = null, tint = SanctuaryTabActive, modifier = Modifier.size(26.dp))
        }
    }
    SubcomposeAsyncImage(model = model, contentDescription = null, contentScale = ContentScale.Crop,
        loading = { fallback() }, error = { fallback() }, modifier = modifier.clip(RoundedCornerShape(14.dp)))
}
