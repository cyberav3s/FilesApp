package com.cyberav3s.feature.trash.api

import androidx.navigation.NavController
import androidx.navigation.NavOptions
import kotlinx.serialization.Serializable

@Serializable data object TrashRoute

fun NavController.navigateToTrash(navOptions: NavOptions? = null) = navigate(TrashRoute, navOptions)
