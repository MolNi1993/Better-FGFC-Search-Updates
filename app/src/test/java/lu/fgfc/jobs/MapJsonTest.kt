package lu.fgfc.jobs

import lu.fgfc.jobs.data.MapJson
import org.junit.Assert.assertEquals
import org.junit.Test

class MapJsonTest {

    @Test
    fun `round trips french and german values including quotes and newlines`() {
        val map = linkedMapOf(
            "Niveau d'études" to "Diplôme de fin d\u2019études",
            "Mit \"Anführungszeichen\"" to "Zeile 1\nZeile 2\tTab",
            "Backslash" to "C:\\temp"
        )
        assertEquals(map, MapJson.decode(MapJson.encode(map)))
    }

    @Test
    fun `handles empty and malformed input`() {
        assertEquals(emptyMap<String, String>(), MapJson.decode(null))
        assertEquals(emptyMap<String, String>(), MapJson.decode("{}"))
        assertEquals(emptyMap<String, String>(), MapJson.decode("kaputt"))
        assertEquals("{}", MapJson.encode(emptyMap()))
    }

    @Test
    fun `round trips warning lists`() {
        val list = listOf("Seite 1: Warnung mit Ümlaut", "Seite 2: \"zitiert\"")
        assertEquals(list, MapJson.decodeList(MapJson.encodeList(list)))
        assertEquals(emptyList<String>(), MapJson.decodeList("[]"))
    }
}
