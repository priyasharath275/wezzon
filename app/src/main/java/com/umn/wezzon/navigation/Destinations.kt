package com.umn.wezzon.navigation

import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Slideshow
import androidx.compose.ui.graphics.vector.ImageVector
import com.umn.wezzon.R

// Sealed hierarchy for all destinations
sealed class Destination(
    val route: String,
    @StringRes val labelRes: Int,
    val icon: ImageVector
) {
    object Home : Destination(
        route = "home",
        labelRes = R.string.menu_home,
        icon = Icons.Filled.Home
    )

    object Gallery : Destination(
        route = "gallery",
        labelRes = R.string.menu_gallery,
        icon = Icons.Filled.Image
    )

    object Slideshow : Destination(
        route = "slideshow",
        labelRes = R.string.menu_slideshow,
        icon = Icons.Filled.Slideshow
    )
}

// Convenience object so you can keep using Destinations.Home, Destinations.all, etc.
object Destinations {
    val Home = Destination.Home
    val Gallery = Destination.Gallery
    val Slideshow = Destination.Slideshow

    val all = listOf(Home, Gallery, Slideshow)
}
