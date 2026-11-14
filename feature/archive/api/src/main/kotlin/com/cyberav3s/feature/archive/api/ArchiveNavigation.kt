package com.cyberav3s.feature.archive.api

import androidx.navigation.NavController
import androidx.navigation.NavOptions
import kotlinx.serialization.Serializable

@Serializable data class ArchiveRoute(val path: String)

fun NavController.navigateToArchive(path: String, navOptions: NavOptions? = null) = navigate(ArchiveRoute(path), navOptions)

@Serializable data object ArchiveFormatsRoute

fun NavController.navigateToArchiveFormats(navOptions: NavOptions? = null) = navigate(ArchiveFormatsRoute, navOptions)

const val PICKED_FOLDER_KEY = "picked_folder"
