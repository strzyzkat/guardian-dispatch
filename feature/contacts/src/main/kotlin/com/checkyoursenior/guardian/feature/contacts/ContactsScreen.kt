package com.checkyoursenior.guardian.feature.contacts

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import com.checkyoursenior.contract.DispatchChannel
import com.checkyoursenior.contract.DispatchTarget
import com.checkyoursenior.guardian.designsystem.GuardianDimens
import com.checkyoursenior.guardian.designsystem.GuardianWhen
import com.checkyoursenior.guardian.model.contacts.SavedContact
import com.checkyoursenior.guardian.model.contacts.VerificationOutcome
import com.checkyoursenior.guardian.model.contacts.contactIdFor

@Composable
@Suppress("LongParameterList")
fun ContactsScreen(
    contacts: List<SavedContact>,
    notice: VerificationNotice?,
    writeFailed: Boolean,
    readFailed: Boolean,
    staleContact: String?,
    onSave: (SavedContact?, DispatchTarget) -> Unit,
    onRemove: (SavedContact) -> Unit,
    onMove: (SavedContact, Int) -> Unit,
    onVerify: (SavedContact) -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var editing by remember { mutableStateOf<SavedContact?>(null) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(GuardianDimens.EdgePadding)
            .testTag(TAG_CONTACTS),
        verticalArrangement = Arrangement.spacedBy(GuardianDimens.ContentSpacing),
    ) {
        Text(stringResource(R.string.contacts_headline), style = MaterialTheme.typography.headlineMedium)
        Text(stringResource(R.string.contacts_body), style = MaterialTheme.typography.bodyLarge)

        StorageNotices(writeFailed = writeFailed, readFailed = readFailed, staleContact = staleContact)

        if (contacts.isEmpty() && !readFailed) {
            Text(
                text = stringResource(R.string.contacts_empty),
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.testTag(TAG_EMPTY),
            )
        }

        if (contacts.any { it.verifiedAtEpochMillis == null }) {
            Text(
                text = stringResource(R.string.contacts_verify_explanation),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.testTag(TAG_VERIFY_EXPLANATION),
            )
        }

        contacts.forEachIndexed { index, contact ->
            ContactRow(
                contact = contact,
                canMoveUp = index > 0,
                canMoveDown = index < contacts.lastIndex,
                notice = notice?.takeIf { it.contactId == contact.target.id },
                onEdit = { editing = it },
                onMove = onMove,
                onRemove = onRemove,
                onVerify = onVerify,
            )
        }

        ContactForm(
            editing = editing,
            onSave = { target ->
                onSave(editing, target)
                editing = null
            },
            onCancel = { editing = null },
        )

        Button(
            onClick = onDone,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = GuardianDimens.MinTouchTarget)
                .testTag(TAG_DONE),
        ) {
            Text(stringResource(R.string.contacts_back))
        }
    }
}

@Composable
private fun ContactForm(
    editing: SavedContact?,
    onSave: (DispatchTarget) -> Unit,
    onCancel: () -> Unit,
) {
    var name by remember(editing) { mutableStateOf(TextFieldValue(editing?.target?.displayName.orEmpty())) }
    var number by remember(editing) { mutableStateOf(TextFieldValue(editing?.target?.address.orEmpty())) }

    Column(verticalArrangement = Arrangement.spacedBy(GuardianDimens.ContentSpacing)) {
        OutlinedTextField(
            value = name,
            onValueChange = { name = it },
            label = { Text(stringResource(R.string.contacts_name_label)) },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .testTag(TAG_NAME),
        )

        OutlinedTextField(
            value = number,
            onValueChange = { number = it },
            label = { Text(stringResource(R.string.contacts_number_label)) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
            modifier = Modifier
                .fillMaxWidth()
                .testTag(TAG_NUMBER),
        )

        OutlinedButton(
            onClick = {
                onSave(newContact(name.text.trim(), number.text.trim()))
                name = TextFieldValue()
                number = TextFieldValue()
            },
            enabled = name.text.isNotBlank() && number.text.isNotBlank(),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = GuardianDimens.MinTouchTarget)
                .testTag(TAG_ADD),
        ) {
            Text(stringResource(if (editing == null) R.string.contacts_add else R.string.contacts_save))
        }

        if (editing != null) {
            TextButton(
                onClick = onCancel,
                modifier = Modifier
                    .heightIn(min = GuardianDimens.MinTouchTarget)
                    .testTag(TAG_CANCEL),
            ) {
                Text(stringResource(R.string.contacts_cancel))
            }
        }
    }
}

