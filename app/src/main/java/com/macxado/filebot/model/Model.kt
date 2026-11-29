package com.macxado.filebot.model

import com.macxado.filebot.R
import com.macxado.filebot.net.Presets
import com.macxado.filebot.ui.S
import org.json.JSONArray
import java.text.Normalizer
import java.util.Locale

// ================================================================ paths

fun nameOf(path: String?): String {
    if (path == null) return ""
    val i = path.lastIndexOf('/')
    return if (i >= 0 && i < path.length - 1) path.substring(i + 1) else path
}

fun parentOf(path: String?): String {
    if (path == null) return ""
    val i = path.lastIndexOf('/')
    return if (i > 0) path.substring(0, i) else "/"
}

fun humanSize(b: Long): String {
    if (b < 1024) return "$b B"
    var v = b.toDouble()
    val u = arrayOf("KB", "MB", "GB", "TB")
    var i = -1
    do { v /= 1024; i++ } while (v >= 1024 && i < u.size - 1)
    return String.format(Locale.getDefault(), if (v >= 100) "%.0f %s" else "%.1f %s", v, u[i])
}

/** Natural order (episode 2 before 10). */
val NATURAL = Comparator<String> { a, b ->
    val x = a.lowercase(Locale.ROOT)
    val y = b.lowercase(Locale.ROOT)
    var i = 0
    var j = 0
    while (i < x.length && j < y.length) {
        val c = x[i]
        val d = y[j]
        if (c.isDigit() && d.isDigit()) {
            val si = i
            val sj = j
            while (i < x.length && x[i].isDigit()) i++
            while (j < y.length && y[j].isDigit()) j++
            val nx = x.substring(si, i).replaceFirst(Regex("^0+(?=.)"), "")
            val ny = y.substring(sj, j).replaceFirst(Regex("^0+(?=.)"), "")
            if (nx.length != ny.length) return@Comparator nx.length - ny.length
            val cmp = nx.compareTo(ny)
            if (cmp != 0) return@Comparator cmp
        } else {
            if (c != d) return@Comparator c - d
            i++
            j++
        }
    }
    (x.length - i) - (y.length - j)
}

/** Characters not allowed in file names removed. */
fun safeName(s: String?): String = (s ?: "").replace(Regex("[\\\\/:*?\"<>|]"), "").replace(Regex("\\s+"), " ").trim()

// ================================================================ guessing from names

/** Title guessed from a release name: no episode code, quality, codec, year… */
fun guessTitle(path: String): String {
    var n = nameOf(path)
    n = n.replace(Regex("\\.(mkv|mp4|avi|m4v|ts|mov|wmv)$"), "")
    n = n.replace(Regex("[._]"), " ")
    n = n.replace(Regex("(?i)\\s*-?\\s*(temporada|season)\\s*\\d+.*$"), "")
    n = n.replace(Regex("(?i)\\b(S\\d{1,2}E\\d{1,3}|S\\d{1,2}|\\d{1,2}x\\d{2}|720p|1080p|2160p|4k|x264|x265|h264|h265|hevc|web-?dl|webrip|bluray|brrip|hdtv|multi|dual|castellano|spanish|esp)\\b.*$"), "")
    n = n.replace(Regex("\\s*[(\\[]?(19|20)\\d{2}[)\\]]?.*$"), "")
    return n.trim()
}

/** Movie or TV show? By configured destination or by name. */
fun guessMovie(path: String): Boolean {
    val m = Presets.of(true).root()
    val s = Presets.of(false).root()
    if (m != null && (path == m || path.startsWith("$m/"))) return true
    if (s != null && (path == s || path.startsWith("$s/"))) return false
    val n = nameOf(path).lowercase(Locale.ROOT)
    if (n.matches(Regex(".*(\\bs\\d{1,2}\\s?e\\d{1,3}|\\bs\\d{1,2}\\b|temporada|season|\\b\\d{1,2}x\\d{2}\\b|cap[ií]tulo|episod|\\bep\\s?\\d|\\bcomplet).*"))) return false
    return n.matches(Regex(".*\\b(19|20)\\d{2}\\b.*"))
}

/** Key to group loose episodes: show name without episode, quality, accents or symbols. */
fun seriesKey(path: String): String {
    val t = Normalizer.normalize(guessTitle(path).lowercase(Locale.ROOT), Normalizer.Form.NFD).replace(Regex("\\p{M}"), "")
    return t.replace(Regex("[^a-z0-9]"), "")
}

private val SEASON = Regex("(?i)(?:temporada|season)\\s*0*(\\d{1,2})|\\bs0*(\\d{1,2})(?:e\\d|\\b)")

/** Season number found in a path ("Season 2", "S02E05"…), or -1. */
fun guessSeason(path: String): Int =
    SEASON.findAll(path).lastOrNull()?.let { m -> (m.groups[1]?.value ?: m.groups[2]?.value)?.toInt() } ?: -1

// ================================================================ episodes

data class Ep(val season: Int, val episode: Int, val title: String = "", val airdate: String = "") {
    fun code(): String = String.format(Locale.ROOT, "S%02dE%02d", season, episode)
    /** Line like FileBot's episode list: "Show - 3x05 - Title". */
    fun line(show: String): String = show + " - " + season + "x" + String.format(Locale.ROOT, "%02d", episode) + if (title.isEmpty()) "" else " - $title"
}

