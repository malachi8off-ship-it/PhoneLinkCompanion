package com.phonelink.companion.util

import android.content.Context
import android.database.Cursor
import android.provider.ContactsContract
import android.util.Log
import com.phonelink.companion.data.model.ContactItem
import org.json.JSONArray
import org.json.JSONObject

object ContactsHelper {
    private const val TAG = "ContactsHelper"

    /**
     * Queries device contacts from ContactsContract.CommonDataKinds.Phone,
     * deduplicates by clean phone number, and sorts alphabetically by display name.
     */
    fun queryContacts(context: Context): List<ContactItem> {
        val contactsList = mutableListOf<ContactItem>()
        val seenNumbers = mutableSetOf<String>()

        val projection = arrayOf(
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
            ContactsContract.CommonDataKinds.Phone.NUMBER
        )

        try {
            val cursor: Cursor? = context.contentResolver.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                projection,
                null,
                null,
                "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} ASC"
            )

            cursor?.use {
                val nameIndex = it.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
                val numberIndex = it.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)

                while (it.moveToNext()) {
                    val rawName = if (nameIndex >= 0) it.getString(nameIndex) else "Unknown"
                    val rawNumber = if (numberIndex >= 0) it.getString(numberIndex) else ""

                    val name = rawName?.trim() ?: "Unknown"
                    val number = rawNumber?.trim() ?: ""

                    // Normalize phone number (strip spaces, hyphens, parentheses) for deduplication
                    val cleanNumber = number.replace(Regex("[\\s\\-\\(\\)]"), "")
                    if (cleanNumber.isNotEmpty() && !seenNumbers.contains(cleanNumber)) {
                        seenNumbers.add(cleanNumber)
                        contactsList.add(ContactItem(name = name, number = number))
                    }
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error querying contacts: ${e.message}", e)
        }

        return contactsList
    }

    /**
     * Serializes contact list into a compact JSON array string.
     */
    fun toJson(contacts: List<ContactItem>): String {
        val array = JSONArray()
        for (c in contacts) {
            val obj = JSONObject().apply {
                put("name", c.name)
                put("number", c.number)
            }
            array.put(obj)
        }
        return array.toString()
    }

    /**
     * Deserializes JSON array string into a list of ContactItem.
     */
    fun fromJson(jsonStr: String): List<ContactItem> {
        val result = mutableListOf<ContactItem>()
        try {
            val array = JSONArray(jsonStr)
            for (i in 0 until array.length()) {
                val obj = array.getJSONObject(i)
                result.add(
                    ContactItem(
                        name = obj.optString("name", "Unknown"),
                        number = obj.optString("number", "")
                    )
                )
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error deserializing contacts: ${e.message}")
        }
        return result
    }
}
