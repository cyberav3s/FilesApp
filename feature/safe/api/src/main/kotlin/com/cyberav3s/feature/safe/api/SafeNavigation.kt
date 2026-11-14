package com.cyberav3s.feature.safe.api

import androidx.navigation.NavController
import androidx.navigation.NavOptions
import kotlinx.serialization.Serializable

@Serializable data class SafeRoute(val importPaths: List<String> = emptyList())

fun NavController.navigateToSafe(importPaths: List<String> = emptyList(), navOptions: NavOptions? = null) =
    navigate(SafeRoute(importPaths), navOptions)
