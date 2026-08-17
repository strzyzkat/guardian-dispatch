package com.checkyoursenior.guardian

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import com.checkyoursenior.guardian.designsystem.GuardianTheme
import com.checkyoursenior.guardian.model.contacts.ContactStore
import com.checkyoursenior.guardian.model.contacts.ContactVerification
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class ContactsActivity : ComponentActivity() {
    @Inject
    lateinit var contacts: ContactStore

    @Inject
    lateinit var verification: ContactVerification

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        setContent {
            GuardianTheme {
                ContactsHost(
                    contacts = contacts,
                    verification = verification,
                    onDone = ::finish,
                )
            }
        }
    }
}
