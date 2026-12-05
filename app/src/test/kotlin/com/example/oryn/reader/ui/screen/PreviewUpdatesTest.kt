package com.example.oryn.reader.ui.screen

import kotlinx.coroutines.test.runTest
import org.json.JSONArray
import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayOutputStream

class PreviewUpdatesTest {
    private val digest = "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad"
    private val asset = """{"name":"oryn-preview.apk","state":"uploaded","size":3,"digest":"sha256:$digest"}"""
    private fun release(
        tag: String, assets: String = asset, draft: Boolean = false, preview: Boolean = true
    ) = """{"tag_name":"$tag","prerelease":$preview,"draft":$draft,"assets":[$assets]}"""
    private fun look(vararg records: String, installed: Int = 174) =
        findPreview(JSONArray(records.joinToString(",", "[", "]")), installed)

    @Test fun picksHighestPublishedPreviewNotNewestListEntryOrStable() {
        val result = look(release("oryn-preview-175"), release("v8.0.0"), release("oryn-preview-192"),
            release("oryn-preview-203", draft = true), release("oryn-preview-204", preview = false))
        assertEquals(PreviewLookup.Available(PreviewUpdate(192, 3, digest)), result)
        assertEquals("https://github.com/ja3kies/Oryn/releases/download/oryn-preview-192/oryn-preview.apk",
            (result as PreviewLookup.Available).update.url)
    }

    @Test fun reportsAbsenceSeparatelyFromBeingCurrent() {
        assertEquals(PreviewLookup.NotPublished, look(release("v8.0.0")))
        assertEquals(PreviewLookup.Current, look(release("oryn-preview-174", assets = "")))
        assertEquals(PreviewLookup.Current, look(release("oryn-preview-173")))
    }

    @Test fun cannotDowngradeToEarlierReleaseWhenLatestAssetIsMissingOrInvalid() {
        for (invalid in listOf("", asset.replace(digest, ""), asset.replace("uploaded", "starter"),
            asset.replace("\"size\":3", "\"size\":134217729"), "$asset,$asset")) {
            assertEquals(PreviewLookup.Unavailable,
                look(release("oryn-preview-175"), release("oryn-preview-176", invalid)))
        }
    }

    @Test fun acceptsExactSizeAndHashWithoutReportingVerifiedBeforeSignatureCheck() = runTest {
        val out = ByteArrayOutputStream()
        val progress = mutableListOf<Int>()
        copyVerifiedPreview("abc".byteInputStream(), out, PreviewUpdate(175, 3, digest), { progress += it })
        assertEquals("abc", out.toString("UTF-8"))
        assertEquals(listOf(99), progress)
    }

    @Test fun rejectsTruncatedOversizedAndWrongDigestDownloads() = runTest {
        for (payload in listOf("ab", "abcd", "xyz")) {
            val out = ByteArrayOutputStream()
            try {
                copyVerifiedPreview(payload.byteInputStream(), out, PreviewUpdate(175, 3, digest)) {}
                fail("Unexpected acceptance of $payload")
            } catch (_: IllegalStateException) {
                assertTrue(out.size() <= 3)
            }
        }
    }
}
