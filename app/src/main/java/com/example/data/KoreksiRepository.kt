package com.example.data

import kotlinx.coroutines.flow.Flow

class KoreksiRepository(private val db: AppDatabase) {
    private val examDao = db.examDao()
    private val keyDao = db.answerKeyDao()
    private val resultDao = db.studentResultDao()

    val allExams: Flow<List<ExamEntity>> = examDao.observeAllExams()

    fun observeKeys(examId: Long): Flow<List<AnswerKeyItemEntity>> =
        keyDao.observeKeysForExam(examId)

    fun observeResults(examId: Long): Flow<List<StudentResultEntity>> =
        resultDao.observeResultsForExam(examId)

    suspend fun saveExam(exam: ExamEntity): Long {
        val now = System.currentTimeMillis()
        return if (exam.id == 0L) {
            examDao.insertExam(exam.copy(createdAt = now, updatedAt = now))
        } else {
            examDao.updateExam(exam.copy(updatedAt = now))
            exam.id
        }
    }

    suspend fun deleteExam(examId: Long) = examDao.deleteExamById(examId)

    suspend fun saveAnswerKeyItem(item: AnswerKeyItemEntity): Long =
        keyDao.insertKey(item)

    suspend fun updateAnswerKeyItem(item: AnswerKeyItemEntity) =
        keyDao.updateKey(item)

    suspend fun deleteAnswerKeyItem(item: AnswerKeyItemEntity) =
        keyDao.deleteKey(item)

    suspend fun replaceAnswerKeys(examId: Long, items: List<AnswerKeyItemEntity>) {
        keyDao.deleteKeysForExam(examId)
        val stamped = items.sortedBy { it.number }.map { it.copy(id = 0L, examId = examId) }
        keyDao.insertKeys(stamped)
    }

    suspend fun saveStudentResult(result: GradingResult): Long =
        resultDao.insertResult(result.toEntity())

    suspend fun deleteStudentResult(resultId: Long) =
        resultDao.deleteResultById(resultId)

    suspend fun loadSampleExam(): Long {
        val now = System.currentTimeMillis()
        val examId = examDao.insertExam(
            ExamEntity(
                title = "UH Matematika Kelas 8A",
                subject = "Matematika",
                kkm = 75,
                createdAt = now,
                updatedAt = now
            )
        )
        val sampleKeys = listOf(
            AnswerKeyItemEntity(
                examId = examId,
                number = 1,
                type = QuestionType.PG.code,
                keyOrRubric = "A",
                weight = 10.0,
                topic = "Pola Bilangan"
            ),
            AnswerKeyItemEntity(
                examId = examId,
                number = 2,
                type = QuestionType.PG.code,
                keyOrRubric = "C",
                weight = 10.0,
                topic = "Pola Bilangan"
            ),
            AnswerKeyItemEntity(
                examId = examId,
                number = 3,
                type = QuestionType.PG.code,
                keyOrRubric = "B",
                weight = 10.0,
                topic = "Teorema Pythagoras"
            ),
            AnswerKeyItemEntity(
                examId = examId,
                number = 4,
                type = QuestionType.PG.code,
                keyOrRubric = "D",
                weight = 10.0,
                topic = "Teorema Pythagoras"
            ),
            AnswerKeyItemEntity(
                examId = examId,
                number = 5,
                type = QuestionType.PG.code,
                keyOrRubric = "A",
                weight = 10.0,
                topic = "Persamaan Linear"
            ),
            AnswerKeyItemEntity(
                examId = examId,
                number = 6,
                type = QuestionType.PG.code,
                keyOrRubric = "B",
                weight = 10.0,
                topic = "Persamaan Linear"
            ),
            AnswerKeyItemEntity(
                examId = examId,
                number = 7,
                type = QuestionType.ESAI.code,
                keyOrRubric = "Hitung sisi miring c = akar(6^2 + 8^2) = akar(36 + 64) = 10 cm. Beri skor 10 jika rumus dan hasil benar, 15 jika lengkap satuan.",
                weight = 20.0,
                topic = "Teorema Pythagoras"
            ),
            AnswerKeyItemEntity(
                examId = examId,
                number = 8,
                type = QuestionType.ESAI.code,
                keyOrRubric = "Selesaikan 2x + 5 = 17 => 2x = 12 => x = 6. Beri skor parsial 10 jika langkah benar namun ada salah hitung kecil.",
                weight = 20.0,
                topic = "Persamaan Linear"
            )
        )
        keyDao.insertKeys(sampleKeys)
        return examId
    }
}
