package com.cyberav3s.feature.music.api

import androidx.navigation.NavController
import androidx.navigation.NavOptions
import kotlinx.serialization.Serializable

@Serializable data object NowPlayingRoute

fun NavController.navigateToNowPlaying(navOptions: NavOptions? = null) = navigate(NowPlayingRoute, navOptions)
