package com.cyberav3s.feature.code.api

import androidx.navigation.NavController
import androidx.navigation.NavOptions
import kotlinx.serialization.Serializable

@Serializable data class CodeRoute(val path: String)

fun NavController.navigateToCode(path: String, navOptions: NavOptions? = null) = navigate(CodeRoute(path), navOptions)
