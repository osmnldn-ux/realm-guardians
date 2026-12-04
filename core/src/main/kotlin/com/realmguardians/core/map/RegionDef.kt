package com.realmguardians.core.map

import com.realmguardians.core.util.JObj
import com.realmguardians.core.util.MiniJson

/** A decoration sprite that can be scattered on free ground. */
class DecorDef(
    val name: String,
    val weight: Float,
    /** Small decor may sit next to roads; large decor (trees) keeps a 1-tile gap. */
    val small: Boolean,
)

/** Visual theme and scatter rules of a campaign region, from assets/data/regions.json. */
class RegionDef(
    val id: String,
    val nameKey: String,
    /** Background color behind the map, RGB hex like "3d6b2f". */
    val skyColor: String,
    val liquid: String,
    val decor: List<DecorDef>,
) {
    val totalDecorWeight: Float = decor.sumOf { it.weight.toDouble() }.toFloat()

    /** Atlas region names used by the renderer. */
    fun groundRegion() = "$id/ground"
    fun roadRegion() = "$id/road"
    fun liquidRegion() = "$id/liquid"
    fun decorRegion(name: String) = "$id/decor_$name"

    companion object {
        fun parseAll(text: String): Map<String, RegionDef> {
            val root = MiniJson.parseObject(text, "regions.json")
            val arr = root.arr("regions")
            val out = LinkedHashMap<String, RegionDef>()
            for (i in 0 until arr.size) {
                val r = parse(arr.obj(i))
                out[r.id] = r
            }
            return out
        }

        private fun parse(o: JObj): RegionDef {
            val decor = o.arr("decor").map { i ->
                val d = o.arr("decor").obj(i)
                DecorDef(d.str("name"), d.float("weight", 1f), d.bool("small", false))
            }
            return RegionDef(o.str("id"), o.str("nameKey"), o.str("skyColor"), o.str("liquid"), decor)
        }
    }
}
