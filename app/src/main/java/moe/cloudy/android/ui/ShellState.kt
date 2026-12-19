package moe.cloudy.android.ui

import androidx.compose.runtime.compositionLocalOf

/**
 * Opens the navigation sidebar. It is null when the sidebar is always shown
 * (the desktop-width layout), so page headers only add a menu button on
 * phones.
 */
val LocalOpenSidebar = compositionLocalOf<(() -> Unit)?> { null }
