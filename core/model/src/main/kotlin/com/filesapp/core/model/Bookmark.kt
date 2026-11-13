package com.filesapp.core.model

data class Bookmark(val id: Long, val docPath: String, val locator: String, val label: String, val createdAtMillis: Long)
