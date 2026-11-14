package com.cyberav3s.feature.cloud.api

import androidx.navigation.NavController
import androidx.navigation.NavOptions
import kotlinx.serialization.Serializable

@Serializable data class DriveRoute(val folderId: String? = null, val title: String? = null)

fun NavController.navigateToDrive(folderId: String? = null, title: String? = null, navOptions: NavOptions? = null) =
    navigate(DriveRoute(folderId, title), navOptions)
