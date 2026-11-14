package com.cyberav3s.feature.browser.api

import androidx.navigation.NavController
import androidx.navigation.NavOptions
import kotlinx.serialization.Serializable

import com.cyberav3s.core.model.BrowserSource
import com.cyberav3s.core.model.FileCategory

@Serializable data class BrowserRoute(val source: BrowserSource, val arg: String? = null)

fun NavController.navigateToFolder(path: String, navOptions: NavOptions? = null) =
    navigate(BrowserRoute(BrowserSource.Directory, path), navOptions)

fun NavController.navigateToCategory(category: FileCategory, navOptions: NavOptions? = null) =
    navigate(BrowserRoute(BrowserSource.Category, category.name), navOptions)

fun NavController.navigateToRecents(navOptions: NavOptions? = null) =
    navigate(BrowserRoute(BrowserSource.Recents), navOptions)

fun NavController.navigateToStarred(navOptions: NavOptions? = null) =
    navigate(BrowserRoute(BrowserSource.Starred), navOptions)

enum class PickerKind { Copy, Move, ChooseFolder }

@Serializable data class PickerRoute(val kind: PickerKind, val sources: List<String>)

fun NavController.navigateToPicker(kind: PickerKind, sources: List<String>, navOptions: NavOptions? = null) =
    navigate(PickerRoute(kind, sources), navOptions)
