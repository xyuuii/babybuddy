package com.yueming.baby.data

/** Capture exactly what the user is confirming, including the media associated with each ID. */
internal class PhotoRemoval private constructor(
    private val babyId: String,
    val targets: List<PhotoEntry>
) {
    private val byId = targets.associateBy { it.id }

    // Reject the whole request on an ambiguous or changed target. Unrelated edits are harmless.
    fun remaining(activeBabyId: String, all: List<PhotoEntry>): List<PhotoEntry>? {
        if (activeBabyId != babyId) return null
        val current = all.filter { it.id in byId }
        if (current.size != targets.size || current.associateBy { it.id } != byId) return null
        return all.filterNot { it.id in byId }
    }

    companion object {
        fun capture(babyId: String, visible: List<PhotoEntry>, ids: Set<String>): PhotoRemoval? {
            if (babyId.isBlank() || ids.isEmpty() || ids.any { it.isBlank() }) return null
            val entries = visible.filter { it.id in ids }
            if (entries.size != ids.size || entries.map { it.id }.toSet() != ids) return null
            if (entries.any { it.babyId != babyId }) return null
            return PhotoRemoval(babyId, entries)
        }
    }
}
