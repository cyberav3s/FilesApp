package com.cyberav3s.feature.video.api

import androidx.navigation.NavController
import androidx.navigation.NavOptions
import kotlinx.serialization.Serializable

@Serializable data class VideoRoute(val path: String)

fun NavController.navigateToVideo(path: String, navOptions: NavOptions? = null) = navigate(VideoRoute(path), navOptions)
