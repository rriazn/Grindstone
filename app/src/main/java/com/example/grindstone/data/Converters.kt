package com.example.grindstone.data

import androidx.room.TypeConverter

class Converters {
    /** Names joined by "," in ordinal order */
    @TypeConverter
    fun fromMuscles(muscles: Set<Muscle>): String =
        muscles.sortedBy { it.ordinal }.joinToString(",") { it.name }

    @TypeConverter
    fun toMuscles(text: String): Set<Muscle> =
        if (text.isEmpty()) emptySet() else text.split(",").map { Muscle.valueOf(it) }.toSet()
}
