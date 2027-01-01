package dev.phosphor.mobil3

import android.content.Intent
import java.io.File
import org.junit.Test
import kotlin.test.*

class OpenWithPolicyTest {
    private fun source(path: String): String = listOf(File(path), File("app", path)).first { it.isFile }.readText()

    @Test fun onlyANewViewOrShareOfAContentDocumentIsTaken() {
      for (view in listOf(OpenWithPolicy.ACTION_VIEW, OpenWithPolicy.ACTION_SEND)) {
        assertTrue(OpenWithPolicy.accepts(view, "content", 0, replay = false))
        // The launcher tap carries no document to play.
        assertFalse(OpenWithPolicy.accepts("android.intent.action.MAIN", "content", 0, replay = false))
        assertFalse(OpenWithPolicy.accepts(null, "content", 0, replay = false))
        // A bare path or a web address is not a document another app granted.
        for (scheme in listOf("file", "https", "http", "android.resource", null)) {
            assertFalse(OpenWithPolicy.accepts(view, scheme, 0, replay = false), scheme)
        }
        // The activity rebuilt from saved state, or reopened from recents, is not a new request.
        assertFalse(OpenWithPolicy.accepts(view, "content", 0, replay = true))
        assertFalse(OpenWithPolicy.accepts(view, "content", OpenWithPolicy.LAUNCHED_FROM_HISTORY, replay = false))
        assertTrue(OpenWithPolicy.accepts(view, "content", Intent.FLAG_GRANT_READ_URI_PERMISSION, replay = false))
      }
      assertFalse(OpenWithPolicy.accepts("android.intent.action.SEND_MULTIPLE", "content", 0, replay = false))
    }

    @Test fun theNamesAreAndroidsOwn() {
        assertEquals(Intent.ACTION_VIEW, OpenWithPolicy.ACTION_VIEW)
        assertEquals(Intent.ACTION_SEND, OpenWithPolicy.ACTION_SEND)
        assertEquals(Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY, OpenWithPolicy.LAUNCHED_FROM_HISTORY)
    }

    @Test fun theManifestOffersAudioDocumentsAndNothingWider() {
        val entry = source("src/main/AndroidManifest.xml")
            .substringAfter("android:name=\".MainActivity\"").substringBefore("</activity>")
        assertEquals(2, Regex("<intent-filter>").findAll(entry).count())
        val door = entry.substringAfter("android.intent.action.VIEW").substringBefore("</intent-filter>")
        assertTrue("android.intent.category.DEFAULT" in door)
        assertTrue("android.intent.action.SEND\"" in door)
        assertEquals(
            listOf("audio/*", "application/ogg", "application/x-ogg"),
            Regex("android:mimeType=\"([^\"]+)\"").findAll(door).map { it.groupValues[1] }.toList(),
        )
        assertEquals(3, Regex("<data ").findAll(entry).count())
        for (wider in listOf("android:scheme", "android:host", "android:path", "BROWSABLE", "action.SEND_MULTIPLE")) {
            assertFalse(wider in entry, wider)
        }
    }

    @Test fun theDocumentPlaysLikeAPickedFile() {
        val activity = source("src/main/kotlin/dev/phosphor/mobil3/MainActivity.kt")
        val handle = activity.substringAfter("private fun handleIntent(").substringBefore("\n    }")
        assertTrue("OpenWithPolicy.accepts(intent.action, document.scheme, intent.flags, replay)" in handle)
        assertTrue("IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)" in handle)
        assertTrue(handle.indexOf("OpenWithPolicy.accepts(") < handle.indexOf("loadUri(document)"))
        assertTrue("handleIntent(intent, replay = savedInstanceState != null)" in activity)
        // A second file opened while the app runs arrives here, not in onCreate.
        val again = activity.substringAfter("override fun onNewIntent(").substringBefore("\n    }")
        assertTrue("handleIntent(intent)" in again)
    }
}
