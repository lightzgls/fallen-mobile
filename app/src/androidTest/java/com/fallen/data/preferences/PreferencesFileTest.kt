package com.fallen.data.preferences

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.UUID
import com.fallen.data.preferences.PreferencesFile

@RunWith(AndroidJUnit4::class)
class PreferencesFileTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()

    @Test fun anOldSharedPreferencesFileMovesInOnFirstRead() {
        val name = "prefs-test-" + UUID.randomUUID()
        context.getSharedPreferences(name, Context.MODE_PRIVATE).edit()
            .putString("profile:me", "{\"level\":\"A2\"}")
            .putBoolean("haptics", false)
            .putInt("widget_minutes", 90)
            .putStringSet("encountered:me", setOf("m1", "m2"))
            .commit()

        val file = PreferencesFile.get(context, name)
        assertEquals("{\"level\":\"A2\"}", file.string("profile:me"))
        assertFalse(file.boolean("haptics", true))
        assertEquals(90, file.int("widget_minutes", 60))
        assertEquals(setOf("m1", "m2"), file.stringSet("encountered:me"))
        assertFalse(File(context.dataDir, "shared_prefs/$name.xml").exists())
    }

    @Test fun editsShowAtOnceAndReachTheDisk() = runBlocking {
        val name = "prefs-test-" + UUID.randomUUID()
        val file = PreferencesFile.get(context, name)
        assertSame(file, PreferencesFile.get(context, name))

        file.edit { put("a", "1") }
        file.edit {
            put("b", true)
            remove("a")
        }
        assertNull(file.string("a"))
        assertTrue(file.boolean("b", false))
        assertEquals(setOf("b"), file.keys)

        file.commit { put("reminder_owner", null as String?) }
        file.awaitWrites()
        assertTrue(File(context.filesDir, "datastore/$name.preferences_pb").length() > 0)
        file.commit { clear() }
        assertTrue(file.keys.isEmpty())
    }
}
