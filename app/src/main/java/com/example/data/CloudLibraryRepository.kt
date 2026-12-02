package com.example.data

import android.content.Context
import com.example.R
import com.example.model.BookFormat
import com.example.model.BookSourceType
import com.example.model.CloudBook
import com.example.model.CloudBookmark
import com.example.model.CloudReaderPreferences
import com.example.model.ReaderFontFamily
import com.example.model.ReaderThemeMode
import com.example.reader.engine.ParsedBookMetadata
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.UUID

class CloudLibraryRepository(
  private val db: FirebaseFirestore,
  private val auth: FirebaseAuth = Firebase.auth,
) : LibraryRepository {
  constructor(context: Context) : this(
    FirebaseFirestore.getInstance(
      context.applicationContext.getString(R.string.firestore_database_id)
    )
  )

  private fun requireUserId(expectedUserId: String? = null): String {
    val uid =
      auth.currentUser?.uid
        ?: throw IllegalStateException("Vui lòng đăng nhập bằng Google trước khi đồng bộ.")
    if (expectedUserId != null) {
      check(uid == expectedUserId) { "Tài khoản đang đăng nhập đã thay đổi." }
    }
    return uid
  }

  override fun observeBooks(userId: String): Flow<List<CloudBook>> = flow {
    if (userId.isBlank() || auth.currentUser?.uid != userId) {
      emit(emptyList())
      return@flow
    }
    val path = "users/$userId/books"
    emitAll(
      db.collection("users")
        .document(userId)
        .collection("books")
        .snapshots()
        .map { snapshot ->
          snapshot
            .toObjects(CloudBook::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            .sortedByDescending { (it.lastReadAt ?: it.updatedAt ?: it.createdAt)?.seconds ?: 0L }
        }
        .catch { error ->
          val firestoreError =
            generateSequence(error) { it.cause }
              .filterIsInstance<FirebaseFirestoreException>()
              .firstOrNull()
          if (firestoreError == null && error is CancellationException) throw error
          val exceptionToLog = firestoreError ?: (error as? Exception)
          if (exceptionToLog != null && auth.currentUser?.uid == userId) {
            handleFirestoreError(exceptionToLog, OperationType.LIST, path)
          }
          throw error
        }
    )
  }

  override fun observeBook(userId: String, bookId: String): Flow<CloudBook?> = flow {
    if (userId.isBlank() || bookId.isBlank() || auth.currentUser?.uid != userId) {
      emit(null)
      return@flow
    }
    val path = "users/$userId/books/$bookId"
    emitAll(
      db.collection("users")
        .document(userId)
        .collection("books")
        .document(bookId)
        .snapshots()
        .map { snapshot ->
          if (!snapshot.exists()) null
          else snapshot.toObject(CloudBook::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        }
        .catch { error ->
          val firestoreError =
            generateSequence(error) { it.cause }
              .filterIsInstance<FirebaseFirestoreException>()
              .firstOrNull()
          if (firestoreError == null && error is CancellationException) throw error
          val exceptionToLog = firestoreError ?: (error as? Exception)
          if (exceptionToLog != null && auth.currentUser?.uid == userId) {
            handleFirestoreError(exceptionToLog, OperationType.GET, path)
          }
          throw error
        }
    )
  }

  override fun observeBookmarks(userId: String, bookId: String): Flow<List<CloudBookmark>> = flow {
    if (userId.isBlank() || bookId.isBlank() || auth.currentUser?.uid != userId) {
      emit(emptyList())
      return@flow
    }
    val path = "users/$userId/books/$bookId/bookmarks"
    emitAll(
      db.collection("users")
        .document(userId)
        .collection("books")
        .document(bookId)
        .collection("bookmarks")
        .snapshots()
        .map { snapshot ->
          snapshot
            .toObjects(CloudBookmark::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            .sortedByDescending { it.createdAt?.seconds ?: 0L }
        }
        .catch { error ->
          val firestoreError =
            generateSequence(error) { it.cause }
              .filterIsInstance<FirebaseFirestoreException>()
              .firstOrNull()
          if (firestoreError == null && error is CancellationException) throw error
          val exceptionToLog = firestoreError ?: (error as? Exception)
          if (exceptionToLog != null && auth.currentUser?.uid == userId) {
            handleFirestoreError(exceptionToLog, OperationType.LIST, path)
          }
          throw error
        }
    )
  }

  override fun observeReaderPreferences(userId: String): Flow<CloudReaderPreferences> = flow {
    if (userId.isBlank() || auth.currentUser?.uid != userId) {
      emit(CloudReaderPreferences())
      return@flow
    }
    val path = "users/$userId/preferences/reader"
    emitAll(
      db.collection("users")
        .document(userId)
        .collection("preferences")
        .document("reader")
        .snapshots()
        .map { snapshot ->
          if (!snapshot.exists()) {
            CloudReaderPreferences(userId = userId)
          } else {
            snapshot.toObject(
              CloudReaderPreferences::class.java,
              DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
            ) ?: CloudReaderPreferences(userId = userId)
          }
        }
        .catch { error ->
          val firestoreError =
            generateSequence(error) { it.cause }
              .filterIsInstance<FirebaseFirestoreException>()
              .firstOrNull()
          if (firestoreError == null && error is CancellationException) throw error
          val exceptionToLog = firestoreError ?: (error as? Exception)
          if (exceptionToLog != null && auth.currentUser?.uid == userId) {
            handleFirestoreError(exceptionToLog, OperationType.GET, path)
          }
          throw error
        }
    )
  }

  override suspend fun upsertBookOnImport(
    userId: String,
    meta: ParsedBookMetadata,
  ): Result<String> {
    val bookId = "book_${meta.fileHash.take(48)}"
    val path = "users/$userId/books/$bookId"
    return try {
      val uid = requireUserId(userId)
      val docRef = db.collection("users").document(uid).collection("books").document(bookId)
      val existingSnapshot = docRef.get().await()
      val safeTotalUnits = meta.totalUnits.coerceIn(1, 100000).toLong()
      val safeTitle = meta.title.trim().take(200).ifBlank { "Truyện chưa đặt tên" }
      val safeAuthor = meta.author.trim().take(150)
      val safeFileName = meta.fileName.trim().take(255).ifBlank { "book" }
      val safeDriveId = meta.driveFileId.trim().take(128)
      val safeSourceUrl = meta.sourceUrl.trim().take(1024)

      if (existingSnapshot.exists()) {
        docRef
          .update(
            mapOf(
              "fileName" to safeFileName,
              "fileHash" to meta.fileHash.take(128),
              "fileSizeBytes" to meta.fileSizeBytes.coerceAtLeast(0L),
              "totalUnits" to safeTotalUnits,
              "sourceType" to meta.sourceType.name,
              "driveFileId" to safeDriveId,
              "sourceUrl" to safeSourceUrl,
              "googleDoc" to meta.googleDoc,
              "updatedAt" to FieldValue.serverTimestamp(),
            )
          )
          .await()
      } else {
        docRef
          .set(
            mapOf(
              "userId" to uid,
              "title" to safeTitle,
              "author" to safeAuthor,
              "format" to meta.format.name,
              "fileName" to safeFileName,
              "fileHash" to meta.fileHash.take(128),
              "fileSizeBytes" to meta.fileSizeBytes.coerceAtLeast(0L),
              "totalUnits" to safeTotalUnits,
              "currentUnitIndex" to 0L,
              "scrollOffset" to 0L,
              "progressPercent" to 0.0,
              "favorite" to false,
              "sourceType" to meta.sourceType.name,
              "driveFileId" to safeDriveId,
              "sourceUrl" to safeSourceUrl,
              "googleDoc" to meta.googleDoc,
              "lastReadAt" to FieldValue.serverTimestamp(),
              "createdAt" to FieldValue.serverTimestamp(),
              "updatedAt" to FieldValue.serverTimestamp(),
            )
          )
          .await()
      }
      Result.success(bookId)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.WRITE, path)
      Result.failure(e)
    }
  }

  override suspend fun upsertOnlineBook(
    userId: String,
    title: String,
    author: String,
    format: BookFormat,
    fileName: String,
    fileHash: String,
    fileSizeBytes: Long,
    sourceType: BookSourceType,
    driveFileId: String,
    sourceUrl: String,
    googleDoc: Boolean,
  ): Result<String> {
    val bookId = "book_${fileHash.take(48)}"
    val path = "users/$userId/books/$bookId"
    return try {
      val uid = requireUserId(userId)
      val docRef = db.collection("users").document(uid).collection("books").document(bookId)
      val existingSnapshot = docRef.get().await()
      val safeTitle = title.trim().take(200).ifBlank { "Truyện trực tuyến" }
      val safeAuthor = author.trim().take(120)
      val safeFileName = fileName.trim().take(255).ifBlank { "online_book" }
      val safeFileHash = fileHash.trim().take(128)
      val safeDriveId = driveFileId.trim().take(128)
      val safeSourceUrl = sourceUrl.trim().take(1024)

      if (existingSnapshot.exists()) {
        val updates =
          mutableMapOf<String, Any>(
            "fileName" to safeFileName,
            "fileHash" to safeFileHash,
            "fileSizeBytes" to fileSizeBytes.coerceAtLeast(0L),
            "sourceType" to sourceType.name,
            "driveFileId" to safeDriveId,
            "sourceUrl" to safeSourceUrl,
            "googleDoc" to googleDoc,
            "lastReadAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp(),
          )
        if (safeAuthor.isNotBlank() && existingSnapshot.getString("author").isNullOrBlank()) {
          updates["author"] = safeAuthor
        }
        docRef.update(updates).await()
      } else {
        docRef
          .set(
            mapOf(
              "userId" to uid,
              "title" to safeTitle,
              "author" to safeAuthor,
              "format" to format.name,
              "fileName" to safeFileName,
              "fileHash" to safeFileHash,
              "fileSizeBytes" to fileSizeBytes.coerceAtLeast(0L),
              "totalUnits" to 1L,
              "currentUnitIndex" to 0L,
              "scrollOffset" to 0L,
              "progressPercent" to 0.0,
              "favorite" to false,
              "sourceType" to sourceType.name,
              "driveFileId" to safeDriveId,
              "sourceUrl" to safeSourceUrl,
              "googleDoc" to googleDoc,
              "lastReadAt" to FieldValue.serverTimestamp(),
              "createdAt" to FieldValue.serverTimestamp(),
              "updatedAt" to FieldValue.serverTimestamp(),
            )
          )
          .await()
      }
      Result.success(bookId)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.WRITE, path)
      Result.failure(e)
    }
  }

  override suspend fun relinkBookMetadata(
    userId: String,
    bookId: String,
    meta: ParsedBookMetadata,
  ): Result<Unit> {
    val path = "users/$userId/books/$bookId"
    return try {
      val uid = requireUserId(userId)
      val docRef = db.collection("users").document(uid).collection("books").document(bookId)
      docRef
        .update(
          mapOf(
            "fileName" to meta.fileName.trim().take(255).ifBlank { "book" },
            "fileHash" to meta.fileHash.take(128),
            "fileSizeBytes" to meta.fileSizeBytes.coerceAtLeast(0L),
            "totalUnits" to meta.totalUnits.coerceIn(1, 100000).toLong(),
            "sourceType" to meta.sourceType.name,
            "driveFileId" to meta.driveFileId.trim().take(128),
            "sourceUrl" to meta.sourceUrl.trim().take(1024),
            "googleDoc" to meta.googleDoc,
            "updatedAt" to FieldValue.serverTimestamp(),
          )
        )
        .await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.UPDATE, path)
      Result.failure(e)
    }
  }

  override suspend fun updateReadingProgress(
    userId: String,
    bookId: String,
    totalUnits: Long,
    currentUnitIndex: Int,
    scrollOffset: Int,
    progressPercent: Double,
  ): Result<Unit> {
    val path = "users/$userId/books/$bookId"
    return try {
      val uid = requireUserId(userId)
      val safeTotal = totalUnits.coerceAtLeast(1L)
      val safeIndex = currentUnitIndex.toLong().coerceIn(0L, safeTotal - 1L)
      val safeOffset = scrollOffset.toLong().coerceIn(0L, 10_000_000L)
      val safePercent = progressPercent.coerceIn(0.0, 100.0)

      db.collection("users")
        .document(uid)
        .collection("books")
        .document(bookId)
        .update(
          mapOf(
            "currentUnitIndex" to safeIndex,
            "scrollOffset" to safeOffset,
            "progressPercent" to safePercent,
            "lastReadAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp(),
          )
        )
        .await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.UPDATE, path)
      Result.failure(e)
    }
  }

  override suspend fun toggleFavorite(userId: String, bookId: String, favorite: Boolean): Result<Unit> {
    val path = "users/$userId/books/$bookId"
    return try {
      val uid = requireUserId(userId)
      db.collection("users")
        .document(uid)
        .collection("books")
        .document(bookId)
        .update(
          mapOf(
            "favorite" to favorite,
            "updatedAt" to FieldValue.serverTimestamp(),
          )
        )
        .await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.UPDATE, path)
      Result.failure(e)
    }
  }

  override suspend fun renameBook(userId: String, bookId: String, title: String, author: String): Result<Unit> {
    val path = "users/$userId/books/$bookId"
    return try {
      val uid = requireUserId(userId)
      val cleanTitle = title.trim().take(200)
      require(cleanTitle.isNotEmpty()) { "Tên truyện không được để trống." }
      val cleanAuthor = author.trim().take(150)

      db.collection("users")
        .document(uid)
        .collection("books")
        .document(bookId)
        .update(
          mapOf(
            "title" to cleanTitle,
            "author" to cleanAuthor,
            "updatedAt" to FieldValue.serverTimestamp(),
          )
        )
        .await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.UPDATE, path)
      Result.failure(e)
    }
  }

  override suspend fun deleteBook(userId: String, bookId: String): Result<Unit> {
    val path = "users/$userId/books/$bookId"
    return try {
      val uid = requireUserId(userId)
      val bookRef = db.collection("users").document(uid).collection("books").document(bookId)
      val bookmarks = bookRef.collection("bookmarks").get().await()
      for (bm in bookmarks.documents) {
        bm.reference.delete().await()
      }
      bookRef.delete().await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.DELETE, path)
      Result.failure(e)
    }
  }

  override suspend fun addBookmark(
    userId: String,
    bookId: String,
    unitIndex: Int,
    unitTitle: String,
    excerpt: String,
    note: String,
  ): Result<String> {
    val bookmarkId = "bm_${UUID.randomUUID().toString().replace("-", "").take(20)}"
    val path = "users/$userId/books/$bookId/bookmarks/$bookmarkId"
    return try {
      val uid = requireUserId(userId)
      db.collection("users")
        .document(uid)
        .collection("books")
        .document(bookId)
        .collection("bookmarks")
        .document(bookmarkId)
        .set(
          mapOf(
            "userId" to uid,
            "bookId" to bookId,
            "unitIndex" to unitIndex.coerceIn(0, 100000).toLong(),
            "unitTitle" to unitTitle.trim().take(200),
            "excerpt" to excerpt.trim().take(500),
            "note" to note.trim().take(500),
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp(),
          )
        )
        .await()
      Result.success(bookmarkId)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.CREATE, path)
      Result.failure(e)
    }
  }

  override suspend fun updateBookmarkNote(
    userId: String,
    bookId: String,
    bookmarkId: String,
    note: String,
  ): Result<Unit> {
    val path = "users/$userId/books/$bookId/bookmarks/$bookmarkId"
    return try {
      val uid = requireUserId(userId)
      db.collection("users")
        .document(uid)
        .collection("books")
        .document(bookId)
        .collection("bookmarks")
        .document(bookmarkId)
        .update(
          mapOf(
            "note" to note.trim().take(500),
            "updatedAt" to FieldValue.serverTimestamp(),
          )
        )
        .await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.UPDATE, path)
      Result.failure(e)
    }
  }

  override suspend fun deleteBookmark(userId: String, bookId: String, bookmarkId: String): Result<Unit> {
    val path = "users/$userId/books/$bookId/bookmarks/$bookmarkId"
    return try {
      val uid = requireUserId(userId)
      db.collection("users")
        .document(uid)
        .collection("books")
        .document(bookId)
        .collection("bookmarks")
        .document(bookmarkId)
        .delete()
        .await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.DELETE, path)
      Result.failure(e)
    }
  }

  override suspend fun saveReaderPreferences(
    userId: String,
    themeMode: ReaderThemeMode,
    fontFamily: ReaderFontFamily,
    fontSizeSp: Int,
    lineHeightPercent: Int,
    horizontalMarginDp: Int,
    warmFilterPercent: Int,
  ): Result<Unit> {
    val path = "users/$userId/preferences/reader"
    return try {
      val uid = requireUserId(userId)
      val docRef =
        db.collection("users").document(uid).collection("preferences").document("reader")
      val safeFont = fontSizeSp.coerceIn(14, 32).toLong()
      val safeLine = lineHeightPercent.coerceIn(120, 220).toLong()
      val safeMargin = horizontalMarginDp.coerceIn(8, 40).toLong()
      val safeWarm = warmFilterPercent.coerceIn(0, 50).toLong()

      val exists = docRef.get().await().exists()
      if (exists) {
        docRef
          .update(
            mapOf(
              "themeMode" to themeMode.name,
              "fontFamily" to fontFamily.name,
              "fontSizeSp" to safeFont,
              "lineHeightPercent" to safeLine,
              "horizontalMarginDp" to safeMargin,
              "warmFilterPercent" to safeWarm,
              "updatedAt" to FieldValue.serverTimestamp(),
            )
          )
          .await()
      } else {
        docRef
          .set(
            mapOf(
              "userId" to uid,
              "themeMode" to themeMode.name,
              "fontFamily" to fontFamily.name,
              "fontSizeSp" to safeFont,
              "lineHeightPercent" to safeLine,
              "horizontalMarginDp" to safeMargin,
              "warmFilterPercent" to safeWarm,
              "createdAt" to FieldValue.serverTimestamp(),
              "updatedAt" to FieldValue.serverTimestamp(),
            )
          )
          .await()
      }
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.WRITE, path)
      Result.failure(e)
    }
  }
}
