package com.cyberav3s.feature.settings.api

import androidx.navigation.NavController
import androidx.navigation.NavOptions
import kotlinx.serialization.Serializable

@Serializable data object SettingsRoute

@Serializable data object AppearanceSettingsRoute
@Serializable data object NotificationSettingsRoute
@Serializable data object StorageAboutSettingsRoute
@Serializable data object LicencesRoute
@Serializable data object CloudAccountsRoute
@Serializable data object DefaultSortSettingsRoute
@Serializable data object TrashSettingsRoute
@Serializable data object StoragePermissionRoute

fun NavController.navigateToSettings(navOptions: NavOptions? = null) = navigate(SettingsRoute, navOptions)
fun NavController.navigateToCloudAccounts(navOptions: NavOptions? = null) = navigate(CloudAccountsRoute, navOptions)
