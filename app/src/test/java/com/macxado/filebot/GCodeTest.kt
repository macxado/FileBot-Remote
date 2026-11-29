package com.macxado.filebot

import com.macxado.filebot.net.GCode
import com.macxado.filebot.net.Marker
import com.macxado.filebot.model.Eps
import com.macxado.filebot.legacy.GCode as J
import groovy.lang.GroovyShell
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.PrintStream
import java.nio.file.Files

class GCodeTest {
    private val prot = listOf("/HDD/Series", "/HDD/Peliculas")
    private val B = "/HDD"

    @Test fun sameAsJava() {
        val p = "[\"/HDD/a\",\"/HDD/b c\"]"
        assertEquals(J.PROBE, GCode.PROBE)
        assertEquals(J.DIAG, GCode.DIAG)
        assertEquals(J.search("Power", "tv", "es-ES"), GCode.search("Power", "tv", "es-ES"))
        assertEquals(J.search("Dune", "movie", "en-US"), GCode.search("Dune", "movie", "en-US"))
        assertEquals(J.details("[{\"db\":\"tv\",\"id\":1}]"), GCode.details("[{\"db\":\"tv\",\"id\":1}]"))
        assertEquals(J.listDir("/HDD/x", true), GCode.listDir("/HDD/x", true))
        assertEquals(J.listDir("/HDD/x", false), GCode.listDir("/HDD/x", false))
        assertEquals(J.delete(p, prot, B), GCode.delete(p, prot, B))
        assertEquals(J.transfer(p, "/HDD/d", true, prot, B), GCode.transfer(p, "/HDD/d", true, prot, B))
        assertEquals(J.transfer(p, "/HDD/d", false, prot, B), GCode.transfer(p, "/HDD/d", false, prot, B))
        assertEquals(J.mkdir("/HDD", "n", B), GCode.mkdir("/HDD", "n", B))
        assertEquals(J.info(p), GCode.info(p))
        assertEquals(J.cleanup(listOf("/HDD/x"), listOf("/HDD/y.mkv"), prot, B), GCode.cleanup(listOf("/HDD/x"), listOf("/HDD/y.mkv"), prot, B))
        assertEquals(J.listVideos("/HDD/x"), GCode.listVideos("/HDD/x"))
        assertEquals(J.rename("/HDD/x", "y", prot, B), GCode.rename("/HDD/x", "y", prot, B))
        assertEquals(J.episodes(8358, "Airdate", "es-ES"), GCode.episodes(8358, "Airdate", "es-ES"))
        assertEquals(J.applyPlan("[]", "move", B), GCode.applyPlan("[]", "move", B))
        assertEquals(J.renameMany("[]", prot, B), GCode.renameMany("[]", prot, B))
        assertEquals(J.revert("[]", prot, B), GCode.revert("[]", prot, B))
        assertEquals(J.writePlan("/tmp/p.json", "[]"), GCode.writePlan("/tmp/p.json", "[]"))
        assertEquals(J.wrap("x"), GCode.wrap("x"))
    }

    /** Every snippet must compile with Groovy 4 (the version FileBot 5.3 ships). */
    @Test fun compilesWithGroovy4() {
        val sh = GroovyShell()
        val p = "[\"/HDD/a\"]"
        listOf(GCode.PROBE, GCode.wrap(GCode.DIAG), GCode.wrap(GCode.search("q", "tv", "es-ES")), GCode.wrap(GCode.details("[]")),
            GCode.wrap(GCode.listDir("/x", true)), GCode.wrap(GCode.delete(p, prot, B)), GCode.wrap(GCode.transfer(p, "/d", false, prot, B)),
            GCode.wrap(GCode.mkdir("/x", "n", B)), GCode.wrap(GCode.info(p)), GCode.wrap(GCode.cleanup(listOf("/x"), listOf("/y"), prot, B)),
            GCode.wrap(GCode.listVideos("/x")), GCode.wrap(GCode.rename("/x", "y", prot, B)), GCode.wrap(GCode.episodes(1, "Airdate", "en")),
            GCode.wrap(GCode.applyPlan("[]", "test", B)), GCode.wrap(GCode.renameMany("[]", prot, B)), GCode.wrap(GCode.revert("[]", prot, B)),
            GCode.wrap(GCode.writePlan("/tmp/x", "[]"))).forEach { sh.parse(it) }
    }

    private fun run(code: String): String {
        val old = System.out
        val bo = ByteArrayOutputStream()
        System.setOut(PrintStream(bo, true, "UTF-8"))
        try { GroovyShell().evaluate(GCode.wrap(code)) } finally { System.setOut(old) }
        return Marker.raw(bo.toString("UTF-8"))!!
    }

    /** File operations on a temp tree with Groovy 4: move, undo, protected folders, no overwrite. */
    @Test fun fileOpsWithGroovy4() {
        val root = Files.createTempDirectory("hdd").toFile()
        val b = root.canonicalPath
        val dl = File(root, "dl/Show S1").apply { mkdirs() }
        File(dl, "e1.mkv").writeText("x")
        File(root, "Series").mkdirs()
        val pr = listOf("$b/Series", "$b/dl")
        val plan = "[{\"from\":\"$b/dl/Show S1/e1.mkv\",\"to\":\"$b/Series/Show/Season 01/Show - S01E01.mkv\"}]"
        assertTrue(run(GCode.applyPlan(plan, "move", b)).contains("\"ok\":true"))
        assertTrue(File(root, "Series/Show/Season 01/Show - S01E01.mkv").exists())
        assertTrue(run(GCode.revert(plan, pr, b)).contains("\"ok\":true"))
        assertTrue(File(dl, "e1.mkv").exists())
        assertTrue(!File(root, "Series/Show").exists() && File(root, "Series").exists())
        assertTrue(run(GCode.delete("[\"$b/Series\"]", pr, b)).contains("E:protected"))
        File(root, "dl/other").mkdirs()
        assertTrue(run(GCode.transfer("[\"$b/dl/Show S1\"]", "$b/dl/other", true, pr, b)).contains("\"ok\":true"))
        assertTrue(run(GCode.transfer("[\"$b/dl/Show S1\"]", "$b/dl/other", true, pr, b)).contains("E:exists"))
        assertTrue(run(GCode.delete("[\"$b/dl/other/Show S1\"]", pr, b)).contains("\"ok\":true"))
        root.deleteRecursively()
    }

    @Test fun markerAndEps() {
        val body = "-script\ng:...<<<JSON...\n<<<JSON\n{\"a\":1}\nJSON>>>\nDone"
        assertEquals("{\"a\":1}", Marker.raw(body))
        assertEquals(listOf("/a/x.mkv" to "/b/y.mkv"), Marker.testLines("[TEST] from [/a/x.mkv] to [/b/y.mkv]\n"))
        val p = Eps.parseList("Power - 3x05 - Uno\nS03E06 - Dos\nbasura\n3x07 Tres")
        assertEquals("Power", p.show)
        assertEquals(3, p.eps.size)
        assertEquals(5, p.eps[0].episode)
        assertEquals(3 to 5, Eps.codeIn("power.s03e05.1080p"))
    }
}
