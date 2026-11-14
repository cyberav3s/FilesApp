package com.cyberav3s.feature.contacts.api

import androidx.navigation.NavController
import androidx.navigation.NavOptions
import kotlinx.serialization.Serializable

@Serializable data class ContactsRoute(val path: String)

@Serializable data class ContactsExportRoute(val folder: String)

fun NavController.navigateToContacts(path: String, navOptions: NavOptions? = null) = navigate(ContactsRoute(path), navOptions)
fun NavController.navigateToContactsExport(folder: String, navOptions: NavOptions? = null) = navigate(ContactsExportRoute(folder), navOptions)
