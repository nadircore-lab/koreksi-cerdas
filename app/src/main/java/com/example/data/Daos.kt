package com.example.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface ExamDao {
    @Query("SELECT * FROM exams ORDER BY updatedAt DESC")
    fun observeAllExams(): Flow<List<ExamEntity>>

    @Query("SELECT * FROM exams ORDER BY updatedAt DESC")
    suspend fun getAllExamsOnce(): List<ExamEntity>

    @Query("SELECT * FROM exams WHERE id = :id LIMIT 1")
    suspend fun getExamById(id: Long): ExamEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertExam(exam: ExamEntity): Long

    @Update
    suspend fun updateExam(exam: ExamEntity)

    @Query("DELETE FROM exams WHERE id = :id")
    suspend fun deleteExamById(id: Long)
}

@Dao
interface AnswerKeyDao {
    @Query("SELECT * FROM answer_key_items WHERE examId = :examId ORDER BY number ASC")
    fun observeKeysForExam(examId: Long): Flow<List<AnswerKeyItemEntity>>

    @Query("SELECT * FROM answer_key_items WHERE examId = :examId ORDER BY number ASC")
    suspend fun getKeysForExam(examId: Long): List<AnswerKeyItemEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertKey(item: AnswerKeyItemEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertKeys(items: List<AnswerKeyItemEntity>)

    @Update
    suspend fun updateKey(item: AnswerKeyItemEntity)

    @Delete
    suspend fun deleteKey(item: AnswerKeyItemEntity)

    @Query("DELETE FROM answer_key_items WHERE examId = :examId")
    suspend fun deleteKeysForExam(examId: Long)
}

@Dao
interface StudentResultDao {
    @Query("SELECT * FROM student_results WHERE examId = :examId ORDER BY gradedAt DESC")
    fun observeResultsForExam(examId: Long): Flow<List<StudentResultEntity>>

    @Query("SELECT * FROM student_results WHERE examId = :examId ORDER BY gradedAt DESC")
    suspend fun getResultsForExamOnce(examId: Long): List<StudentResultEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertResult(result: StudentResultEntity): Long

    @Query("DELETE FROM student_results WHERE id = :id")
    suspend fun deleteResultById(id: Long)
}
