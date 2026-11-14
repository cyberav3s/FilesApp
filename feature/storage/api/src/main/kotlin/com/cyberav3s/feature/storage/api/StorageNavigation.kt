package com.cyberav3s.feature.storage.api

import androidx.navigation.NavController
import androidx.navigation.NavOptions
import kotlinx.serialization.Serializable

@Serializable data object StorageRoute
@Serializable data object OtherStorageRoute

fun NavController.navigateToStorage(navOptions: NavOptions? = null) = navigate(StorageRoute, navOptions)
fun NavController.navigateToOtherStorage(navOptions: NavOptions? = null) = navigate(OtherStorageRoute, navOptions)
