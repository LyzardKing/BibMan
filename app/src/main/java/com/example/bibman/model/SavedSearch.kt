package com.example.bibman.model

data class SavedSearch(
    val id: String,
    val name: String,
    val query: String,
    val fields: List<String>
)