object Eps {
    fun parse(a: JSONArray?): List<Ep> {
        if (a == null) return emptyList()
        val l = mutableListOf<Ep>()
        for (i in 0 until a.length()) {
            val o = a.optJSONObject(i) ?: continue
            val season = if (o.isNull("season")) 0 else o.optInt("season", 0)
            val ep = if (o.isNull("episode")) (if (o.isNull("special")) 0 else o.optInt("special", 0)) else o.optInt("episode", 0)
            if (ep > 0) l += Ep(season, ep, if (o.isNull("title")) "" else o.optString("title", ""), if (o.isNull("airdate")) "" else o.optString("airdate", ""))
        }
        return l.sortedWith(compareBy({ it.season }, { it.episode }))
    }

    /** Seasons in order, specials (0) last. */
    fun seasons(l: List<Ep>): List<Int> {
        val s = l.map { it.season }.distinct().sorted().toMutableList()
        if (s.size > 1 && s[0] == 0) { s.removeAt(0); s += 0 }
        return s
    }

    fun ofSeason(l: List<Ep>, season: Int) = l.filter { it.season == season }

    fun seasonLabel(s: Int) = if (s == 0) S.t(R.string.specials) else S.t(R.string.season_n, s)

    private val SXE = Regex("(?i)\\bs(\\d{1,2})[ ._-]?e(\\d{1,3})\\b|\\b(\\d{1,2})x(\\d{2,3})\\b")

    /** (season, episode) if the name already has it. */
    fun codeIn(name: String): Pair<Int, Int>? {
        val m = SXE.find(name) ?: return null
        return if (m.groups[1] != null) m.groupValues[1].toInt() to m.groupValues[2].toInt() else m.groupValues[3].toInt() to m.groupValues[4].toInt()
    }

    /** Result of pasting a list: show (if lines have it) and episodes in pasted order. */
    data class Pasted(val show: String?, val eps: List<Ep>)

    private val LINE = Regex("(?i)^\\s*(?:(.*?)\\s+-\\s+)?(?:s(\\d{1,2})\\s*e(\\d{1,3})|(\\d{1,2})x(\\d{1,3}))(?:\\s*[-.:]\\s*(.*?))?\\s*$")
    private val LINE2 = Regex("(?i)^(?:(.*?)\\s+-\\s+)?(?:s(\\d{1,2})\\s*e(\\d{1,3})|(\\d{1,2})x(\\d{1,3}))\\s+(.+)$")

    /** Reads lines like "Show - 3x05 - Title", "S03E05 - Title" or "3x05 Title" (FileBot episode list). */
    fun parseList(text: String?): Pasted {
        if (text == null) return Pasted(null, emptyList())
        var show: String? = null
        val eps = mutableListOf<Ep>()
        val seen = HashSet<String>()
        for (raw in text.split(Regex("\\r?\\n"))) {
            val l = raw.replace('\t', ' ').replace(Regex("^[\\s\\u2022*·\\-]+(?=\\S)"), "").trim()
            if (l.isEmpty()) continue
            val m = LINE.find(l) ?: LINE2.find(l) ?: continue
            val g = m.groups
            val season = (g[2]?.value ?: g[4]!!.value).toInt()
            val episode = (g[3]?.value ?: g[5]!!.value).toInt()
            if (!seen.add("${season}x$episode")) continue
            val sr = g[1]?.value?.trim()
            if (show == null && !sr.isNullOrEmpty()) show = sr
            eps += Ep(season, episode, g[6]?.value?.trim() ?: "")
        }
        return Pasted(show, eps)
    }
}

// ================================================================ naming templates

/** Built-in naming templates (FileBot formats relative to the destination folder). */
object Templates {
    val SERIES_NAMES = intArrayOf(R.string.tpl_plex_id, R.string.tpl_plex, R.string.tpl_jellyfin, R.string.tpl_kodi, R.string.tpl_sxe)
    val SERIES = arrayOf(
        "{ny} {'{tmdb-'+tmdbid+'}'}/Season {s.pad(2)}/{ny} - {s00e00} - {t}",
        "{ny}/Season {s.pad(2)}/{ny} - {s00e00} - {t}",
        "{ny} [tmdbid-{tmdbid}]/Season {s.pad(2)}/{ny} - {s00e00} - {t}",
        "{n}/Season {s}/{n} - {s00e00} - {t}",
        "{n}/{n} - {sxe} - {t}",
    )
    val MOVIE_NAMES = intArrayOf(R.string.tpl_plex_id, R.string.tpl_plex, R.string.tpl_jellyfin, R.string.tpl_kodi, R.string.tpl_simple)
    val MOVIES = arrayOf(
        "{ny} {'{tmdb-'+tmdbid+'}'}/{ny}{' - cd'+pi}{subt}",
        "{ny}/{ny}{' - cd'+pi}{subt}",
        "{ny} [tmdbid-{tmdbid}]/{ny}{' - part'+pi}{subt}",
        "{ny}/{ny}{' cd'+pi}{subt}",
        "{ny}{' CD'+pi}{subt}",
    )

    /** Readable example of a format (plain substitutions, no Groovy evaluation). */
    fun sample(f: String, movie: Boolean): String {
        val s = f.replace("{'{tmdb-'+tmdbid+'}'}", "{tmdb-" + (if (movie) "438631" else "54650") + "}")
            .replace(Regex("\\{'[^'{}]*'\\s*\\+\\s*pi\\}"), "")
            .replace("{subt}", "")
        if (movie) return s.replace("{ny}", "Dune (2021)").replace("{n}", "Dune").replace("{y}", "2021").replace("{tmdbid}", "438631")
        return s.replace("{ny}", "Power (2014)").replace("{n}", "Power").replace("{y}", "2014").replace("{tmdbid}", "54650")
            .replace("{'Season '+s}", "Season 3").replace("{s.pad(2)}", "03").replace("{e.pad(2)}", "05")
            .replace("{s}", "3").replace("{s00e00}", "S03E05").replace("{t}", "Title").replace("{sxe}", "3x05")
    }
}