@Composable
@Suppress("LongParameterList")
private fun ContactRow(
    contact: SavedContact,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    notice: VerificationNotice?,
    onEdit: (SavedContact) -> Unit,
    onMove: (SavedContact, Int) -> Unit,
    onRemove: (SavedContact) -> Unit,
    onVerify: (SavedContact) -> Unit,
) {
    val target = contact.target
    Card(modifier = Modifier.fillMaxWidth().testTag(rowTag(target.id))) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(GuardianDimens.EdgePadding),
            verticalArrangement = Arrangement.spacedBy(GuardianDimens.MinSpacing),
        ) {
            Text(text = target.displayName, style = MaterialTheme.typography.titleMedium)
            Text(text = target.address, style = MaterialTheme.typography.bodyMedium)
            Text(
                text = contact.verifiedAtEpochMillis
                    ?.let { stringResource(R.string.contacts_verified, GuardianWhen.formatVerifiedOn(it)) }
                    ?: stringResource(R.string.contacts_unverified),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.testTag(verifiedTag(target.id)),
            )

            if (notice != null) {
                Text(
                    text = stringResource(sentenceFor(notice.outcome)),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.testTag(noticeTag(target.id)),
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(GuardianDimens.MinSpacing),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (canMoveUp) {
                    RowAction(
                        label = stringResource(R.string.contacts_move_up, target.displayName),
                        tag = moveUpTag(target.id),
                        onClick = { onMove(contact, -1) },
                    )
                }
                if (canMoveDown) {
                    RowAction(
                        label = stringResource(R.string.contacts_move_down, target.displayName),
                        tag = moveDownTag(target.id),
                        onClick = { onMove(contact, +1) },
                    )
                }
            }

            if (contact.verifiedAtEpochMillis == null) {
                val verifyLabel = stringResource(R.string.contacts_verify, target.displayName)
                OutlinedButton(
                    onClick = { onVerify(contact) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = GuardianDimens.MinTouchTarget)
                        .testTag(verifyTag(target.id))
                        .semantics { contentDescription = verifyLabel },
                ) {
                    Text(stringResource(R.string.contacts_verify_short))
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(GuardianDimens.MinSpacing),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RowAction(
                    label = stringResource(R.string.contacts_edit, target.displayName),
                    tag = editTag(target.id),
                    onClick = { onEdit(contact) },
                )
                RowAction(
                    label = stringResource(R.string.contacts_remove, target.displayName),
                    tag = removeTag(target.id),
                    onClick = { onRemove(contact) },
                )
            }
        }
    }
}

@Composable
private fun RowAction(label: String, tag: String, onClick: () -> Unit) {
    TextButton(
        onClick = onClick,
        modifier = Modifier
            .heightIn(min = GuardianDimens.MinTouchTarget)
            .testTag(tag)
            .semantics { contentDescription = label },
    ) {
        Text(label)
    }
}

data class VerificationNotice(val contactId: String, val outcome: VerificationOutcome)

internal fun sentenceFor(outcome: VerificationOutcome): Int = when (outcome) {
    VerificationOutcome.SENT -> R.string.contacts_verify_sent
    VerificationOutcome.NO_PERMISSION -> R.string.contacts_verify_no_permission
    VerificationOutcome.NO_TELEPHONY -> R.string.contacts_verify_no_telephony
    VerificationOutcome.FAILED -> R.string.contacts_verify_failed
}

private fun newContact(name: String, number: String): DispatchTarget = DispatchTarget(
    id = contactIdFor(number),
    displayName = name,
    channel = DispatchChannel.SMS,
    address = number,
)

@Composable
private fun StorageNotices(writeFailed: Boolean, readFailed: Boolean, staleContact: String?) {
    if (readFailed) {
        Text(
            text = stringResource(R.string.contacts_read_failed),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.error,
            modifier = Modifier.testTag(TAG_READ_FAILED),
        )
    } else if (writeFailed) {
        Text(
            text = stringResource(R.string.contacts_write_failed),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.error,
            modifier = Modifier.testTag(TAG_WRITE_FAILED),
        )
    }

    if (staleContact != null) {
        Text(
            text = stringResource(R.string.contacts_stale_row, staleContact),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.error,
            modifier = Modifier.testTag(TAG_STALE_ROW),
        )
    }
}

internal const val TAG_CONTACTS = "contacts"
internal const val TAG_EMPTY = "contacts-empty"
internal const val TAG_WRITE_FAILED = "contacts-write-failed"
internal const val TAG_READ_FAILED = "contacts-read-failed"
internal const val TAG_STALE_ROW = "contacts-stale-row"
internal const val TAG_NAME = "contacts-name"
internal const val TAG_NUMBER = "contacts-number"
internal const val TAG_ADD = "contacts-add"
internal const val TAG_DONE = "contacts-done"
internal const val TAG_VERIFY_EXPLANATION = "contacts-verify-explanation"
internal const val TAG_CANCEL = "contacts-cancel"

internal fun rowTag(id: String) = "contacts-row-$id"
internal fun removeTag(id: String) = "contacts-remove-$id"
internal fun editTag(id: String) = "contacts-edit-$id"
internal fun moveUpTag(id: String) = "contacts-up-$id"
internal fun moveDownTag(id: String) = "contacts-down-$id"
internal fun verifyTag(id: String) = "contacts-verify-$id"
internal fun verifiedTag(id: String) = "contacts-verified-$id"
internal fun noticeTag(id: String) = "contacts-notice-$id"
