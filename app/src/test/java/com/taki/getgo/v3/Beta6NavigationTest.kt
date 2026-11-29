package com.taki.getgo.v3

import com.taki.getgo.v3.ui.dashboard.Destination
import com.taki.getgo.v3.ui.dashboard.LibraryTab
import com.taki.getgo.v3.ui.dashboard.destinationForTab
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Beta6: the first tab ("All", house icon) goes HOME — the
 * dashboard (paste field + Download orb + recent downloads) —
 * not to the All library list. Before beta6 all four tabs went
 * to Library(tab), so tapping "All" showed an empty All list
 * with no way back except the system Back button. Pure-function
 * pin: destinationForTab.
 */
class Beta6NavigationTest {

    @Test
    fun allTab_goesHome() {
        assertEquals(Destination.Home, destinationForTab(LibraryTab.ALL))
    }

    @Test
    fun videosTab_goesToLibraryVideos() {
        assertEquals(
            Destination.Library(LibraryTab.VIDEOS),
            destinationForTab(LibraryTab.VIDEOS)
        )
    }

    @Test
    fun audioTab_goesToLibraryAudio() {
        assertEquals(
            Destination.Library(LibraryTab.AUDIO),
            destinationForTab(LibraryTab.AUDIO)
        )
    }

    @Test
    fun playlistsTab_goesToLibraryPlaylists() {
        assertEquals(
            Destination.Library(LibraryTab.PLAYLISTS),
            destinationForTab(LibraryTab.PLAYLISTS)
        )
    }
}
