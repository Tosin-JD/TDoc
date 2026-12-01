package com.tosin.docprocessor.ui.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MailOutline
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Warning
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector

/** Curated name → glyph table for built-in icons (WF-I21); core icon set only. */
internal fun iconGlyph(name: String): ImageVector? =
    when (name.trim().lowercase()) {
        "star" -> Icons.Default.Star
        "favorite", "heart" -> Icons.Default.Favorite
        "check", "checkmark", "done" -> Icons.Default.Check
        "close", "cancel", "clear" -> Icons.Default.Close
        "warning", "alert" -> Icons.Default.Warning
        "info" -> Icons.Default.Info
        "search" -> Icons.Default.Search
        "settings", "gear" -> Icons.Default.Settings
        "home" -> Icons.Default.Home
        "person", "user" -> Icons.Default.Person
        "phone", "call" -> Icons.Default.Phone
        "email", "mail" -> Icons.Default.MailOutline
        "lock" -> Icons.Default.Lock
        "calendar" -> Icons.Default.DateRange
        "add", "plus" -> Icons.Default.Add
        "delete", "trash" -> Icons.Default.Delete
        "edit", "pencil", "create" -> Icons.Default.Edit
        "share" -> Icons.Default.Share
        "send" -> Icons.Default.Send
        "list" -> Icons.Default.List
        "menu" -> Icons.Default.Menu
        "notifications", "bell" -> Icons.Default.Notifications
        "location", "place", "map" -> Icons.Default.Place
        "build", "tool", "wrench" -> Icons.Default.Build
        "shopping", "cart" -> Icons.Default.ShoppingCart
        else -> null
    }

/** Parses authored hex/rgb colours, returning null for missing/invalid values. */
internal fun parseColor(value: String?): Color? {
    val raw = value?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    val normalized = if (raw.startsWith("#") || raw.startsWith("rgb", ignoreCase = true)) raw else "#$raw"
    return runCatching { Color(android.graphics.Color.parseColor(normalized)) }.getOrNull()
}
