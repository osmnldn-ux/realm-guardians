package com.realmguardians.core.map

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Validates the real shipped data. Runs with the assets folder as working directory. */
class LevelFilesTest {
    private val repo = LevelRepository { File(it).readText(Charsets.UTF_8) }

    @Test
    fun everyLevelPassesDesignRules() {
        val all = ArrayList<String>()
        for (e in repo.index.entries) {
            val level = repo.level(e.id)
            assertEquals("file id must match index id", e.id, level.id)
            assertEquals("region must match index", e.regionId, level.regionId)
            all += LevelValidator.validate(level, repo.regions)
        }
        assertTrue(all.joinToString("\n"), all.isEmpty())
    }

    @Test
    fun everyRendererSpriteExistsInAtlas() {
        val atlas = File("gfx/game.atlas")
        assertTrue("run tools/artgen first", atlas.exists())
        val names = atlas.readLines().filter { it.isNotBlank() && !it.startsWith(" ") && !it.contains(':') }.toSet()
        val missing = ArrayList<String>()
        for (r in repo.regions.values) {
            for (n in listOf(r.groundRegion(), r.roadRegion(), r.liquidRegion())) if (n !in names) missing += n
            for (d in r.decor) if (r.decorRegion(d.name) !in names) missing += r.decorRegion(d.name)
        }
        for (n in listOf("common/pad", "common/pad_glow", "common/gate", "common/spawn", "common/pixel")) if (n !in names) missing += n
        assertTrue("missing atlas regions: $missing", missing.isEmpty())
    }
}
