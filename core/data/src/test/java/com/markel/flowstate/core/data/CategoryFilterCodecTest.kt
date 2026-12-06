package com.markel.flowstate.core.data

import com.markel.flowstate.core.data.CategoryFilterCodec.Persisted
import com.markel.flowstate.core.domain.Category
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

/**
 * Contract tests for the calendar category filter model and its persistence
 * encoding. These pin the rules that are easy to break silently:
 *
 *  - The filter ALWAYS shows at least one category: an empty selection is not
 *    representable ([CategoryFilter.Selected] requires a non-empty set).
 *  - Fresh installs and unknown values read as [CategoryFilter.All].
 *  - Ids are stored, not names, and corrupt values are ignored instead of
 *    failing the read; a stored empty selection heals into All.
 *  - Storing All drops the id set so stale ids can't resurface.
 */
class CategoryFilterCodecTest {

    // ── Invariant: at least one selected category ───────────────────────

    @Test
    fun `Selected rejects an empty id set`() {
        assertThrows(IllegalArgumentException::class.java) {
            CategoryFilter.Selected(emptySet())
        }
    }

    @Test
    fun `Selected accepts a single category`() {
        assertEquals(setOf(3), CategoryFilter.Selected(setOf(3)).ids)
    }

    // ── Encode ──────────────────────────────────────────────────────────

    @Test
    fun `encode All stores mode all and no ids`() {
        val persisted = CategoryFilterCodec.encode(CategoryFilter.All)

        assertEquals(Persisted(mode = "all", ids = null), persisted)
    }

    @Test
    fun `encode Selected stores mode selected and the ids as strings`() {
        val persisted = CategoryFilterCodec.encode(CategoryFilter.Selected(setOf(1, 7, 42)))

        assertEquals("selected", persisted.mode)
        assertEquals(setOf("1", "7", "42"), persisted.ids)
    }

    @Test
    fun `encode All does not carry ids`() {
        // A later explicit selection must not inherit stale ids from All.
        assertNull(CategoryFilterCodec.encode(CategoryFilter.All).ids)
    }

    // ── Decode: defaults and compatibility ──────────────────────────────

    @Test
    fun `decode with no stored values falls back to All`() {
        assertEquals(CategoryFilter.All, CategoryFilterCodec.decode(mode = null, ids = null))
    }

    @Test
    fun `decode with unknown mode falls back to All`() {
        assertEquals(CategoryFilter.All, CategoryFilterCodec.decode(mode = "whatever", ids = null))
        assertEquals(CategoryFilter.All, CategoryFilterCodec.decode(mode = "", ids = setOf("3")))
    }

    @Test
    fun `decode is case insensitive on the mode`() {
        assertEquals(
            CategoryFilter.Selected(setOf(5)),
            CategoryFilterCodec.decode(mode = "SELECTED", ids = setOf("5")),
        )
    }

    // ── Decode: explicit selections ─────────────────────────────────────

    @Test
    fun `decode selected restores the same ids`() {
        assertEquals(
            CategoryFilter.Selected(setOf(1, 7, 42)),
            CategoryFilterCodec.decode(mode = "selected", ids = setOf("1", "7", "42")),
        )
    }

    @Test
    fun `decode selected without usable ids heals into All`() {
        // An "empty selection" can't exist in the model; a stored one (legacy,
        // corrupted, or all its ids lost) reads as the default instead of
        // crashing the screen with an empty calendar.
        assertEquals(CategoryFilter.All, CategoryFilterCodec.decode(mode = "selected", ids = null))
        assertEquals(CategoryFilter.All, CategoryFilterCodec.decode(mode = "selected", ids = emptySet()))
        assertEquals(
            CategoryFilter.All,
            CategoryFilterCodec.decode(mode = "selected", ids = setOf("oops", "")),
        )
    }

    @Test
    fun `decode ignores non numeric ids instead of failing`() {
        assertEquals(
            CategoryFilter.Selected(setOf(2, 9)),
            CategoryFilterCodec.decode(mode = "selected", ids = setOf("2", "oops", "9", "")),
        )
    }

    @Test
    fun `decode keeps zero and negative ids as-is`() {
        // Not produced by the app today, but decoding must be total: any
        // numeric id survives the round trip and is trimmed by the consumer.
        assertEquals(
            CategoryFilter.Selected(setOf(0, -3)),
            CategoryFilterCodec.decode(mode = "selected", ids = setOf("0", "-3")),
        )
    }

    // ── Round trip ──────────────────────────────────────────────────────

    @Test
    fun `Selected survives an encode decode round trip`() {
        val original = CategoryFilter.Selected(setOf(Category.GENERAL_ID, 12, 31))

        val restored = CategoryFilterCodec
            .encode(original)
            .let { CategoryFilterCodec.decode(it.mode, it.ids) }

        assertEquals(original, restored)
    }

    @Test
    fun `All survives an encode decode round trip`() {
        val restored = CategoryFilterCodec
            .encode(CategoryFilter.All)
            .let { CategoryFilterCodec.decode(it.mode, it.ids) }

        assertEquals(CategoryFilter.All, restored)
    }
}
