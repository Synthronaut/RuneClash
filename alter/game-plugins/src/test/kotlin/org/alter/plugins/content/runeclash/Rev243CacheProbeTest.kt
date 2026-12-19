package org.alter.plugins.content.runeclash

import dev.openrune.cache.CacheManager
import java.nio.file.Paths
import kotlin.test.Test

/** TEMPORARY read-only probe: can the vendored OpenRune filestore decode the rev 243 cache? */
class Rev243CacheProbeTest {
    @Test
    fun probe() {
        val path = Paths.get("../../upgrade/cache-243/cache")
        val out = StringBuilder()
        try {
            CacheManager.init(path, 243)
            out.appendLine("INIT_OK")
        } catch (t: Throwable) {
            out.appendLine("INIT_FAIL ${t::class.qualifiedName}: ${t.message}")
            t.stackTrace.take(12).forEach { out.appendLine("   at $it") }
        }
        runCatching {
            out.appendLine("COUNTS items=${CacheManager.itemSize()} npcs=${CacheManager.npcSize()} objects=${CacheManager.objectSize()} anims=${CacheManager.animSize()} enums=${CacheManager.enumSize()} varbits=${CacheManager.varbitSize()} structs=${CacheManager.structSize()}")
            val items = CacheManager.getItems()
            val npcs = CacheManager.getNpcs()
            val maxNamed = items.filter { it.value.name.isNotBlank() && it.value.name != "null" }.maxByOrNull { it.key }
            out.appendLine("HIGHEST_NAMED_ITEM ${maxNamed?.key}: ${maxNamed?.value?.name}")
            val itemNeedles = listOf("oathplate", "soulflame horn", "eye of ayak", "confliction gauntlets", "avernic treads", "earthbound tecpatl", "twinflame staff", "tumeken's shadow")
            for (needle in itemNeedles) {
                val hits = items.filter { it.value.name.lowercase().contains(needle) }.entries.take(4).joinToString { "${it.key}=${it.value.name}" }
                out.appendLine("ITEM[$needle] -> ${hits.ifEmpty { "NONE" }}")
            }
            val npcNeedles = listOf("yama", "doom of mokhaiotl", "royal titan", "branda", "eldric", "araxxor", "vorkath", "zulrah", "nex", "the leviathan")
            for (needle in npcNeedles) {
                val hits = npcs.filter { it.value.name.lowercase() == needle || it.value.name.lowercase().startsWith(needle) }.entries.take(3).joinToString { "${it.key}=${it.value.name}" }
                out.appendLine("NPC[$needle] -> ${hits.ifEmpty { "NONE" }}")
            }
            // Corruption heuristic: names with control/non-printable chars indicate opcode desync.
            val garbled = items.values.count { d -> d.name.any { it.code < 32 || it.code in 127..159 } } +
                npcs.values.count { d -> d.name.any { it.code < 32 || it.code in 127..159 } }
            out.appendLine("GARBLED_NAMES $garbled")
        }.onFailure { out.appendLine("QUERY_FAIL ${it::class.simpleName}: ${it.message}") }
        java.nio.file.Files.writeString(Paths.get("../../upgrade/probe-243.txt"), out.toString())
        println(out)
    }
}
