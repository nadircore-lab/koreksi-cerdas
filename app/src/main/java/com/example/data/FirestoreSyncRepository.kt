package com.example.data

import android.content.Context
import android.util.Log
import androidx.annotation.Keep
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await
import org.json.JSONArray
import org.json.JSONObject

enum class OperationType(val value: String) {
    CREATE("create"),
    UPDATE("update"),
    DELETE("delete"),
    LIST("list"),
    GET("get"),
    WRITE("write"),
}

fun handleFirestoreError(
    exception: Throwable,
    operationType: OperationType,
    path: String?
): String {
    val causes = generateSequence(exception) { it.cause }
    val rootError = causes.firstOrNull { it is FirebaseFirestoreException }
        ?: causes.firstOrNull { it !is CancellationException }
        ?: exception

    val currentUser = try {
        FirebaseAuth.getInstance().currentUser
    } catch (_: Exception) {
        null
    }
    val providerInfoList = currentUser?.providerData?.map { provider ->
        JSONObject().apply {
            put("providerId", provider.providerId)
            put("email", provider.email)
        }
    } ?: emptyList()

    val authInfoJson = JSONObject().apply {
        put("userId", currentUser?.uid)
        put("email", currentUser?.email)
        put("emailVerified", currentUser?.isEmailVerified)
        put("tenantId", currentUser?.tenantId)
        put("providerInfo", JSONArray(providerInfoList))
    }

    val errorInfoJson = JSONObject().apply {
        put("error", rootError.message ?: rootError.toString())
        put("operationType", operationType.value)
        put("path", path)
        put("authInfo", authInfoJson)
    }

    val jsonString = errorInfoJson.toString()
    Log.e("FirestoreError", "Firestore Error: $jsonString")
    return jsonString
}

