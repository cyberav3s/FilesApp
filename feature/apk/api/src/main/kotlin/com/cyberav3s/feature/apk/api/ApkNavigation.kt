package com.cyberav3s.feature.apk.api

import androidx.navigation.NavController
import androidx.navigation.NavOptions
import kotlinx.serialization.Serializable

@Serializable data class ApkRoute(val path: String)

fun NavController.navigateToApk(path: String, navOptions: NavOptions? = null) = navigate(ApkRoute(path), navOptions)
