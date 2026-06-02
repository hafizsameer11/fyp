package com.fyp.teacher.data.remote

fun fileUrl(storageKey: String): String {
    val key = storageKey.trim().removePrefix("/")
    return "${NetworkModule.apiBase()}/files/$key"
}
