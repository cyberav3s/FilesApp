package com.cyberav3s.feature.image.api

import androidx.navigation.NavController
import androidx.navigation.NavOptions
import kotlinx.serialization.Serializable

@Serializable data class ImageViewerRoute(val path: String, val allImages: Boolean = false)
@Serializable data class ImageEditRoute(val path: String)

fun NavController.navigateToImage(path: String, allImages: Boolean = false, navOptions: NavOptions? = null) = navigate(ImageViewerRoute(path, allImages), navOptions)
fun NavController.navigateToImageEdit(path: String, navOptions: NavOptions? = null) = navigate(ImageEditRoute(path), navOptions)
