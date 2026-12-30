package com.qingyu.weather.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CityDisplayNameTest {

    private val ningxiang = City(
        id = "om:28.1987,112.9709",
        name = "宁乡",
        affiliation = "湖南 · 中国",
        lat = 28.1987,
        lon = 112.9709,
        locationKey = "om:28.1987,112.9709"
    )

    @Test
    fun normalize_trimsAndCollapsesWhitespace() {
        assertEquals("宁乡 老家", CityDisplayName.normalize("  宁乡\u3000老家\n"))
        assertEquals("My Home", CityDisplayName.normalize("\t My   Home \r\n"))
    }

    @Test
    fun validate_rejectsBlankAndOverlongNames() {
        assertEquals(CityNameError.EMPTY, CityDisplayName.validate(""))
        assertEquals(CityNameError.EMPTY, CityDisplayName.validate(" \u3000\n "))
        assertNull(CityDisplayName.validate("a".repeat(CityDisplayName.MAX_LENGTH)))
        assertEquals(CityNameError.TOO_LONG, CityDisplayName.validate("a".repeat(CityDisplayName.MAX_LENGTH + 1)))
        assertNull(CityDisplayName.validate("😀".repeat(CityDisplayName.MAX_LENGTH)))
        assertEquals(CityNameError.TOO_LONG, CityDisplayName.validate("😀".repeat(CityDisplayName.MAX_LENGTH + 1)))
    }

    @Test
    fun renamed_changesOnlyDisplayNameAndPreservesIdentity() {
        val renamed = requireNotNull(CityDisplayName.renamed(ningxiang, "  老家\u3000宁乡  "))
        assertEquals("老家 宁乡", renamed.name)
        assertEquals(ningxiang.id, renamed.id)
        assertEquals(ningxiang.affiliation, renamed.affiliation)
        assertEquals(ningxiang.lat, renamed.lat, 0.0)
        assertEquals(ningxiang.lon, renamed.lon, 0.0)
        assertEquals(ningxiang.locationKey, renamed.locationKey)

        val unchanged = CityDisplayName.renamed(ningxiang, " 宁乡 ")
        assertEquals(ningxiang, unchanged)
        assertNull(CityDisplayName.renamed(ningxiang, "   "))
        assertNull(CityDisplayName.renamed(ningxiang, "a".repeat(CityDisplayName.MAX_LENGTH + 1)))
    }

    @Test
    fun mergeForExisting_preservesCustomNameWhenReselectingSameCity() {
        val custom = ningxiang.copy(name = "老家")
        val freshSearch = ningxiang.copy(affiliation = "长沙 · 湖南 · 中国")
        val merged = CityDisplayName.mergeForExisting(custom, freshSearch)
        assertEquals("老家", merged.name)
        assertEquals("长沙 · 湖南 · 中国", merged.affiliation)
        assertEquals(custom.id, merged.id)

        val other = freshSearch.copy(id = "om:39.9075,116.3972", name = "北京")
        assertEquals(other, CityDisplayName.mergeForExisting(custom, other))
    }
}