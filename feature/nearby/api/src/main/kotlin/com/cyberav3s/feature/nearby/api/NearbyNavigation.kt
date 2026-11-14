package com.cyberav3s.feature.nearby.api

import androidx.navigation.NavController
import androidx.navigation.NavOptions
import kotlinx.serialization.Serializable

@Serializable data object NearbyRoute

@Serializable data class NearbySendRoute(val sources: List<String>)

@Serializable data object NearbyTransferRoute

fun NavController.navigateToNearbySend(sources: List<String>, navOptions: NavOptions? = null) = navigate(NearbySendRoute(sources), navOptions)

fun NavController.navigateToNearbyTransfer(navOptions: NavOptions? = null) = navigate(NearbyTransferRoute, navOptions)
