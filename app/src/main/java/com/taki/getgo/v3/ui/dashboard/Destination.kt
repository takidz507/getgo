package com.taki.getgo.v3.ui.dashboard

/**
 * Beta5: real navigation destinations. Before beta5 the bottom
 * tabs only changed a filter on the SAME dashboard screen — the
 * list showed at the bottom and Taqi rightly said a tab must
 * take him to its own screen. Each tab is now its own
 * destination, reached with a liquid-glass transition (fade +
 * scale + a short directional slide) in DashboardActivity.
 *
 * Home is the download hero (paste field + Download orb + live
 * progress). Library(tab) is the saved library for one section.
 * Settings and Player are full screens of their own, reached
 * without a horizontal slide (they are overlays, not tabs).
 */
sealed interface Destination {
    data object Home : Destination
    data class Library(val tab: LibraryTab) : Destination
    data object Settings : Destination
    data object Player : Destination
}

/** Order along the tab strip, for the slide direction. */
internal fun destinationOrder(d: Destination): Int = when (d) {
    Destination.Home -> 0
    is Destination.Library -> 1 + d.tab.ordinal
    Destination.Settings -> -1
    Destination.Player -> -1
}

/**
 * Beta6: the first tab (house icon, "All") goes HOME — the
 * dashboard (paste field + Download orb + recent downloads).
 * The other tabs go to their own library screen. Before beta6
 * all four tabs went to Library(tab), so tapping "All" showed an
 * empty All list with no way back except the system Back button.
 * The Library(ALL) destination still exists — it is the target
 * of the "download finished" notification deep link.
 */
internal fun destinationForTab(tab: LibraryTab): Destination = when (tab) {
    LibraryTab.ALL -> Destination.Home
    else -> Destination.Library(tab)
}

/**
 * Slide direction for a destination change: +1 forward (to the
 * right along the tabs), -1 backward, 0 no slide (Settings /
 * Player enter with fade + scale only). Pure function, unit
 * tested in Beta5NavigationTest.
 */
internal fun slideDirection(from: Destination, to: Destination): Int {
    val a = destinationOrder(from)
    val b = destinationOrder(to)
    if (a < 0 || b < 0) return 0
    return (b - a).coerceIn(-1, 1)
}
