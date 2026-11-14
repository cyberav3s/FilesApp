package com.cyberav3s.feature.docs.api

import androidx.navigation.NavController
import androidx.navigation.NavOptions
import kotlinx.serialization.Serializable

@Serializable data class DocumentRoute(val path: String, val type: String? = null)

fun NavController.navigateToDocument(path: String, navOptions: NavOptions? = null) = navigate(DocumentRoute(path), navOptions)

fun NavController.navigateToDocument(path: String, type: String?) = navigate(DocumentRoute(path, type))

object DocumentTypes {
    val supported = com.cyberav3s.core.model.FileTypes.viewableDocument + setOf("md", "markdown", "html", "htm")
    private val legacy = setOf("doc", "dot", "xls", "xlsb", "ppt", "pps", "wpd", "wps", "mobi", "azw", "azw3", "djvu", "xps", "oxps", "woff", "woff2", "eot", "mdb", "accdb")
    fun isSupported(ext: String) = ext.lowercase() in supported
    fun isDocumentLike(ext: String) = ext.lowercase().let { it in supported || it in legacy }
}
