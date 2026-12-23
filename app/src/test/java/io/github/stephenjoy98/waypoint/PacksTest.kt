package io.github.stephenjoy98.waypoint

import io.github.stephenjoy98.waypoint.pack.MapPack
import io.github.stephenjoy98.waypoint.pack.Projection
import io.github.stephenjoy98.waypoint.progress.Progress
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class PacksTest {
    private fun pack(id: String) = MapPack.parse(JSONObject(File("src/main/assets/packs/$id/pack.json").readText()))

    @Test
    fun gtaviMapProjectionMatchesTheSite() {
        // The Vice Regal Hotel (gtadb L1 of GTA VI) sits in zoom-8 tile 127.7032, 127.4276 on GTAVIMap.s map.
        val p = Projection.Tiles(8, 127.0, 127.0, -15872.0, 13312.0, 24576.0)
        val (u, v) = p.toWorld(1409.4, 2803.2)
        assertEquals((127 + 17281.4 / 24576) / 256, u, 1e-12)
        assertEquals((127 + 10508.8 / 24576) / 256, v, 1e-12)
        val (x, y) = p.fromWorld(u, v)
        assertEquals(1409.4, x, 1e-6)
        assertEquals(2803.2, y, 1e-6)
    }

    @Test
    fun gtadbProjectionIsTheWholeWorld() {
        val p = Projection.Square(16384.0, 16384.0, 32768.0)
        assertEquals(0.5 to 0.5, p.toWorld(0.0, 0.0))
        val (lng, lat) = p.toLngLat(-16384.0, 16384.0)
        assertEquals(-180.0, lng, 1e-9)
        assertEquals(85.0511, lat, 1e-3)
        val (lng2, lat2) = p.toLngLat(-1163.8, 3833.3)
        val (x, y) = p.fromLngLat(lng2, lat2)
        assertEquals(-1163.8, x, 1e-6)
        assertEquals(3833.3, y, 1e-6)
    }

    @Test
    fun bundledPacksParse() {
        val six = pack("gta6")
        assertEquals("GTA VI", six.short)
        assertEquals(2, six.layers.size)
        assertTrue(six.items.size > 2500)
        assertEquals(six.items.size, six.items.map { it.key }.toSet().size)
        assertTrue(six.collections.none { it.id == "gtadb_landmarks" })
        // GTABase: standout vehicles, one key per vehicle however many spots it has; car pictures as full URLs.
        val standouts = six.collection("gtabase_standout_vehicles")!!
        assertTrue(standouts.items.size > 250)
        assertTrue(standouts.total in 250 until standouts.items.size)
        val shared = standouts.items.first { it.checks.isNotEmpty() }
        assertTrue(!shared.hasChecklist)
        assertEquals(2, standouts.items.count { shared.keys.single() in it.keys }.coerceAtMost(2))
        // By type, then sub-type (GTABase's vehicle classes), each item once, and with a description.
        assertEquals("Cars", standouts.groups.first().name)
        assertEquals(listOf("Cars", "Motorcycles and bicycles", "Boats and aircraft"), standouts.groups.take(3).map { it.name })
        val cars = standouts.groups.first()
        assertTrue(cars.subgroups.any { it.name == "Muscle cars" } && cars.subgroups.any { it.name == "Pickup trucks" })
        assertEquals(standouts.items.size, standouts.groups.sumOf { it.items.size })
        assertEquals(cars.items.size, cars.subgroups.sumOf { it.items.size })
        assertEquals(listOf("Boats", "Planes", "Helicopters"), standouts.groups.first { it.name == "Boats and aircraft" }.subgroups.map { it.name })
        assertTrue(standouts.description!!.isNotBlank())

        // GTABase's other features: each in its section with its own icon; random events, side missions and fish
        // count once per kind (as GTABase counts them), the rest once per pin.
        val added = mapOf(
            "exploration" to listOf("gtabase_hidden_packages", "gtabase_easter_eggs", "gtabase_vice_city_portal"),
            "missions" to listOf("gtabase_side_missions", "gtabase_random_events"),
            "illegal_operations" to listOf("gtabase_gang_compounds"),
            "sports" to listOf("gtabase_fishing_spots"),
            "vehicles" to listOf("gtabase_car_meets"),
            "places" to listOf("gtabase_parking_garages", "gtabase_nightclubs"),
        )
        val names = mapOf("gtabase_parking_garages" to "Parking garages", "gtabase_random_events" to "Random events",
            "gtabase_vice_city_portal" to "Vice City portal")
        for ((id, name) in names) assertEquals(name, six.collection(id)!!.name)
        // Small categories GTABase has since emptied: in older packs only.
        val mayBeGone = setOf("gtabase_car_meets", "gtabase_gang_compounds")
        assertTrue(six.collections.none { it.items.isEmpty() })
        for ((section, ids) in added) for (id in ids) {
            val c = six.collection(id) ?: if (id in mayBeGone) continue else error("$id is missing")
            assertTrue(id, six.sections.first { it.id == section }.collections.any { it.id == id })
            assertTrue(id, c.items.isNotEmpty())
            assertTrue(id, c.blip != null && c.description!!.isNotBlank())
        }
        for (id in listOf("gtabase_side_missions", "gtabase_random_events", "gtabase_fishing_spots")) {
            val c = six.collection(id)!!
            assertTrue(id, c.total < c.items.size)
        }
        assertEquals(14, six.collection("gtabase_vice_city_portal")!!.items.size)
        assertEquals("Step 1: Badger R&D Tower", six.collection("gtabase_vice_city_portal")!!.sortedItems.first().title)
        // Yellow loot boxes: GTAVIMap's and GTABase's in one collection, most with GTABase's pictures.
        val boxes = six.collection("native_yellow_loot_boxes")!!
        assertTrue(boxes.items.count { six.pictureUrl(it)?.startsWith("https://www.gtabase.com/") == true } > boxes.items.size / 2)
        assertTrue(six.collection("native_doubloons")!!.description!!.contains("doubloons", ignoreCase = true))
        assertTrue(six.collection("native_doubloons")!!.groups.isEmpty())
        assertTrue(
            "Import your save" !in pack("gta5").collection("letter_scraps")!!.description!!)
        val infernus = six.collection("randy_vehicles")!!.items.first { it.title.contains("Infernus") }
        assertTrue(six.pictureUrl(infernus)!!.startsWith("https://www.gtabase.com/"))
        val flamingo = six.item("flamingo_001")!!
        assertEquals("native_cocaine_flamingos", flamingo.collectionId)
        assertEquals("https://map-tiles.b-cdn.net/media/gtavi/flamingo_001.webp", six.pictureUrl(flamingo))
        for (id in listOf("gta5", "gta4", "gta4-tlad", "gta4-tbogt")) {
            val p = pack(id)
            assertTrue(p.items.size > 150)
            assertTrue(p.collections.none { it.id == "gtadb_landmarks" })
            assertEquals(p.items.size, p.items.map { it.key }.toSet().size)
        }
    }

    /** The counts GTAIVMap and GTAVMap show in their sidebars: checklist entries, shared ones once. */
    @Test
    fun countsMatchTheSites() {
        fun counts(id: String) = pack(id).sections.associate { s -> s.id to s.collections.flatMapTo(HashSet()) { it.keys }.size }
        val iv = counts("gta4")
        assertEquals(264, iv["collectables"]); assertEquals(125, iv["activities"])
        assertEquals(91, iv["missions"]); assertEquals(37, iv["entertainment"])
        val tlad = counts("gta4-tlad")
        assertEquals(100, tlad["collectables"]); assertEquals(56, tlad["activities"])
        assertEquals(22, tlad["missions"]); assertEquals(14, tlad["entertainment"])
        val tbogt = counts("gta4-tbogt")
        assertEquals(100, tbogt["collectables"]); assertEquals(62, tbogt["activities"])
        assertEquals(26, tbogt["missions"]); assertEquals(25, tbogt["entertainment"])
        assertEquals(377, counts("gta5")["collectables"])
    }

    @Test
    fun checklistsTickByKey() {
        val five = pack("gta5")
        val tonya = five.items.first { it.checks.any { g -> g.entries.size == 3 } }
        assertEquals(3, tonya.keys.size)
        assertTrue(tonya.hasChecklist)
        assertEquals(2, tonya.found(tonya.keys.take(2).toSet()))
        assertTrue(!tonya.done(tonya.keys.take(2).toSet()))
        assertTrue(tonya.done(tonya.keys.toSet()))
        // A plain collectible counts itself.
        val scrap = five.collection("letter_scraps")!!.items.first()
        assertEquals(listOf(scrap.key), scrap.keys)
        assertTrue(!scrap.hasChecklist)
        assertEquals(50, five.collection("letter_scraps")!!.total)
        assertTrue(pack("gta4").collections.first { it.blip != null }.anchorBottom)
    }

    @Test
    fun mergeKeepsTheNewerChange() {
        val phone = mapOf("gta6" to mapOf("a" to 100L, "b" to -300L, "c" to 50L))
        val cloud = mapOf("gta6" to mapOf("a" to -200L, "b" to 250L, "d" to 70L), "gta5" to mapOf("x" to 1L))
        val merged = Progress.mergeMaps(phone, cloud)
        assertEquals(mapOf("a" to -200L, "b" to -300L, "c" to 50L, "d" to 70L), merged["gta6"])
        assertEquals(mapOf("x" to 1L), merged["gta5"])
    }

    @Test
    fun importsGtaviMapExport() {
        val file = """{"version":1,"exportedAt":"2026-12-13T00:00:00Z","storage":{"collected":["flamingo_001","nope","doubloon_7bdb3000"],"hidden_categories":[]}}"""
        val known = setOf("flamingo_001", "doubloon_7bdb3000")
        val imported = Progress.parseImport(file, { it.takeIf { k -> k in known } }, now = 5L)
        assertTrue(imported.fromGtaviMap)
        assertEquals(mapOf("flamingo_001" to 5L, "doubloon_7bdb3000" to 5L), imported.marks["gta6"])
        // Waypoint's own export reads back as it was written.
        val own = """{"app":"waypoint","version":1,"packs":{"gta4":{"gtadb_L1":9,"gtadb_L2":-4}}}"""
        assertEquals(mapOf("gtadb_L1" to 9L, "gtadb_L2" to -4L), Progress.parseImport(own, { null }).marks["gta4"])
    }

    @Test
    fun itemListsSortNaturally() {
        val names = listOf("Card 10", "card 2", "The Bridge", "Apple", "Card 1")
        val sorted = names.sortedWith { a, b -> io.github.stephenjoy98.waypoint.pack.naturalCompare(a.removePrefix("The "), b.removePrefix("The ")) }
        assertEquals(listOf("Apple", "The Bridge", "Card 1", "card 2", "Card 10"), sorted)
        val col = pack("gta6").collections.first { it.items.size > 5 }
        val titles = col.sortedItems.map { it.title.lowercase() }
        assertEquals(col.items.size, col.sortedItems.size)
        assertTrue(titles.first() <= titles.last() || titles.first().removePrefix("the ").first().isDigit())
    }

    @Test
    fun repeatedThingsListTheirOtherSpots() {
        val p = pack("gta6")
        val events = p.collection("gtabase_random_events")!!
        val item = events.items.first { p.spotsOf(it).size > 3 }
        val spots = p.spotsOf(item)
        // The open one first, then nearest first, all the same thing.
        assertEquals(item.key, spots.first().item.key)
        assertEquals(null, spots.first().direction)
        assertTrue(spots.drop(1).zipWithNext().all { (a, b) -> a.distance <= b.distance })
        assertTrue(spots.all { it.item.keys == item.keys })
        assertEquals(spots.size, events.items.count { it.keys == item.keys })
        // A thing at one spot, and a checklist sharing keys, have none.
        assertTrue(p.spotsOf(p.collection("gtabase_parking_garages")!!.items.first()).isEmpty())
        val gta5 = pack("gta5")
        gta5.items.filter { it.hasChecklist }.forEach { assertTrue(gta5.spotsOf(it).isEmpty()) }
        // The card says it counts once now; descriptions don't.
        assertTrue(p.items.none { it.description.orEmpty().contains("it counts once") || it.description.orEmpty().contains("turns up at one of") })
    }

    @Test
    fun spotDistanceAndDirection() {
        assertEquals("north", io.github.stephenjoy98.waypoint.pack.compass(0.0, 10.0))
        assertEquals("north-east", io.github.stephenjoy98.waypoint.pack.compass(10.0, 10.0))
        assertEquals("south-west", io.github.stephenjoy98.waypoint.pack.compass(-10.0, -9.0))
        assertEquals("west", io.github.stephenjoy98.waypoint.pack.compass(-10.0, 0.5))
        val p = pack("gta6")
        val item = p.items.first()
        val spot = io.github.stephenjoy98.waypoint.pack.Spot(item, 287.0, "north-east")
        assertEquals("290 m · north-east", spot.distanceText)
        assertEquals("1.4 km · south", io.github.stephenjoy98.waypoint.pack.Spot(item, 1440.0, "south").distanceText)
        assertEquals("5–7, 9", io.github.stephenjoy98.waypoint.ui.numberRanges(listOf(9, 6, 5, 7)))
        assertEquals("8", io.github.stephenjoy98.waypoint.ui.numberRanges(listOf(8)))
        assertEquals("5–7", io.github.stephenjoy98.waypoint.ui.spotLabel(listOf(6, 5, 7)))
        assertEquals("2, 9", io.github.stephenjoy98.waypoint.ui.spotLabel(listOf(9, 2)))
        assertEquals("4–9", io.github.stephenjoy98.waypoint.ui.spotLabel(listOf(4, 5, 6, 7, 8, 9)))
        assertEquals("2 +4", io.github.stephenjoy98.waypoint.ui.spotLabel(listOf(2, 4, 7, 11, 12)))
    }

    /** The bundled manifest.json lists every pack file with its checksum, as the data branch's does. */
    @Test
    fun bundledManifestMatchesThePacks() {
        val m = io.github.stephenjoy98.waypoint.pack.PackData.Manifest.parse(File("src/main/assets/packs/manifest.json").readText())
        assertEquals(io.github.stephenjoy98.waypoint.pack.PackData.SCHEMA, m.schema)
        val onDisk = File("src/main/assets/packs").walkTopDown().filter { it.isFile && (it.name == "pack.json" || it.name.endsWith(".png")) }
            .associate { "packs/" + it.relativeTo(File("src/main/assets/packs")).invariantSeparatorsPath to it }
        assertEquals(onDisk.keys, m.files.keys)
        for ((path, file) in onDisk) {
            assertEquals(path, m.files[path], io.github.stephenjoy98.waypoint.pack.PackData.sha256(file.readBytes()))
        }
        // Every pack's pictures are in it.
        for (id in listOf("gta6", "gta5", "gta4", "gta4-tlad", "gta4-tbogt")) {
            pack(id).collections.mapNotNull { it.blip }.forEach { assertTrue(it, it in m.files) }
        }
    }
}
