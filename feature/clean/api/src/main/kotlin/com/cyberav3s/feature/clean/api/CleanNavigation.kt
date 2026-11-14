package com.cyberav3s.feature.clean.api

import androidx.navigation.NavController
import androidx.navigation.NavOptions
import kotlinx.serialization.Serializable

import com.cyberav3s.core.model.CleanKind

@Serializable data object CleanRoute
@Serializable data class CleanReviewRoute(val kind: CleanKind)

fun NavController.navigateToCleanReview(kind: CleanKind, navOptions: NavOptions? = null) = navigate(CleanReviewRoute(kind), navOptions)

fun NavController.navigateToClean(navOptions: NavOptions? = null) = navigate(CleanRoute, navOptions)
