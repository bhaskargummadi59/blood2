package com.example.data

import android.content.Context
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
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

class PulseDropRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth,
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("Please sign in with Google before continuing.")

    private fun <T> Flow<T>.logAndRethrow(uid: String, op: OperationType, path: String): Flow<T> =
        catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val loggable = firestoreError ?: (error as? Exception)
            if (loggable != null && auth.currentUser?.uid == uid) {
                handleFirestoreError(loggable, op, path)
            }
            throw error
        }

    // ---- Real-time streams ----

    fun observeUserProfile(userId: String): Flow<UserProfile?> = flow {
        require(userId.isNotBlank()) { "User ID required" }
        val path = "users/$userId"
        emitAll(
            db.collection(COL_USERS).document(userId)
                .snapshots()
                .map { snapshot ->
                    if (!snapshot.exists()) null
                    else snapshot.toObject(
                        UserProfile::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .logAndRethrow(userId, OperationType.GET, path)
        )
    }

    fun observeActiveRequests(userId: String): Flow<List<BloodRequest>> = flow {
        require(userId.isNotBlank()) { "User ID required" }
        emitAll(
            db.collection(COL_REQUESTS)
                .whereIn("status", listOf(RequestStatus.OPEN.wire, RequestStatus.MATCHED.wire))
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        BloodRequest::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedWith(
                        compareBy<BloodRequest> { it.urgencyEnum.priority }
                            .thenByDescending { it.createdAt ?: Timestamp(0, 0) }
                    )
                }
                .logAndRethrow(userId, OperationType.LIST, COL_REQUESTS)
        )
    }

    fun observeMyRequests(userId: String): Flow<List<BloodRequest>> = flow {
        require(userId.isNotBlank()) { "User ID required" }
        emitAll(
            db.collection(COL_REQUESTS)
                .whereEqualTo("requesterId", userId)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        BloodRequest::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .logAndRethrow(userId, OperationType.LIST, COL_REQUESTS)
        )
    }

    fun observeMyPledgedRequests(userId: String): Flow<List<BloodRequest>> = flow {
        require(userId.isNotBlank()) { "User ID required" }
        emitAll(
            db.collection(COL_REQUESTS)
                .whereArrayContains("pledgedDonorIds", userId)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        BloodRequest::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.updatedAt ?: it.createdAt ?: Timestamp(0, 0) }
                }
                .logAndRethrow(userId, OperationType.LIST, COL_REQUESTS)
        )
    }

    fun observeAvailableDonors(userId: String): Flow<List<DonorPublic>> = flow {
        require(userId.isNotBlank()) { "User ID required" }
        emitAll(
            db.collection(COL_DONORS)
                .whereEqualTo("available", true)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        DonorPublic::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.donationCount }
                }
                .logAndRethrow(userId, OperationType.LIST, COL_DONORS)
        )
    }

    fun observeRequest(userId: String, requestId: String): Flow<BloodRequest?> = flow {
        require(userId.isNotBlank() && requestId.isNotBlank()) { "IDs required" }
        val path = "$COL_REQUESTS/$requestId"
        emitAll(
            db.collection(COL_REQUESTS).document(requestId)
                .snapshots()
                .map { snapshot ->
                    if (!snapshot.exists()) null
                    else snapshot.toObject(
                        BloodRequest::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .logAndRethrow(userId, OperationType.GET, path)
        )
    }

    fun observePledgesForRequester(userId: String, requestId: String): Flow<List<DonorPledge>> = flow {
        val path = "$COL_REQUESTS/$requestId/$COL_PLEDGES"
        emitAll(
            db.collection(COL_REQUESTS).document(requestId).collection(COL_PLEDGES)
                .whereEqualTo("requesterId", userId)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        DonorPledge::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.updatedAt ?: it.createdAt ?: Timestamp(0, 0) }
                }
                .logAndRethrow(userId, OperationType.LIST, path)
        )
    }

    fun observeOwnPledge(userId: String, requestId: String): Flow<DonorPledge?> = flow {
        val path = "$COL_REQUESTS/$requestId/$COL_PLEDGES/$userId"
        emitAll(
            db.collection(COL_REQUESTS).document(requestId)
                .collection(COL_PLEDGES).document(userId)
                .snapshots()
                .map { snapshot ->
                    if (!snapshot.exists()) null
                    else snapshot.toObject(
                        DonorPledge::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .logAndRethrow(userId, OperationType.GET, path)
        )
    }

    fun observeMessages(
        userId: String,
        requestId: String,
        donorId: String,
    ): Flow<List<CoordinationMessage>> = flow {
        val path = "$COL_REQUESTS/$requestId/$COL_PLEDGES/$donorId/$COL_MESSAGES"
        emitAll(
            db.collection(COL_REQUESTS).document(requestId)
                .collection(COL_PLEDGES).document(donorId)
                .collection(COL_MESSAGES)
                .whereArrayContains("memberUids", userId)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        CoordinationMessage::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedBy { it.createdAt ?: Timestamp(0, 0) }
                }
                .logAndRethrow(userId, OperationType.LIST, path)
        )
    }

    // ---- One-shot mutations returning Result<T> ----

    suspend fun saveProfile(
        existing: UserProfile?,
        displayName: String,
        bloodType: BloodType,
        city: String,
        phone: String,
        available: Boolean,
    ): Result<Unit> {
        var path = COL_USERS
        return try {
            val uid = requireUserId()
            val cleanName = displayName.trim()
            val cleanCity = city.trim()
            val cleanPhone = phone.trim()
            require(cleanName.length in 2..50) { "Display name must be 2 to 50 characters." }
            require(cleanCity.length in 2..60) { "City must be 2 to 60 characters." }
            require(cleanPhone.length <= 24) { "Phone number must be 24 characters or fewer." }

            val userRef = db.collection(COL_USERS).document(uid)
            val donorRef = db.collection(COL_DONORS).document(uid)
            path = userRef.path

            val batch = db.batch()
            if (existing == null) {
                val userPayload = mapOf(
                    "userId" to uid,
                    "displayName" to cleanName,
                    "bloodType" to bloodType.code,
                    "city" to cleanCity,
                    "phone" to cleanPhone.ifBlank { null },
                    "available" to available,
                    "donationCount" to 0L,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                ).filterValues { it != null }
                batch.set(userRef, userPayload)
            } else {
                val updates = mutableMapOf<String, Any>(
                    "displayName" to cleanName,
                    "bloodType" to bloodType.code,
                    "city" to cleanCity,
                    "available" to available,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
                if (cleanPhone.isNotBlank()) {
                    updates["phone"] = cleanPhone
                }
                batch.update(userRef, updates)
            }

            val donorSnap = donorRef.get().await()
            if (!donorSnap.exists()) {
                val donorPayload = mapOf(
                    "userId" to uid,
                    "displayName" to cleanName,
                    "bloodType" to bloodType.code,
                    "city" to cleanCity,
                    "available" to available,
                    "donationCount" to 0L,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
                batch.set(donorRef, donorPayload)
            } else {
                batch.update(
                    donorRef,
                    mapOf(
                        "displayName" to cleanName,
                        "bloodType" to bloodType.code,
                        "city" to cleanCity,
                        "available" to available,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                )
            }

            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun toggleAvailability(available: Boolean): Result<Unit> {
        var path = COL_USERS
        return try {
            val uid = requireUserId()
            val userRef = db.collection(COL_USERS).document(uid)
            val donorRef = db.collection(COL_DONORS).document(uid)
            path = userRef.path
            val batch = db.batch()
            batch.update(
                userRef,
                mapOf("available" to available, "updatedAt" to FieldValue.serverTimestamp())
            )
            batch.update(
                donorRef,
                mapOf("available" to available, "updatedAt" to FieldValue.serverTimestamp())
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun createRequest(
        profile: UserProfile,
        draft: NewRequestDraft,
    ): Result<String> {
        var path = COL_REQUESTS
        return try {
            val uid = requireUserId()
            val caseLabel = draft.caseLabel.trim()
            val hospital = draft.hospital.trim()
            val city = draft.city.trim()
            val instructions = draft.instructions.trim()
            require(caseLabel.length in 3..60) { "Case label must be 3 to 60 characters." }
            require(hospital.length in 3..80) { "Hospital name must be 3 to 80 characters." }
            require(city.length in 2..60) { "City must be 2 to 60 characters." }
            require(instructions.length <= 240) { "Instructions must be 240 characters or fewer." }
            require(draft.unitsNeeded in 1..10) { "Units needed must be between 1 and 10." }

            val docRef = db.collection(COL_REQUESTS).document()
            path = docRef.path
            val payload = mapOf(
                "requesterId" to uid,
                "requesterName" to profile.displayName.take(50).ifBlank { "Patient Coordinator" },
                "caseLabel" to caseLabel,
                "bloodType" to draft.bloodType.code,
                "component" to draft.component.wire,
                "urgency" to draft.urgency.wire,
                "hospital" to hospital,
                "city" to city,
                "instructions" to instructions.ifBlank { null },
                "unitsNeeded" to draft.unitsNeeded.toLong(),
                "unitsPledged" to 0L,
                "unitsFulfilled" to 0L,
                "status" to RequestStatus.OPEN.wire,
                "pledgedDonorIds" to emptyList<String>(),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            ).filterValues { it != null }

            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun pledgeToRequest(
        request: BloodRequest,
        profile: UserProfile,
        etaLabel: String,
        note: String,
    ): Result<Unit> {
        val path = "$COL_REQUESTS/${request.id}/$COL_PLEDGES"
        return try {
            val uid = requireUserId()
            require(request.id.isNotBlank()) { "Request ID missing." }
            require(request.requesterId != uid) { "You cannot pledge to your own request." }
            require(request.statusEnum.active) { "This request is no longer active." }
            require(!request.pledgedDonorIds.contains(uid)) { "You have already pledged to this request." }
            require(request.pledgedDonorIds.size < 20) { "Maximum pledged donors reached." }

            val cleanEta = etaLabel.trim().ifBlank { "Within 1 hour" }
            val cleanNote = note.trim()
            require(cleanEta.length in 2..40) { "ETA must be 2 to 40 characters." }
            require(cleanNote.length <= 160) { "Note must be 160 characters or fewer." }

            val reqRef = db.collection(COL_REQUESTS).document(request.id)
            val pledgeRef = reqRef.collection(COL_PLEDGES).document(uid)

            val pledgePayload = mapOf(
                "requestId" to request.id,
                "donorId" to uid,
                "requesterId" to request.requesterId,
                "donorName" to profile.displayName.take(50).ifBlank { "Donor" },
                "donorBloodType" to profile.bloodType,
                "etaLabel" to cleanEta,
                "note" to cleanNote.ifBlank { null },
                "status" to PledgeStatus.PLEDGED.wire,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            ).filterValues { it != null }

            val batch = db.batch()
            batch.set(pledgeRef, pledgePayload)
            batch.update(
                reqRef,
                mapOf(
                    "pledgedDonorIds" to (request.pledgedDonorIds + uid),
                    "unitsPledged" to (request.unitsPledged + 1L),
                    "status" to RequestStatus.MATCHED.wire,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun withdrawPledge(request: BloodRequest): Result<Unit> {
        val path = "$COL_REQUESTS/${request.id}/$COL_PLEDGES"
        return try {
            val uid = requireUserId()
            require(request.id.isNotBlank()) { "Request ID missing." }
            require(request.pledgedDonorIds.contains(uid)) { "No active pledge found." }

            val remainingDonors = request.pledgedDonorIds.filterNot { it == uid }
            val nextStatus = if (remainingDonors.isEmpty()) RequestStatus.OPEN.wire else RequestStatus.MATCHED.wire

            val reqRef = db.collection(COL_REQUESTS).document(request.id)
            val pledgeRef = reqRef.collection(COL_PLEDGES).document(uid)

            val batch = db.batch()
            batch.delete(pledgeRef)
            batch.update(
                reqRef,
                mapOf(
                    "pledgedDonorIds" to remainingDonors,
                    "unitsPledged" to (request.unitsPledged - 1L).coerceAtLeast(0L),
                    "status" to nextStatus,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun updatePledgeStatus(
        requestId: String,
        newStatus: PledgeStatus,
        etaLabel: String? = null,
    ): Result<Unit> {
        var path = "$COL_REQUESTS/$requestId/$COL_PLEDGES"
        return try {
            val uid = requireUserId()
            require(newStatus != PledgeStatus.DONATED) { "Only the requester can confirm donation." }
            val pledgeRef = db.collection(COL_REQUESTS).document(requestId)
                .collection(COL_PLEDGES).document(uid)
            path = pledgeRef.path
            val updates = mutableMapOf<String, Any>(
                "status" to newStatus.wire,
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            if (!etaLabel.isNullOrBlank()) {
                val cleanEta = etaLabel.trim()
                require(cleanEta.length in 2..40) { "ETA must be 2 to 40 characters." }
                updates["etaLabel"] = cleanEta
            }
            pledgeRef.update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun confirmDonationReceived(request: BloodRequest, pledge: DonorPledge): Result<Unit> {
        val path = "$COL_REQUESTS/${request.id}/$COL_PLEDGES/${pledge.donorId}"
        return try {
            val uid = requireUserId()
            require(request.requesterId == uid) { "Only the requester can confirm donations." }
            require(pledge.statusEnum != PledgeStatus.DONATED) { "Already confirmed." }

            val reqRef = db.collection(COL_REQUESTS).document(request.id)
            val pledgeRef = reqRef.collection(COL_PLEDGES).document(pledge.donorId)
            val nextFulfilled = request.unitsFulfilled + 1L
            val nextStatus = if (nextFulfilled >= request.unitsNeeded) {
                RequestStatus.FULFILLED.wire
            } else {
                RequestStatus.MATCHED.wire
            }

            val batch = db.batch()
            batch.update(
                pledgeRef,
                mapOf(
                    "status" to PledgeStatus.DONATED.wire,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            )
            batch.update(
                reqRef,
                mapOf(
                    "unitsFulfilled" to nextFulfilled,
                    "status" to nextStatus,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun closeRequest(requestId: String, status: RequestStatus): Result<Unit> {
        val path = "$COL_REQUESTS/$requestId"
        return try {
            requireUserId()
            require(status == RequestStatus.FULFILLED || status == RequestStatus.CANCELLED) {
                "Invalid closing status."
            }
            db.collection(COL_REQUESTS).document(requestId).update(
                mapOf(
                    "status" to status.wire,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun sendMessage(
        requestId: String,
        requesterId: String,
        donorId: String,
        senderName: String,
        text: String,
    ): Result<Unit> {
        var path = "$COL_REQUESTS/$requestId/$COL_PLEDGES/$donorId/$COL_MESSAGES"
        return try {
            val uid = requireUserId()
            require(uid == requesterId || uid == donorId) { "Not authorized in this thread." }
            val cleanText = text.trim()
            require(cleanText.length in 1..400) { "Message must be 1 to 400 characters." }

            val msgRef = db.collection(COL_REQUESTS).document(requestId)
                .collection(COL_PLEDGES).document(donorId)
                .collection(COL_MESSAGES).document()
            path = msgRef.path

            val payload = mapOf(
                "requestId" to requestId,
                "donorId" to donorId,
                "senderId" to uid,
                "senderName" to senderName.take(50).ifBlank { "Member" },
                "text" to cleanText,
                "memberUids" to listOf(requesterId, donorId),
                "createdAt" to FieldValue.serverTimestamp(),
            )
            msgRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    private companion object {
        const val COL_USERS = "users"
        const val COL_DONORS = "donors"
        const val COL_REQUESTS = "blood_requests"
        const val COL_PLEDGES = "pledges"
        const val COL_MESSAGES = "messages"
    }
}
