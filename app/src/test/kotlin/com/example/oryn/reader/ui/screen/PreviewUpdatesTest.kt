package com.example.oryn.reader.ui.screen

import kotlinx.coroutines.test.runTest
import org.json.JSONArray
import org.json.JSONObject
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

    @Test fun publishedHistoryExcludesDraftsAndKeepsMissingNotesHonest() {
        val history = previewCatalog(JSONArray().put(JSONObject(release("oryn-preview-175")))
            .put(JSONObject(release("oryn-preview-193", draft = true)))
            .put(JSONObject(release("oryn-preview-190", assets = ""))
                .put("body", "Signing and CI only").put("published_at", "2026-12-05T14:18:00Z")), 175)
        assertEquals(PreviewLookup.Unavailable, history.latest)
        assertEquals(listOf(190, 175), history.releases.map { it.build })
        assertEquals("2026-12-05", history.releases[0].date)
        assertTrue(history.releases[0].changes(false).isEmpty())
    }

    @Test fun parsesThreeLocalizedPlainTextNotesButNeverTechnicalChangelog() {
        val body = """
            ## Technical
            - SHA-only detail
            ## Nouveautés
            - [library] **Catalogue** : Comparez [les éditions](https://example.test/editions).
            - [reading] **Lecture** : Un nouveau mode.
            - [reliability] **Reprise** : Reprenez au même endroit.
            - Caché par la limite
            ## What’s new
            - [library] **Catalogue search**: Compare editions.
            ## Build details
            - Internal SHA
        """.trimIndent()
        val fr = parsePreviewChanges(body, false)
        val en = parsePreviewChanges(body, true)
        assertEquals(listOf("Catalogue", "Lecture", "Reprise"), fr.map { it.title })
        assertEquals(listOf(ReleaseChangeKind.Library, ReleaseChangeKind.Reading, ReleaseChangeKind.Reliability),
            fr.map { it.kind })
        assertEquals("Comparez les éditions.", fr[0].description)
        assertEquals(listOf(ReleaseChange("Catalogue search", "Compare editions.", ReleaseChangeKind.Library)), en)
        val frenchOnly = PreviewRelease(191, null, fr, emptyList())
        assertEquals(fr, frenchOnly.changes(true))
        assertTrue(parsePreviewChanges("Test APK · Commit 5ff5…", false).isEmpty())
    }

    @Test fun combinedFallbackNotesAreBoundToExactPublishedIdentity() {
        val record = JSONObject(release("oryn-preview-179"))
        assertTrue(previewCatalog(JSONArray().put(record), 179).releases.single().french.isEmpty())
        record.put("target_commitish", "5ff5b83eb141657d16b3077a2e098996b0bd06b6")
        assertEquals(3, previewCatalog(JSONArray().put(record), 179).releases.single().french.size)
        assertEquals("1.2.15", previewCatalog(JSONArray().put(record), 179).releases.single().version)
        record.put("tag_name", "oryn-preview-180")
        assertTrue(previewCatalog(JSONArray().put(record), 179).releases.single().english.isEmpty())
    }

    @Test fun anInstallerLaunchOrFreshInstallCannotTriggerAnUpgradeNotice() {
        assertFalse(isUpgradeNoticeEligible(0, 100, 200, 0))
        assertFalse(isUpgradeNoticeEligible(181, 100, 100, 0))
        assertFalse(isUpgradeNoticeEligible(181, 100, 200, 181))
        assertFalse(isUpgradeNoticeEligible(181, 100, 200, 182))
        assertTrue(isUpgradeNoticeEligible(181, 100, 200, 179))
    }

    @Test fun acceptsExactSizeAndHashWithoutReportingVerifiedBeforeSignatureCheck() = runTest {
        val out = ByteArrayOutputStream()
        val progress = mutableListOf<Int>()
        copyVerifiedPreview("abc".byteInputStream(), out, PreviewUpdate(175, 3, digest), { progress += it })
        assertEquals("abc", out.toString("UTF-8"))
        assertEquals(listOf(99), progress)
    }

    @Test fun transferSamplesContainActualBytesAndNotAnUnverifiedHundredPercent() = runTest {
        val samples = mutableListOf<Pair<Long, Int>>()
        copyVerifiedPreviewBytes("abc".byteInputStream(), ByteArrayOutputStream(), PreviewUpdate(175, 3, digest)) { bytes, percent ->
            samples += bytes to percent
        }
        assertEquals(listOf(3L to 99), samples)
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
