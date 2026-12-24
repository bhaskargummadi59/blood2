package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class BloodType(val code: String) {
    O_NEG("O-"),
    O_POS("O+"),
    A_NEG("A-"),
    A_POS("A+"),
    B_NEG("B-"),
    B_POS("B+"),
    AB_NEG("AB-"),
    AB_POS("AB+");

    companion object {
        fun fromCode(raw: String?): BloodType =
            entries.firstOrNull { it.code.equals(raw?.trim(), ignoreCase = true) } ?: O_POS

        /** Returns true if a donor with [donorType] can safely donate red blood cells / whole blood to [recipientType]. */
        fun canDonateTo(donorType: BloodType, recipientType: BloodType): Boolean =
            compatibleRecipients(donorType).contains(recipientType)

        fun compatibleRecipients(donorType: BloodType): List<BloodType> = when (donorType) {
            O_NEG -> entries
            O_POS -> listOf(O_POS, A_POS, B_POS, AB_POS)
            A_NEG -> listOf(A_NEG, A_POS, AB_NEG, AB_POS)
            A_POS -> listOf(A_POS, AB_POS)
            B_NEG -> listOf(B_NEG, B_POS, AB_NEG, AB_POS)
            B_POS -> listOf(B_POS, AB_POS)
            AB_NEG -> listOf(AB_NEG, AB_POS)
            AB_POS -> listOf(AB_POS)
        }

        fun compatibleDonors(recipientType: BloodType): List<BloodType> =
            entries.filter { canDonateTo(it, recipientType) }
    }
}

enum class BloodComponent(val wire: String, val label: String) {
    WHOLE_BLOOD("WHOLE_BLOOD", "Whole Blood"),
    PLATELETS("PLATELETS", "Platelets"),
    PLASMA("PLASMA", "Plasma"),
    RED_CELLS("RED_CELLS", "Red Cells");

    companion object {
        fun fromWire(raw: String?): BloodComponent =
            entries.firstOrNull { it.wire == raw } ?: WHOLE_BLOOD
    }
}

enum class UrgencyLevel(val wire: String, val label: String, val priority: Int) {
    CRITICAL("CRITICAL", "Critical", 0),
    URGENT("URGENT", "Urgent", 1),
    STANDARD("STANDARD", "Standard", 2);

    companion object {
        fun fromWire(raw: String?): UrgencyLevel =
            entries.firstOrNull { it.wire == raw } ?: STANDARD
    }
}

enum class RequestStatus(val wire: String, val label: String) {
    OPEN("OPEN", "Open"),
    MATCHED("MATCHED", "Matched"),
    FULFILLED("FULFILLED", "Fulfilled"),
    CANCELLED("CANCELLED", "Cancelled");

    val active: Boolean get() = this == OPEN || this == MATCHED

    companion object {
        fun fromWire(raw: String?): RequestStatus =
            entries.firstOrNull { it.wire == raw } ?: OPEN
    }
}

enum class PledgeStatus(val wire: String, val label: String) {
    PLEDGED("PLEDGED", "Confirmed"),
    ON_THE_WAY("ON_THE_WAY", "On the way"),
    ARRIVED("ARRIVED", "At hospital"),
    DONATED("DONATED", "Donated");

    companion object {
        fun fromWire(raw: String?): PledgeStatus =
            entries.firstOrNull { it.wire == raw } ?: PLEDGED
    }
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val bloodType: String = BloodType.O_POS.code,
    val city: String = "",
    val phone: String = "",
    val available: Boolean = true,
    val donationCount: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    val bloodTypeEnum: BloodType get() = BloodType.fromCode(bloodType)
}

@Keep
@IgnoreExtraProperties
data class DonorPublic(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val bloodType: String = BloodType.O_POS.code,
    val city: String = "",
    val available: Boolean = true,
    val donationCount: Long = 0L,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    val bloodTypeEnum: BloodType get() = BloodType.fromCode(bloodType)
}

@Keep
@IgnoreExtraProperties
data class BloodRequest(
    @DocumentId val id: String = "",
    val requesterId: String = "",
    val requesterName: String = "",
    val caseLabel: String = "",
    val bloodType: String = BloodType.O_POS.code,
    val component: String = BloodComponent.WHOLE_BLOOD.wire,
    val urgency: String = UrgencyLevel.URGENT.wire,
    val hospital: String = "",
    val city: String = "",
    val instructions: String = "",
    val unitsNeeded: Long = 1L,
    val unitsPledged: Long = 0L,
    val unitsFulfilled: Long = 0L,
    val status: String = RequestStatus.OPEN.wire,
    val pledgedDonorIds: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    val bloodTypeEnum: BloodType get() = BloodType.fromCode(bloodType)
    val componentEnum: BloodComponent get() = BloodComponent.fromWire(component)
    val urgencyEnum: UrgencyLevel get() = UrgencyLevel.fromWire(urgency)
    val statusEnum: RequestStatus get() = RequestStatus.fromWire(status)
}

@Keep
@IgnoreExtraProperties
data class DonorPledge(
    @DocumentId val id: String = "",
    val requestId: String = "",
    val donorId: String = "",
    val requesterId: String = "",
    val donorName: String = "",
    val donorBloodType: String = BloodType.O_POS.code,
    val etaLabel: String = "",
    val note: String = "",
    val status: String = PledgeStatus.PLEDGED.wire,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    val bloodTypeEnum: BloodType get() = BloodType.fromCode(donorBloodType)
    val statusEnum: PledgeStatus get() = PledgeStatus.fromWire(status)
}

@Keep
@IgnoreExtraProperties
data class CoordinationMessage(
    @DocumentId val id: String = "",
    val requestId: String = "",
    val donorId: String = "",
    val senderId: String = "",
    val senderName: String = "",
    val text: String = "",
    val memberUids: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
)

data class NewRequestDraft(
    val caseLabel: String,
    val bloodType: BloodType,
    val component: BloodComponent,
    val urgency: UrgencyLevel,
    val hospital: String,
    val city: String,
    val instructions: String,
    val unitsNeeded: Int,
)

fun formatRelativeTime(timestamp: Timestamp?): String {
    val seconds = timestamp?.seconds ?: return "Just now"
    val nowSeconds = System.currentTimeMillis() / 1000L
    val diff = (nowSeconds - seconds).coerceAtLeast(0L)
    return when {
        diff < 60L -> "Just now"
        diff < 3600L -> "${diff / 60L}m ago"
        diff < 86400L -> "${diff / 3600L}h ago"
        else -> "${diff / 86400L}d ago"
    }
}
