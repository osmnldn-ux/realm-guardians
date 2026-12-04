// Builds every level with the real core code and writes the layers as JSON,
// so tools/artgen/render_preview.py can draw exactly what the game will draw.
import com.realmguardians.core.map.*
import java.io.File

fun main(args: Array<String>) {
    val outDir = File(args.getOrElse(0) { "../build/maps" }).apply { mkdirs() }
    val repo = LevelRepository { File(it).readText(Charsets.UTF_8) }
    for (e in repo.index.entries) {
        val level = repo.level(e.id)
        val region = repo.region(level.regionId)
        val errors = LevelValidator.validate(level, repo.regions)
        errors.forEach { println("  INVALID $it") }
        val m = MapBuilder.build(level, region)
        val sb = StringBuilder()
        sb.append("{\"id\":\"${level.id}\",\"region\":\"${region.id}\",\"width\":${m.width},\"height\":${m.height},")
        sb.append("\"ground\":${m.ground.joinToString(",", "[", "]")},")
        sb.append("\"road\":${m.road.joinToString(",", "[", "]")},")
        sb.append("\"liquid\":${m.liquid.joinToString(",", "[", "]")},")
        sb.append("\"decor\":[" + m.decor.joinToString(",") { "[${it.x},${it.y},\"${region.decor[it.decorIndex].name}\"]" } + "],")
        sb.append("\"slots\":[" + level.slots.joinToString(",") { "[${it.x},${it.y}]" } + "],")
        sb.append("\"gate\":[${level.gate.x},${level.gate.y}],")
        sb.append("\"spawns\":[" + m.spawnPoints().joinToString(",") { "[${it.x},${it.y}]" } + "],")
        sb.append("\"paths\":[" + level.paths.joinToString(",") { p ->
            val g = m.geometry.getValue(p.id)
            "{\"id\":\"${p.id}\",\"flying\":${p.flying},\"pts\":[" + (0 until g.count).joinToString(",") { "[${g.xs[it]},${g.ys[it]}]" } + "]}"
        } + "]}")
        File(outDir, "${level.id}.json").writeText(sb.toString())
        println("  built ${level.id}: ${m.width}x${m.height}, ${m.decor.size} decor, ${level.slots.size} slots, ${errors.size} errors")
    }
}
