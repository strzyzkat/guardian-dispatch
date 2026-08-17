package com.checkyoursenior.guardian.data.persistence.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.checkyoursenior.contract.DispatchChannel
import com.checkyoursenior.contract.DispatchTarget

@Entity(
    tableName = ContactEntity.TABLE,
    indices = [Index(value = ["priority", "contact_id"])],
)
data class ContactEntity(

    @PrimaryKey
    @ColumnInfo(name = "contact_id")
    val contactId: String,

    @ColumnInfo(name = "display_name")
    val displayName: String,

    @ColumnInfo(name = "channel")
    val channel: String,

    @ColumnInfo(name = "address")
    val address: String,

    @ColumnInfo(name = "priority")
    val priority: Int,

    @ColumnInfo(name = "verified_at_epoch_millis")
    val verifiedAtEpochMillis: Long?,

    @ColumnInfo(name = "created_at_epoch_millis")
    val createdAtEpochMillis: Long,
) {
    companion object {
        const val TABLE: String = "contacts"
    }
}

fun DispatchTarget.toContactEntity(createdAtEpochMillis: Long): ContactEntity {
    require(channel != DispatchChannel.PHONE_CALL) {
        "Guardian never places an automated call, so a PHONE_CALL contact " +
            "cannot be stored. Offer manual ACTION_DIAL button instead."
    }
    require(address.isNotBlank()) { "a contact with no address can only ever fail to be reached" }
    return ContactEntity(
        contactId = id,
        displayName = displayName,
        channel = channel.name,
        address = address,
        priority = priority,
        verifiedAtEpochMillis = null,
        createdAtEpochMillis = createdAtEpochMillis,
    )
}

fun ContactEntity.toDispatchTarget(): DispatchTarget? {
    val resolved = DispatchChannel.entries.firstOrNull { it.name == channel } ?: return null
    if (resolved == DispatchChannel.PHONE_CALL) return null
    return DispatchTarget(
        id = contactId,
        displayName = displayName,
        channel = resolved,
        address = address,
        priority = priority,
    )
}
