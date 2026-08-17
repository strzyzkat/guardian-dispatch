package com.checkyoursenior.guardian

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.checkyoursenior.guardian.feature.contacts.ContactsScreen
import com.checkyoursenior.guardian.feature.contacts.VerificationNotice
import com.checkyoursenior.guardian.model.contacts.ContactStore
import com.checkyoursenior.guardian.model.contacts.ContactVerification
import com.checkyoursenior.guardian.model.contacts.SavedContact
import com.checkyoursenior.guardian.model.contacts.movedBy
import kotlinx.coroutines.launch

@Composable
fun ContactsHost(
    contacts: ContactStore,
    verification: ContactVerification,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()

    var saved by remember { mutableStateOf(emptyList<SavedContact>()) }
    var readFailed by remember { mutableStateOf(false) }

    var notice by remember { mutableStateOf<VerificationNotice?>(null) }

    var writeFailed by remember { mutableStateOf(false) }

    var staleContact by remember { mutableStateOf<String?>(null) }

    suspend fun reread() {
        val read = contacts.readSaved()
        saved = read.contacts
        readFailed = read.readFailed
    }

    LaunchedEffect(Unit) { reread() }

    ContactsScreen(
        contacts = saved,
        notice = notice,
        writeFailed = writeFailed,
        readFailed = readFailed,
        staleContact = staleContact,
        onSave = { replacing, target ->
            scope.launch {
                staleContact = null
                writeFailed = !wrote("add ${target.id}") { contacts.add(target) }
                if (!writeFailed && replacing != null && replacing.target.id != target.id) {
                    staleContact = if (wrote("remove the replaced ${replacing.target.id}") {
                            contacts.remove(replacing.target.id)
                        }
                    ) {
                        null
                    } else {
                        replacing.target.displayName
                    }
                }
                reread()
            }
        },
        onRemove = { contact ->
            scope.launch {
                writeFailed = !wrote("remove ${contact.target.id}") { contacts.remove(contact.target.id) }
                reread()
            }
        },
        onMove = { contact, places ->
            scope.launch {
                writeFailed = !wrote("reorder the contacts") {
                    contacts.reorder(saved.movedBy(contact, places))
                }
                reread()
            }
        },
        onVerify = { contact ->
            scope.launch {
                writeFailed = false
                notice = VerificationNotice(contact.target.id, verification.sendTestMessage(contact))
                reread()
            }
        },
        onDone = onDone,
        modifier = modifier,
    )
}