@Keep
@IgnoreExtraProperties
data class CloudUserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val email: String = "",
    val displayName: String = "",
    val photoUrl: String? = null,
    val teacherName: String? = null,
    val schoolName: String? = null,
    val defaultKkm: Long = 75L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CloudExam(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val subject: String = "",
    val kkm: Long = 75L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

data class SyncSummary(
    val syncedExams: Int,
    val syncedKeys: Int,
    val syncedResults: Int,
    val syncedAtMs: Long = System.currentTimeMillis()
)

class FirestoreSyncRepository(
    private val db: FirebaseFirestore?,
    private val auth: FirebaseAuth? = null
) {

    constructor(context: Context) : this(
        db = try {
            val appCtx = context.applicationContext
            if (FirebaseApp.getApps(appCtx).isNotEmpty() || FirebaseApp.initializeApp(appCtx) != null) {
                FirebaseFirestore.getInstance(appCtx.getString(R.string.firestore_database_id))
            } else {
                null
            }
        } catch (e: Exception) {
            Log.w("FirestoreSync", "Firestore tidak tersedia pada build ini: ${e.message}")
            null
        },
        auth = try {
            val appCtx = context.applicationContext
            if (FirebaseApp.getApps(appCtx).isNotEmpty()) Firebase.auth else null
        } catch (_: Exception) {
            null
        }
    )

    val isAvailable: Boolean get() = db != null && auth != null

    private fun requireDb(): FirebaseFirestore =
        db ?: throw IllegalStateException("Firebase belum dikonfigurasi pada build APK ini.")

    private fun requireUserId(): String =
        auth?.currentUser?.uid?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("Silakan masuk dengan akun Google terlebih dahulu.")

    private fun userDocRef(uid: String) = requireDb().collection("users").document(uid)
    private fun examsCol(uid: String) = userDocRef(uid).collection("exams")
    private fun keysCol(uid: String, examDocId: String) = examsCol(uid).document(examDocId).collection("keys")
    private fun resultsCol(uid: String, examDocId: String) = examsCol(uid).document(examDocId).collection("results")

    suspend fun syncUserProfile(
        user: FirebaseUser,
        teacherName: String,
        schoolName: String,
        defaultKkm: Int
    ): Result<Unit> {
        val uid = user.uid
        val path = "users/$uid"
        return try {
            require(uid.isNotBlank()) { "UID tidak valid." }
            val email = user.email?.trim().orEmpty().ifBlank { "user@google.com" }.take(160)
            val displayName = user.displayName?.trim().orEmpty()
                .ifBlank { email.substringBefore('@') }
                .ifBlank { "Guru" }
                .take(120)
            val photoUrl = user.photoUrl?.toString()?.takeIf { it.isNotBlank() }?.take(500)
            val cleanTeacher = teacherName.trim().takeIf { it.isNotBlank() }?.take(120)
            val cleanSchool = schoolName.trim().takeIf { it.isNotBlank() }?.take(160)
            val cleanKkm = defaultKkm.coerceIn(0, 100)

            val docRef = userDocRef(uid)
            val snapshot = docRef.get().await()
            if (!snapshot.exists()) {
                val payload = mapOf<String, Any?>(
                    "userId" to uid,
                    "email" to email,
                    "displayName" to displayName,
                    "photoUrl" to photoUrl,
                    "teacherName" to cleanTeacher,
                    "schoolName" to cleanSchool,
                    "defaultKkm" to cleanKkm,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                docRef.set(payload).await()
            } else {
                val updates = mapOf<String, Any?>(
                    "email" to email,
                    "displayName" to displayName,
                    "photoUrl" to photoUrl,
                    "teacherName" to cleanTeacher,
                    "schoolName" to cleanSchool,
                    "defaultKkm" to cleanKkm,
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                docRef.update(updates).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun fetchUserProfile(): Result<CloudUserProfile?> {
        var path = "users/unauthenticated"
        return try {
            val uid = requireUserId()
            path = "users/$uid"
            val snapshot = userDocRef(uid).get().await()
            val profile = if (snapshot.exists()) {
                snapshot.toObject(CloudUserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            } else null
            Result.success(profile)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, path)
            Result.failure(e)
        }
    }

    suspend fun pushExam(exam: ExamEntity): Result<Unit> {
        var path = "users/unauthenticated/exams"
        return try {
            val uid = requireUserId()
            val docId = "exam_${exam.id}"
            path = "users/$uid/exams/$docId"
            val docRef = examsCol(uid).document(docId)
            val snap = docRef.get().await()
            val title = exam.title.trim().ifBlank { "Ujian" }.take(120)
            val subject = exam.subject.trim().ifBlank { "Umum" }.take(80)
            val kkm = exam.kkm.coerceIn(0, 100)
            if (!snap.exists()) {
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "title" to title,
                        "subject" to subject,
                        "kkm" to kkm,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.update(
                    mapOf(
                        "title" to title,
                        "subject" to subject,
                        "kkm" to kkm,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteCloudExam(examLocalId: Long): Result<Unit> {
        var path = "users/unauthenticated/exams"
        return try {
            val uid = requireUserId()
            val docId = "exam_$examLocalId"
            path = "users/$uid/exams/$docId"
            // Delete child keys & results first so no orphan subcollection documents remain
            val keys = keysCol(uid, docId).get().await()
            keys.documents.forEach { it.reference.delete().await() }
            val results = resultsCol(uid, docId).get().await()
            results.documents.forEach { it.reference.delete().await() }
            examsCol(uid).document(docId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun pushAnswerKey(item: AnswerKeyItemEntity): Result<Unit> {
        var path = "users/unauthenticated/exams/keys"
        return try {
            val uid = requireUserId()
            val examDocId = "exam_${item.examId}"
            val keyDocId = "key_${item.id}"
            path = "users/$uid/exams/$examDocId/keys/$keyDocId"
            val docRef = keysCol(uid, examDocId).document(keyDocId)
            val snap = docRef.get().await()
            val typeStr = if (item.type.equals("ESAI", ignoreCase = true)) "ESAI" else "PG"
            val num = item.number.coerceIn(1, 500)
            val keyStr = item.keyOrRubric.trim().ifBlank { "-" }.take(2000)
            val weight = item.weight.coerceIn(0.1, 1000.0)
            val topic = item.topic.trim().take(200)
            if (!snap.exists()) {
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "examId" to examDocId,
                        "number" to num,
                        "type" to typeStr,
                        "keyOrRubric" to keyStr,
                        "weight" to weight,
                        "topic" to topic,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.update(
                    mapOf(
                        "number" to num,
                        "type" to typeStr,
                        "keyOrRubric" to keyStr,
                        "weight" to weight,
                        "topic" to topic,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteCloudKey(examLocalId: Long, keyLocalId: Long): Result<Unit> {
        var path = "users/unauthenticated/exams/keys"
        return try {
            val uid = requireUserId()
            val examDocId = "exam_$examLocalId"
            val keyDocId = "key_$keyLocalId"
            path = "users/$uid/exams/$examDocId/keys/$keyDocId"
            keysCol(uid, examDocId).document(keyDocId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun pushStudentResult(result: GradingResult): Result<Unit> {
        var path = "users/unauthenticated/exams/results"
        return try {
            val uid = requireUserId()
            val examDocId = "exam_${result.examId}"
            val resDocId = "res_${result.id}"
            path = "users/$uid/exams/$examDocId/results/$resDocId"
            val docRef = resultsCol(uid, examDocId).document(resDocId)
            val snap = docRef.get().await()
            val mastery = if (result.isTuntas) "Tuntas" else "Perlu Bimbingan"
            val detailsList = result.detailJawaban.take(200).map { d ->
                mapOf(
                    "no" to d.no,
                    "jawabanSiswa" to d.jawabanSiswa.take(500),
                    "status" to d.status.label,
                    "skorDidapat" to d.skorDidapat,
                    "perluReviewGuru" to d.perluReviewGuru,
                    "catatan" to d.catatan.take(500)
                )
            }
            val cleanName = result.namaSiswa.trim().ifBlank { "Siswa" }.take(120)
            val cleanAbsen = result.nomorAbsen.trim().ifBlank { "-" }.take(20)
            val cleanScore = result.nilaiAkhir.coerceIn(0.0, 100.0)
            val cleanNarrative = result.narasiRapor.trim().take(2000)
            val cleanWa = result.pesanWaOrtu.trim().take(3000)
            val cleanReview = result.reviewCount.coerceIn(0, 500)
            val gradedMs = result.gradedAt.coerceAtLeast(0L)

            if (!snap.exists()) {
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "examId" to examDocId,
                        "studentName" to cleanName,
                        "attendanceNumber" to cleanAbsen,
                        "finalScore" to cleanScore,
                        "masteryStatus" to mastery,
                        "details" to detailsList,
                        "reportNarrative" to cleanNarrative,
                        "parentWaMessage" to cleanWa,
                        "needsReviewCount" to cleanReview,
                        "gradedAtMs" to gradedMs,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.update(
                    mapOf(
                        "studentName" to cleanName,
                        "attendanceNumber" to cleanAbsen,
                        "finalScore" to cleanScore,
                        "masteryStatus" to mastery,
                        "details" to detailsList,
                        "reportNarrative" to cleanNarrative,
                        "parentWaMessage" to cleanWa,
                        "needsReviewCount" to cleanReview,
                        "gradedAtMs" to gradedMs,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteCloudResult(examLocalId: Long, resultLocalId: Long): Result<Unit> {
        var path = "users/unauthenticated/exams/results"
        return try {
            val uid = requireUserId()
            val examDocId = "exam_$examLocalId"
            val resDocId = "res_$resultLocalId"
            path = "users/$uid/exams/$examDocId/results/$resDocId"
            resultsCol(uid, examDocId).document(resDocId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    /**
     * Full two-way sync for the currently signed-in Google user:
     * 1. Push all local Room exams/keys/results to Firestore under users/{uid}/...
     * 2. Pull any remote exams/keys/results missing locally back into Room.
     */
    suspend fun syncWithRoom(
        user: FirebaseUser,
        dbRoom: AppDatabase,
        teacherName: String,
        schoolName: String,
        defaultKkm: Int
    ): Result<SyncSummary> {
        val uid = user.uid
        var currentPath = "users/$uid"
        return try {
            syncUserProfile(user, teacherName, schoolName, defaultKkm).getOrThrow()

            val examDao = dbRoom.examDao()
            val keyDao = dbRoom.answerKeyDao()
            val resultDao = dbRoom.studentResultDao()

            // 1. Push local records to Firestore
            val localExams = examDao.getAllExamsOnce()
            var pushedExams = 0
            var pushedKeys = 0
            var pushedResults = 0

            for (exam in localExams) {
                pushExam(exam).getOrThrow()
                pushedExams++
                val keys = keyDao.getKeysForExam(exam.id)
                for (key in keys) {
                    pushAnswerKey(key).getOrThrow()
                    pushedKeys++
                }
                val results = resultDao.getResultsForExamOnce(exam.id)
                for (res in results) {
                    pushStudentResult(res.toGradingResult()).getOrThrow()
                    pushedResults++
                }
            }

            // 2. Pull remote exams missing locally into Room
            currentPath = "users/$uid/exams"
            val remoteExamsSnap = examsCol(uid).get().await()
            val localExamIds = localExams.map { "exam_${it.id}" }.toSet()

            for (examDoc in remoteExamsSnap.documents) {
                if (examDoc.id !in localExamIds) {
                    val data = examDoc.data ?: continue
                    val title = (data["title"] as? String).orEmpty().ifBlank { "Ujian Cloud" }
                    val subject = (data["subject"] as? String).orEmpty().ifBlank { "Umum" }
                    val kkm = (data["kkm"] as? Number)?.toInt() ?: 75
                    val remoteNumericId = examDoc.id.removePrefix("exam_").toLongOrNull() ?: 0L
                    val newLocalExamId = examDao.insertExam(
                        ExamEntity(id = remoteNumericId, title = title, subject = subject, kkm = kkm)
                    )
                    pushedExams++

                    val remoteKeysSnap = keysCol(uid, examDoc.id).get().await()
                    val importedKeys = remoteKeysSnap.documents.mapNotNull { kDoc ->
                        val kd = kDoc.data ?: return@mapNotNull null
                        val remoteKeyId = kDoc.id.removePrefix("key_").toLongOrNull() ?: 0L
                        AnswerKeyItemEntity(
                            id = remoteKeyId,
                            examId = newLocalExamId,
                            number = (kd["number"] as? Number)?.toInt() ?: 1,
                            type = (kd["type"] as? String).orEmpty().ifBlank { "PG" },
                            keyOrRubric = (kd["keyOrRubric"] as? String).orEmpty().ifBlank { "-" },
                            weight = (kd["weight"] as? Number)?.toDouble() ?: 10.0,
                            topic = (kd["topic"] as? String).orEmpty()
                        )
                    }
                    if (importedKeys.isNotEmpty()) {
                        keyDao.insertKeys(importedKeys)
                        pushedKeys += importedKeys.size
                    }

                    val remoteResultsSnap = resultsCol(uid, examDoc.id).get().await()
                    for (rDoc in remoteResultsSnap.documents) {
                        val rd = rDoc.data ?: continue
                        val remoteResultId = rDoc.id.removePrefix("res_").toLongOrNull() ?: 0L
                        val rawDetails = (rd["details"] as? List<*>) ?: emptyList<Any>()
                        val parsedDetails = rawDetails.mapNotNull { entry ->
                            val map = entry as? Map<*, *> ?: return@mapNotNull null
                            DetailJawaban(
                                no = (map["no"] as? Number)?.toInt() ?: 1,
                                jawabanSiswa = (map["jawabanSiswa"] as? String).orEmpty().ifBlank { "-" },
                                status = AnswerStatus.fromLabel((map["status"] as? String).orEmpty()),
                                skorDidapat = (map["skorDidapat"] as? Number)?.toDouble() ?: 0.0,
                                perluReviewGuru = (map["perluReviewGuru"] as? Boolean) ?: false,
                                catatan = (map["catatan"] as? String).orEmpty()
                            )
                        }
                        resultDao.insertResult(
                            StudentResultEntity(
                                id = remoteResultId,
                                examId = newLocalExamId,
                                studentName = (rd["studentName"] as? String).orEmpty().ifBlank { "Siswa" },
                                attendanceNumber = (rd["attendanceNumber"] as? String).orEmpty().ifBlank { "-" },
                                finalScore = (rd["finalScore"] as? Number)?.toDouble() ?: 0.0,
                                masteryStatus = (rd["masteryStatus"] as? String).orEmpty().ifBlank { "Perlu Bimbingan" },
                                detailsJson = encodeDetailsJson(parsedDetails),
                                reportNarrative = (rd["reportNarrative"] as? String).orEmpty(),
                                parentWaMessage = (rd["parentWaMessage"] as? String).orEmpty(),
                                needsReviewCount = (rd["needsReviewCount"] as? Number)?.toInt() ?: 0,
                                gradedAt = (rd["gradedAtMs"] as? Number)?.toLong() ?: System.currentTimeMillis()
                            )
                        )
                        pushedResults++
                    }
                }
            }

            Result.success(
                SyncSummary(
                    syncedExams = pushedExams,
                    syncedKeys = pushedKeys,
                    syncedResults = pushedResults
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, currentPath)
            Result.failure(e)
        }
    }
}
