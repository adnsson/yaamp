package adnsson.musicplayer.ui.components.home

import adnsson.musicplayer.ui.screens.settings.HomeSectionType
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

internal class HomeSectionDrafts(
    greeting: Boolean,
    shortcuts: Boolean,
    pinnedFavorites: Boolean,
    suggestions: Boolean,
    topArtists: Boolean,
    topAlbums: Boolean,
    mixes: Boolean
) {
    var greeting by mutableStateOf(greeting)
    var shortcuts by mutableStateOf(shortcuts)
    var pinnedFavorites by mutableStateOf(pinnedFavorites)
    var suggestions by mutableStateOf(suggestions)
    var topArtists by mutableStateOf(topArtists)
    var topAlbums by mutableStateOf(topAlbums)
    var mixes by mutableStateOf(mixes)

    fun reset(
        showGreeting: Boolean,
        showShortcuts: Boolean,
        showPinnedFavorites: Boolean,
        showSuggestions: Boolean,
        showTopArtists: Boolean,
        showTopAlbums: Boolean,
        showMixes: Boolean
    ) {
        greeting = showGreeting
        shortcuts = showShortcuts
        pinnedFavorites = showPinnedFavorites
        suggestions = showSuggestions
        topArtists = showTopArtists
        topAlbums = showTopAlbums
        mixes = showMixes
    }

    fun enabledSections(): Set<HomeSectionType> = buildSet {
        if (greeting) add(HomeSectionType.GREETING)
        if (shortcuts) add(HomeSectionType.SHORTCUTS)
        if (pinnedFavorites) add(HomeSectionType.PINNED_FAVORITES)
        if (suggestions) add(HomeSectionType.SUGGESTIONS)
        if (topArtists) add(HomeSectionType.TOP_ARTISTS)
        if (topAlbums) add(HomeSectionType.TOP_ALBUMS)
        if (mixes) add(HomeSectionType.MIXES)
    }
}
