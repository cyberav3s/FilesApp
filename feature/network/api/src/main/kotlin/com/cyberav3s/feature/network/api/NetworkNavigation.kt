package com.cyberav3s.feature.network.api

import androidx.navigation.NavController
import androidx.navigation.NavOptions
import kotlinx.serialization.Serializable

@Serializable data class ServerEditRoute(val serverId: Long = 0)

@Serializable data class RemoteBrowserRoute(val serverId: Long, val path: String? = null)

fun NavController.navigateToServerEdit(serverId: Long = 0, navOptions: NavOptions? = null) = navigate(ServerEditRoute(serverId), navOptions)

fun NavController.navigateToRemote(serverId: Long, path: String? = null, navOptions: NavOptions? = null) =
    navigate(RemoteBrowserRoute(serverId, path), navOptions)
