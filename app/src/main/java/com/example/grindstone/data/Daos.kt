package com.example.grindstone.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface ExerciseDao {
    @Query("SELECT * FROM exercises ORDER BY position")
    fun observeAll(): Flow<List<Exercise>>

    @Insert
    suspend fun insert(exercise: Exercise)

    @Update
    suspend fun update(exercise: Exercise)

    /** Cascades to the exercise's sets */
    @Query("DELETE FROM exercises WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("SELECT COALESCE(MAX(position), -1) + 1 FROM exercises")
    suspend fun nextPosition(): Int

    /** Inserts after the last exercise, reading the position in the same transaction */
    @Transaction
    suspend fun insertAtEnd(exercise: Exercise) = insert(exercise.copy(position = nextPosition()))
}

@Dao
interface WorkoutSetDao {
    /** Newest first; id breaks ties */
    @Query("SELECT * FROM workout_sets ORDER BY createdAt DESC, id DESC")
    fun observeAll(): Flow<List<WorkoutSet>>

    @Insert
    suspend fun insert(set: WorkoutSet)

    @Query("DELETE FROM workout_sets WHERE id = :id")
    suspend fun deleteById(id: String)
}
