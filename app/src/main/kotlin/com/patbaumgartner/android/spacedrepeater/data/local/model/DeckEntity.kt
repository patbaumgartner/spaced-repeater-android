package com.patbaumgartner.android.spacedrepeater.data.local.model

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "decks",
    indices = [Index(value = ["lastStudiedAt"])],
)
data class DeckEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val name: String,
    val description: String = "",
    val createdAt: Long,
    /**
     * @deprecated Vestigial — never written by the importer.
     * Home uses the JOIN count from [DeckWithCounts] instead.
     * Candidate for removal in a future Room migration.
     */
    val cardCount: Int = 0,
    val lastStudiedAt: Long? = null,
)
