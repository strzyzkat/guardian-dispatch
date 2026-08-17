package com.checkyoursenior.guardian

import android.app.Activity
import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.provider.ContactsContract
import androidx.test.core.app.ApplicationProvider
import com.checkyoursenior.guardian.feature.onboarding.newContact
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class PhoneContactPickerTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val reader = PhoneContactReader(context.contentResolver)

    private val pickedUri: Uri = Uri.withAppendedPath(ContactsContract.CommonDataKinds.Phone.CONTENT_URI, "7")

    @Before
    fun standUpAnEmptyAddressBook() {
        FakeAddressBook.row = null
        FakeAddressBook.refuse = false
        Robolectric.setupContentProvider(FakeAddressBook::class.java, pickedUri.authority)
    }

    @Test
    fun a_picked_row_becomes_a_contact_with_the_name_and_number_the_address_book_holds() {
        FakeAddressBook.row = "+48 601 234 567" to "Maria Kowalska"

        assertEquals(
            PickedContact(displayName = "Maria Kowalska", number = "+48 601 234 567"),
            reader.read(pickedUri),
        )
    }

    @Test
    fun a_row_with_a_number_and_no_name_is_labelled_with_its_number() {
        FakeAddressBook.row = "+48 601 234 567" to ""

        assertEquals(
            PickedContact(displayName = "+48 601 234 567", number = "+48 601 234 567"),
            reader.read(pickedUri),
        )
    }

    @Test
    fun a_row_with_no_number_is_no_contact_at_all() {
        FakeAddressBook.row = "" to "Maria Kowalska"

        assertNull("a contact with no number is one the dispatcher would fail to reach", reader.read(pickedUri))
    }

    @Test
    fun a_row_that_has_gone_between_the_pick_and_the_read_is_no_contact_either() {
        FakeAddressBook.row = null

        assertNull(reader.read(pickedUri))
    }

    @Test
    fun a_provider_that_refuses_the_query_is_reported_as_nothing_rather_than_thrown() {
        FakeAddressBook.refuse = true

        assertNull(reader.read(pickedUri))
    }

    @Test
    fun the_picker_asks_for_a_phone_number_rather_than_a_contact() {
        val intent = PickPhoneNumber().createIntent(context, Unit)

        assertEquals(Intent.ACTION_PICK, intent.action)
        assertEquals(ContactsContract.CommonDataKinds.Phone.CONTENT_URI, intent.data)
    }

    @Test
    fun backing_out_of_the_picker_returns_nobody_even_though_the_intent_carries_data() {
        val cancelled = Intent().setData(pickedUri)

        assertNull(PickPhoneNumber().parseResult(Activity.RESULT_CANCELED, cancelled))
        assertEquals(pickedUri, PickPhoneNumber().parseResult(Activity.RESULT_OK, cancelled))
    }

    @Test
    fun a_cancelled_pick_adds_nobody() {
        assertNull(pickedContact(uri = null, reader = reader, existing = 0))
    }

    @Test
    fun a_picked_contact_gets_the_same_id_as_the_same_number_typed_in_by_hand() {
        FakeAddressBook.row = "+48 601 234 567" to "Maria Kowalska"

        val fromPhoneBook = pickedContact(pickedUri, reader, existing = 2)
        val typedIn = newContact(name = "Maria Kowalska", number = "+48 601 234 567", existing = 2)

        assertEquals(typedIn, fromPhoneBook)
    }

    @Test
    fun a_picked_contact_is_appended_after_the_ones_already_there() {
        FakeAddressBook.row = "+48 601 234 567" to "Maria Kowalska"

        assertEquals(3, pickedContact(pickedUri, reader, existing = 3)?.priority)
    }

    class FakeAddressBook : ContentProvider() {
        override fun onCreate() = true

        override fun query(
            uri: Uri,
            projection: Array<out String>?,
            selection: String?,
            selectionArgs: Array<out String>?,
            sortOrder: String?,
        ): Cursor {
            if (refuse) throw SecurityException("the read grant has lapsed")
            val cursor = MatrixCursor(COLUMNS)
            row?.let { (number, name) -> cursor.addRow(arrayOf(number, name)) }
            return cursor
        }

        override fun getType(uri: Uri): String? = null

        override fun insert(uri: Uri, values: ContentValues?): Uri? = null

        override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?) = 0

        override fun update(
            uri: Uri,
            values: ContentValues?,
            selection: String?,
            selectionArgs: Array<out String>?,
        ) = 0

        companion object {
            var row: Pair<String, String>? = null

            var refuse: Boolean = false

            private val COLUMNS = arrayOf(
                ContactsContract.CommonDataKinds.Phone.NUMBER,
                ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
            )
        }
    }
}
