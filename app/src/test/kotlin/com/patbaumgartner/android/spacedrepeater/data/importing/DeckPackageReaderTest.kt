package com.patbaumgartner.android.spacedrepeater.data.importing

import com.patbaumgartner.android.spacedrepeater.ui.CardBlock
import com.patbaumgartner.android.spacedrepeater.ui.parseCardBlocks
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class DeckPackageReaderTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private fun zip(vararg entries: Pair<String, ByteArray>): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            for ((name, bytes) in entries) {
                zip.putNextEntry(ZipEntry(name))
                zip.write(bytes)
                zip.closeEntry()
            }
        }
        return out.toByteArray()
    }

    private val card = """
        # Question

        Wie heisst diese Person?

        ![Portraet](media/card-001.png)

        ---

        # Answer

        Zoë Müller
    """.trimIndent()

    @Test
    fun readsManifestCardsAndMediaInOnePass() {
        val archive = zip(
            "deck.json" to """{"name":"Faces","cardCount":2}""".toByteArray(),
            "cards/card-002.md" to "B\n---\nb".toByteArray(),
            "cards/card-001.md" to card.toByteArray(),
            "media/card-001.png" to byteArrayOf(1, 2, 3),
        )
        val dir = tmp.newFolder("staging")

        val pkg = DeckPackageReader.read(ByteArrayInputStream(archive), dir)

        assertTrue(pkg.manifestJson!!.contains("Faces"))
        assertEquals(2, pkg.cards.size)
        assertTrue("cards are ordered by path", pkg.cards[0].startsWith("# Question"))
        assertEquals(setOf("card-001.png"), pkg.mediaFiles)
        assertEquals(3L, File(dir, "card-001.png").length())
    }

    @Test
    fun ignoresUnsafeMediaNames() {
        val archive = zip(
            "deck.json" to "{}".toByteArray(),
            "media/../../evil.png" to byteArrayOf(1),
            "media/sub/x.png" to byteArrayOf(1),
            "media/script.sh" to byteArrayOf(1),
        )
        val dir = tmp.newFolder("staging")

        val pkg = DeckPackageReader.read(ByteArrayInputStream(archive), dir)

        assertTrue(pkg.mediaFiles.isEmpty())
        assertTrue(dir.listFiles()!!.isEmpty())
        assertFalse(File(tmp.root, "evil.png").exists())
    }

    @Test
    fun manifestOnlyReadSkipsMedia() {
        val archive = zip("media/a.png" to byteArrayOf(1), "deck.json" to "{}".toByteArray())
        val pkg = DeckPackageReader.read(ByteArrayInputStream(archive), mediaDir = null)
        assertEquals("{}", pkg.manifestJson)
        assertTrue(pkg.mediaFiles.isEmpty())
    }

    @Test
    fun rewritesBundledReferencesAndRendersImageBlocks() {
        val dir = tmp.newFolder("deck-1")
        val parsed = MarkdownParser().parse(card)

        val front = rewriteMediaReferences(parsed.front, dir, setOf("card-001.png"))
        val blocks = parseCardBlocks(front)

        assertEquals(
            listOf(
                CardBlock.Text("Wie heisst diese Person?"),
                CardBlock.Image(path = File(dir, "card-001.png").absolutePath, alt = "Portraet"),
            ),
            blocks,
        )
        assertEquals(listOf(CardBlock.Text("Zoë Müller")), parseCardBlocks(parsed.back))
    }

    @Test
    fun leavesMissingMediaReferencesUntouched() {
        val text = "![x](media/missing.png)"
        assertEquals(text, rewriteMediaReferences(text, tmp.root, emptySet()))
    }

    @Test
    fun tooManyEntriesAreRejected() {
        val dir = tmp.newFolder("staging")
        val tooMany = zip(
            "deck.json" to "{}".toByteArray(),
            *(0 until 10_001).flatMap { listOf("cards/card-$it.md" to "# q\n---\n# a".toByteArray()) }.toTypedArray(),
        )
        try {
            DeckPackageReader.read(ByteArrayInputStream(tooMany), dir)
            assertTrue("expected ImportException for too many entries", false)
        } catch (e: ImportException) {
            assertTrue(e.message!!.contains("more than"))
        }
    }

    @Test
    fun directoryEntriesCountTowardEntryLimit() {
        val archive = zip(
            "deck.json" to "{}".toByteArray(),
            "empty/one/" to ByteArray(0),
            "empty/two/" to ByteArray(0),
        )

        try {
            DeckPackageReader.read(
                ByteArrayInputStream(archive),
                tmp.newFolder("staging"),
                maxEntries = 2,
            )
            assertTrue("expected ImportException for too many entries", false)
        } catch (e: ImportException) {
            assertTrue(e.message!!.contains("more than 2 entries"))
        }
    }

    @Test
    fun directoryEntryPayloadCountsTowardTotalSize() {
        val archive = zip("bomb/" to ByteArray(2))

        try {
            DeckPackageReader.read(
                ByteArrayInputStream(archive),
                mediaDir = null,
                maxTotalBytes = 1,
            )
            assertTrue("expected ImportException for directory-entry payload", false)
        } catch (e: ImportException) {
            assertTrue(e.message!!.contains("zip-bomb guard"))
        }
    }

    @Test
    fun emptyDirectoriesAreAccepted() {
        val archive = zip("empty/" to ByteArray(0))

        val pkg = DeckPackageReader.read(ByteArrayInputStream(archive), mediaDir = null)

        assertNull(pkg.manifestJson)
        assertTrue(pkg.cards.isEmpty())
        assertTrue(pkg.mediaFiles.isEmpty())
    }

    @Test
    fun totalSizeGuardCountsAllBytes() {
        val dir = tmp.newFolder("staging")
        // Each media entry is under its own per-entry cap, but together they exceed
        // MAX_TOTAL_BYTES → the archive must be rejected as a zip bomb.
        val big = zip(
            "deck.json" to "{}".toByteArray(),
            "cards/card-001.md" to "q\n---\na".toByteArray(),
            // 11 entries × 20 MB ≈ 220 MB > MAX_TOTAL_BYTES (200 MB)
            *(0 until 11).flatMap { listOf("media/fill-$it.png" to ByteArray(20 * 1024 * 1024)) }.toTypedArray(),
        )
        try {
            DeckPackageReader.read(ByteArrayInputStream(big), dir)
            assertTrue("expected ImportException for total-size cap", false)
        } catch (e: ImportException) {
            assertTrue(e.message!!.contains("zip-bomb guard"))
        }
    }

    @Test
    fun readsFaceDeckWhenProvided() {
        val path = System.getenv("FACE_DECK") ?: return
        val dir = tmp.newFolder("face")
        val pkg = File(path).inputStream().use { DeckPackageReader.read(it, dir) }
        assertEquals(70, pkg.cards.size)
        assertEquals(70, pkg.mediaFiles.size)
        for (raw in pkg.cards) {
            val parsed = MarkdownParser().parse(raw)
            val image = parseCardBlocks(rewriteMediaReferences(parsed.front, dir, pkg.mediaFiles))
                .filterIsInstance<CardBlock.Image>().single()
            assertTrue(image.path, File(image.path).isFile)
            assertTrue(parsed.back.isNotBlank())
            assertNull(parseCardBlocks(parsed.back).firstOrNull { it is CardBlock.Image })
        }
    }

    @Test
    fun `oversized text archive rejected with clean error`() {
        val dir = tmp.newFolder("staging")
        // 26 card files of 1 MB each: every entry stays under the 1 MB per-entry
        // cap, but the cumulative text (26 MB) exceeds MAX_TEXT_BYTES (25 MB).
        val oneCard = "x".repeat(1024 * 1024)
        val entries = (1..26).map { "cards/card$it.md" to oneCard.toByteArray() }.toTypedArray()
        val archive = zip(*entries)
        try {
            DeckPackageReader.read(ByteArrayInputStream(archive), dir)
            assertTrue("expected ImportException for text-size guard", false)
        } catch (e: ImportException) {
            assertTrue(e.message!!.contains("Card text exceeds") || e.message!!.contains("text-size guard"))
        }
    }
}
