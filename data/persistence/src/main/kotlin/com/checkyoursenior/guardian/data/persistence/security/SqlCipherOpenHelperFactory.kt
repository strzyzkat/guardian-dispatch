package com.checkyoursenior.guardian.data.persistence.security

import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import net.sqlcipher.database.SupportFactory

class SqlCipherOpenHelperFactory(
    private val passphrase: DatabasePassphrase,
) : SupportSQLiteOpenHelper.Factory {
    private val deferred = DeferredOpenHelperFactory { SupportFactory(passphrase.passphrase()) }

    override fun create(
        configuration: SupportSQLiteOpenHelper.Configuration,
    ): SupportSQLiteOpenHelper = deferred.create(configuration)
}

internal class DeferredOpenHelperFactory(
    private val openDelegate: () -> SupportSQLiteOpenHelper.Factory,
) : SupportSQLiteOpenHelper.Factory {
    override fun create(
        configuration: SupportSQLiteOpenHelper.Configuration,
    ): SupportSQLiteOpenHelper = DeferredOpenHelper(configuration, openDelegate)
}

private class DeferredOpenHelper(
    private val configuration: SupportSQLiteOpenHelper.Configuration,
    private val openDelegate: () -> SupportSQLiteOpenHelper.Factory,
) : SupportSQLiteOpenHelper {
    private var delegate: SupportSQLiteOpenHelper? = null

    private var writeAheadLoggingEnabled: Boolean? = null

    override val databaseName: String? get() = configuration.name

    override val writableDatabase: SupportSQLiteDatabase get() = opened().writableDatabase

    override val readableDatabase: SupportSQLiteDatabase get() = opened().readableDatabase

    @Synchronized
    override fun setWriteAheadLoggingEnabled(enabled: Boolean) {
        val open = delegate
        if (open == null) writeAheadLoggingEnabled = enabled else open.setWriteAheadLoggingEnabled(enabled)
    }

    @Synchronized
    override fun close() {
        delegate?.close()
    }

    @Synchronized
    private fun opened(): SupportSQLiteOpenHelper = delegate ?: openDelegate()
        .create(configuration)
        .also { helper ->
            writeAheadLoggingEnabled?.let(helper::setWriteAheadLoggingEnabled)
            delegate = helper
        }
}
