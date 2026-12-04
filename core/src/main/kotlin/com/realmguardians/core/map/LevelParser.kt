package com.realmguardians.core.map

import com.realmguardians.core.util.JArr
import com.realmguardians.core.util.JsonError
import com.realmguardians.core.util.MiniJson

/** Parses level JSON. See README "Adding a level" for the format. */
object LevelParser {
    fun parse(text: String, fileName: String): LevelDef {
        val o = MiniJson.parseObject(text, fileName)
        val paths = o.arr("paths").map { i ->
            val p = o.arr("paths").obj(i)
            PathDef(p.str("id"), points(p.arr("points")), p.bool("flying", false))
        }
        if (paths.isEmpty()) throw JsonError("$fileName: needs at least one path")
        val gate = if (o.has("gate")) point(o.arr("gate")) else paths.first().points.last()
        return LevelDef(
            id = o.str("id"),
            nameKey = o.str("nameKey"),
            regionId = o.str("region"),
            width = o.int("width"),
            height = o.int("height"),
            startGold = o.int("startGold"),
            lives = o.int("lives", 20),
            seed = o.int("seed", 1),
            decorDensity = o.float("decorDensity", 0.18f),
            gate = gate,
            paths = paths,
            slots = points(o.arr("slots")),
            liquids = o.arrOrEmpty("liquids").map { i ->
                val r = o.arr("liquids").arr(i)
                LiquidRect(r.int(0), r.int(1), r.int(2), r.int(3))
            },
        )
    }

    private fun point(a: JArr) = GridPoint(a.int(0), a.int(1))
    private fun points(a: JArr) = a.map { point(a.arr(it)) }
}

/** Campaign order and region grouping, from assets/levels/index.json. */
class LevelIndex(val entries: List<Entry>) {
    class Entry(val id: String, val file: String, val regionId: String, val boss: Boolean)

    fun indexOf(id: String) = entries.indexOfFirst { it.id == id }

    companion object {
        fun parse(text: String): LevelIndex {
            val o = MiniJson.parseObject(text, "levels/index.json")
            val a = o.arr("levels")
            return LevelIndex(a.map { i ->
                val e = a.obj(i)
                Entry(e.str("id"), e.str("file"), e.str("region"), e.bool("boss", false))
            })
        }
    }
}

/**
 * Loads data through a file-reading function so the same code runs in the game
 * (Gdx.files.internal) and in plain JVM unit tests (java.io.File).
 */
class LevelRepository(private val readText: (String) -> String) {
    val regions: Map<String, RegionDef> by lazy { RegionDef.parseAll(readText("data/regions.json")) }
    val index: LevelIndex by lazy { LevelIndex.parse(readText("levels/index.json")) }

    private val cache = HashMap<String, LevelDef>()

    fun level(id: String): LevelDef = cache.getOrPut(id) {
        val entry = index.entries.firstOrNull { it.id == id } ?: throw JsonError("Unknown level '$id'")
        LevelParser.parse(readText("levels/${entry.file}"), entry.file)
    }

    fun region(id: String): RegionDef = regions[id] ?: throw JsonError("Unknown region '$id'")
}
