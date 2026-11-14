package com.cyberav3s.feature.svg.api

import androidx.navigation.NavController
import androidx.navigation.NavOptions
import kotlinx.serialization.Serializable

@Serializable data class SvgRoute(val path: String)

fun NavController.navigateToSvg(path: String, navOptions: NavOptions? = null) = navigate(SvgRoute(path), navOptions)
