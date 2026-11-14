package com.cyberav3s.feature.scanner.api

import androidx.navigation.NavController
import androidx.navigation.NavOptions
import kotlinx.serialization.Serializable

@Serializable data class ScannerRoute(val folder: String? = null)

const val SCAN_PICKED_FOLDER_KEY = "picked_folder"

fun NavController.navigateToScanner(folder: String? = null, navOptions: NavOptions? = null) = navigate(ScannerRoute(folder), navOptions)
