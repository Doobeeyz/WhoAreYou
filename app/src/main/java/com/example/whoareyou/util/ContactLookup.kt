package com.example.whoareyou.util

import android.content.Context
import android.net.Uri
import android.provider.ContactsContract.PhoneLookup

object ContactLookup {
    /** Имя контакта по номеру или null, если номер не записан. Требует READ_CONTACTS. */
    fun findName(context: Context, number: String): String? {
        val uri = Uri.withAppendedPath(PhoneLookup.CONTENT_FILTER_URI, Uri.encode(number))
        return context.contentResolver
            .query(uri, arrayOf(PhoneLookup.DISPLAY_NAME), null, null, null)
            ?.use { cursor -> if (cursor.moveToFirst()) cursor.getString(0) else null }
            ?.takeIf { it.isNotBlank() }
    }
}
