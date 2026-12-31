@file:Suppress("DEPRECATION")
@file:OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
package androidx.activity

/** The swipe from the left edge is an iPhone's Back, and Compose reports it the way Android does. */
typealias BackEventCompat = androidx.compose.ui.backhandler.BackEventCompat
