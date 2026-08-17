package com.checkyoursenior.guardian.feature.onboarding

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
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
import com.checkyoursenior.guardian.model.contacts.contactIdFor

@Composable
fun OnboardingContactsScreen(
    contacts: List<DispatchTarget>,
    notice: ContactStepNotice,
    onAdd: (DispatchTarget) -> Unit,
    onRemove: (DispatchTarget) -> Unit,
    onPickFromPhone: () -> Unit,
    onNext: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var name by remember { mutableStateOf(TextFieldValue()) }
    var number by remember { mutableStateOf(TextFieldValue()) }
    val canAdd = name.text.isNotBlank() && number.text.isNotBlank()

    OnboardingScaffold(
        headline = R.string.onboarding_contacts_headline,
        nextLabel = R.string.onboarding_next,
        onNext = onNext,
        onBack = onBack,
        nextEnabled = contacts.isNotEmpty(),
        gateHint = R.string.onboarding_contacts_gate,
        modifier = modifier,
    ) {
        Text(
            text = stringResource(R.string.onboarding_contacts_body),
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.fillMaxWidth(),
        )

        StepNotice(notice)

        contacts.forEach { contact -> ContactRow(contact, onRemove) }

        OutlinedTextField(
            value = name,
            onValueChange = { name = it },
            label = { Text(stringResource(R.string.onboarding_contacts_name_label)) },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .testTag(TAG_CONTACT_NAME),
        )

        OutlinedTextField(
            value = number,
            onValueChange = { number = it },
            label = { Text(stringResource(R.string.onboarding_contacts_number_label)) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
            modifier = Modifier
                .fillMaxWidth()
                .testTag(TAG_CONTACT_NUMBER),
        )

        OutlinedButton(
            onClick = {
                onAdd(newContact(name.text.trim(), number.text.trim(), contacts.size))
                name = TextFieldValue()
                number = TextFieldValue()
            },
            enabled = canAdd,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = GuardianDimens.MinTouchTarget)
                .testTag(TAG_CONTACT_ADD),
        ) {
            Text(stringResource(R.string.onboarding_contacts_add), style = MaterialTheme.typography.labelLarge)
        }

        TextButton(
            onClick = onPickFromPhone,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = GuardianDimens.MinTouchTarget)
                .testTag(TAG_CONTACT_PICK),
        ) {
            Text(stringResource(R.string.onboarding_contacts_pick), style = MaterialTheme.typography.labelLarge)
        }
    }
}

@Composable
private fun ContactRow(contact: DispatchTarget, onRemove: (DispatchTarget) -> Unit) {
    Card(modifier = Modifier.fillMaxWidth().testTag(contactRowTag(contact.id))) {
        Row(
            modifier = Modifier.padding(GuardianDimens.EdgePadding).fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(text = contact.displayName, style = MaterialTheme.typography.titleMedium)
                Text(text = contact.address, style = MaterialTheme.typography.bodyMedium)
            }
            val removeLabel = stringResource(R.string.onboarding_contacts_remove, contact.displayName)
            TextButton(
                onClick = { onRemove(contact) },
                modifier = Modifier
                    .heightIn(min = GuardianDimens.MinTouchTarget)
                    .testTag(contactRemoveTag(contact.id))
                    .semantics { contentDescription = removeLabel },
            ) {
                Text(stringResource(R.string.onboarding_contacts_remove_short))
            }
        }
    }
}

fun newContact(name: String, number: String, existing: Int): DispatchTarget = DispatchTarget(
    id = contactIdFor(number),
    displayName = name,
    channel = DispatchChannel.SMS,
    address = number,
    priority = existing,
)

internal const val TAG_CONTACT_NAME = "onboarding-contact-name"
internal const val TAG_CONTACT_NUMBER = "onboarding-contact-number"
internal const val TAG_CONTACT_ADD = "onboarding-contact-add"

enum class ContactStepNotice {
    NONE,

    WRITE_FAILED,

    READ_FAILED,
}

@Composable
private fun StepNotice(notice: ContactStepNotice) {
    val (text, tag) = when (notice) {
        ContactStepNotice.NONE -> return
        ContactStepNotice.WRITE_FAILED -> R.string.onboarding_contacts_write_failed to TAG_CONTACT_WRITE_FAILED
        ContactStepNotice.READ_FAILED -> R.string.onboarding_contacts_read_failed to TAG_CONTACT_READ_FAILED
    }
    Text(
        text = stringResource(text),
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.error,
        modifier = Modifier.fillMaxWidth().testTag(tag),
    )
}

internal const val TAG_CONTACT_WRITE_FAILED = "onboarding-contact-write-failed"

internal const val TAG_CONTACT_READ_FAILED = "onboarding-contact-read-failed"
internal const val TAG_CONTACT_PICK = "onboarding-contact-pick"

internal fun contactRowTag(id: String) = "onboarding-contact-$id"

internal fun contactRemoveTag(id: String) = "onboarding-contact-remove-$id"
