package com.cyberav3s.feature.apk.api

import androidx.navigation.NavController
import androidx.navigation.NavOptions
import kotlinx.serialization.Serializable

@Serializable data object InstalledAppsRoute

@Serializable data class AppDetailsRoute(val packageName: String)

fun NavController.navigateToInstalledApps(navOptions: NavOptions? = null) = navigate(InstalledAppsRoute, navOptions)
fun NavController.navigateToAppDetails(packageName: String, navOptions: NavOptions? = null) = navigate(AppDetailsRoute(packageName), navOptions)
