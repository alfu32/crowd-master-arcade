package com.crowdmasterarcade.model

/** How a troop type fights. Special classes are recruited through unit gates. */
enum class UnitClass(
    val healthFactor: Float,
    val damageFactor: Float,
    /** Volleys per volley of an ordinary trooper. */
    val rateFactor: Float,
    val pierce: Int,
    val splashRadius: Float,
    val rangeFactor: Float
) {
    TROOPER(1f, 1f, 1f, 0, 0f, 1f),
    MARKSMAN(2f, 4f, 1f, 3, 0f, 1.4f),
    GUNNER(3f, 1.5f, 3f, 0, 0f, 1f),
    SIEGE(5f, 8f, 0.35f, 0, 2.2f, 1.2f),
    CHAMPION(14f, 4f, 0.8f, 1, 0f, 1f),
    /** Flies over the column and hunts towers; only air defences can hurt it. */
    AIR(8f, 6f, 0.7f, 1, 1.4f, 1.3f)
}

/** Helpers that march with the column without fighting. */
enum class Support { MEDIC, PRIEST, SUPPLY }

enum class EmplacementKind { TOWER, REDOUBT, AIR_DEFENCE }

enum class BossRank { MINI, BIG, ULTRA }

/** A boss that is a building standing across the road: it shoots, and has to be shot down. */
enum class Structure { TOWER, TURRET, BUNKER, FORT, CITADEL }

/** Permanent upgrades offered by weapon gates. */
enum class WeaponPerk(val title: String) {
    EXPLOSIVE("Explosive rounds"),
    PIERCE("Piercing shots"),
    MULTISHOT("Multishot"),
    SHIELD("Shield wall")
}

enum class ProjectileStyle { SPEAR, ARROW, BOLT, BALL, TRACER, ENERGY }

enum class RoadStyle { DIRT, COBBLE, ASPHALT, PLATING }

enum class Season { SPRING, SUMMER, AUTUMN, WINTER;
    val title: String get() = name.lowercase().replaceFirstChar { it.uppercase() }

    companion object {
        fun parse(value: String): Season? = entries.firstOrNull { it.name.equals(value.trim(), ignoreCase = true) }
    }
}

enum class Flora { BROADLEAF, CYPRESS, PINE, CRYSTAL }

data class Rgb(val r: Float, val g: Float, val b: Float)

private fun rgb(hex: Int) = Rgb((hex shr 16 and 0xFF) / 255f, (hex shr 8 and 0xFF) / 255f, (hex and 0xFF) / 255f)

data class AgeTheme(
    val skyTop: Rgb,
    val horizon: Rgb,
    val ground: Rgb,
    val groundAccent: Rgb,
    val road: Rgb,
    val roadStyle: RoadStyle,
    val flora: Flora,
    val sunlight: Rgb
)

/** A unit model and the name shown on its gate. */
data class UnitKind(val key: String, val title: String)

enum class Age(
    val title: String,
    val theme: AgeTheme,
    val projectile: ProjectileStyle,
    private val trooper: String,
    private val enemy: String,
    private val marksman: String,
    private val gunner: String,
    private val siege: String,
    private val champion: String,
    val bosses: List<String>,
    val buildings: List<String>
) {
    ANCIENT(
        "Ancient Age", AgeTheme(rgb(0x4E8FD0), rgb(0xF2D9A6), rgb(0xC2A465), rgb(0x8E9A4C), rgb(0xA8845A), RoadStyle.DIRT, Flora.CYPRESS, rgb(0xFFF0D0)),
        ProjectileStyle.SPEAR, "spearman", "spearman", "slinger", "slinger", "slinger", "scout",
        listOf("scout", "spearman"), listOf("city", "barracks", "tower", "market", "farm", "library")
    ),
    CLASSICAL(
        "Classical Age", AgeTheme(rgb(0x3D86D8), rgb(0xCFE6F5), rgb(0x93A95A), rgb(0xD2C08A), rgb(0xB9AC92), RoadStyle.COBBLE, Flora.CYPRESS, rgb(0xFFF4DC)),
        ProjectileStyle.ARROW, "hoplite", "hoplite", "archer", "archer", "catapult", "cataphract",
        listOf("catapult", "cataphract"), listOf("temple", "city", "library", "market", "tower", "barracks")
    ),
    MEDIEVAL(
        "Medieval Age", AgeTheme(rgb(0x56749C), rgb(0xC3CCD6), rgb(0x5F7F3E), rgb(0x7E8F4C), rgb(0x86807A), RoadStyle.COBBLE, Flora.BROADLEAF, rgb(0xF2EEE4)),
        ProjectileStyle.BOLT, "pikeman", "pikeman", "crossbowman", "crossbowman", "trebuchet", "knight",
        listOf("trebuchet", "knight"), listOf("fort", "tower", "temple", "market", "city", "barracks")
    ),
    GUNPOWDER(
        "Gunpowder Age", AgeTheme(rgb(0x5A7FA8), rgb(0xEAD2B4), rgb(0x7D8A48), rgb(0x9C8656), rgb(0x8F7B64), RoadStyle.DIRT, Flora.BROADLEAF, rgb(0xFFE4C0)),
        ProjectileStyle.BALL, "musketeer", "arquebusier", "arquebusier", "hussar", "bombard", "cuirassier",
        listOf("bombard", "cuirassier"), listOf("fort", "city", "temple", "market", "tower", "barracks")
    ),
    ENLIGHTENMENT(
        "Age of Enlightenment", AgeTheme(rgb(0x4F93CF), rgb(0xDDE9EE), rgb(0x739B4E), rgb(0xA6B26A), rgb(0x9A958C), RoadStyle.COBBLE, Flora.BROADLEAF, rgb(0xFFF6E6)),
        ProjectileStyle.BALL, "fusilier", "fusilier", "ranger", "fusilier", "cannon", "lancer",
        listOf("cannon", "lancer"), listOf("bastion", "star_fort", "city@gunpowder", "library@gunpowder", "temple@gunpowder", "market@gunpowder")
    ),
    INDUSTRIAL(
        "Industrial Age", AgeTheme(rgb(0x6F7B89), rgb(0xD8C3A5), rgb(0x6E6E4A), rgb(0x7E6A50), rgb(0x55504C), RoadStyle.COBBLE, Flora.BROADLEAF, rgb(0xFFDFB0)),
        ProjectileStyle.TRACER, "rifleman", "rifleman", "anti_tank_rifleman", "machine_gunner", "field_gun", "cuirassier@gunpowder",
        listOf("cuirassier@gunpowder", "field_gun"), listOf("factory", "city", "barracks", "market", "bastion", "library")
    ),
    MODERN(
        "Modern Age", AgeTheme(rgb(0x3E86D4), rgb(0xC4DCEC), rgb(0x66894A), rgb(0x8C8A5A), rgb(0x3D4045), RoadStyle.ASPHALT, Flora.PINE, rgb(0xFFF6E8)),
        ProjectileStyle.TRACER, "infantry", "infantry", "infantry", "heavy_machine_gunner", "bazooka_team", "tank",
        listOf("tank", "tank"), listOf("factory", "city", "bunker", "barracks", "market", "library")
    ),
    INFORMATION(
        "Information Age", AgeTheme(rgb(0x2C5C9E), rgb(0xAFC9DE), rgb(0x57724E), rgb(0x6E7A64), rgb(0x34383F), RoadStyle.ASPHALT, Flora.PINE, rgb(0xF0F6FF)),
        ProjectileStyle.TRACER, "assault_infantry", "assault_infantry", "assault_infantry", "gun_drone", "missile_team", "main_battle_tank",
        listOf("main_battle_tank", "main_battle_tank"), listOf("city", "bunker@modern", "barracks@automation", "library@modern")
    ),
    AUTOMATION(
        "Automation Age", AgeTheme(rgb(0x23375F), rgb(0xE8A06C), rgb(0x4A5258), rgb(0x3E5F58), rgb(0x2B2F36), RoadStyle.PLATING, Flora.PINE, rgb(0xFFD6B0)),
        ProjectileStyle.TRACER, "combat_robot", "combat_robot", "combat_robot", "drone_fighter", "robot_tank", "robot_tank",
        listOf("robot_tank", "drone_fighter"), listOf("factory", "city", "bunker", "barracks")
    ),
    FUSION(
        "Fusion Age", AgeTheme(rgb(0x141A40), rgb(0x8A6FB8), rgb(0x2F3550), rgb(0x2E5A66), rgb(0x262A38), RoadStyle.PLATING, Flora.CRYSTAL, rgb(0xD8D0FF)),
        ProjectileStyle.ENERGY, "exo_trooper", "exo_trooper", "railgun_team", "pulse_gunner", "fusion_tank", "fusion_tank",
        listOf("fusion_tank", "railgun_team"), listOf("citadel", "fusion_plant")
    ),
    EXPANSION(
        "Age of Expansion", AgeTheme(rgb(0x0B1630), rgb(0x3F7F9A), rgb(0x5A4A55), rgb(0x6A5560), rgb(0x2A2E3A), RoadStyle.PLATING, Flora.CRYSTAL, rgb(0xCCE8FF)),
        ProjectileStyle.ENERGY, "beam_trooper", "beam_trooper", "beam_trooper", "space_frigate", "grav_tank", "grav_tank",
        listOf("grav_tank", "space_frigate"), listOf("citadel@fusion", "fusion_plant@fusion")
    ),
    STARFARING(
        "Starfaring Age", AgeTheme(rgb(0x05071A), rgb(0x4A2E6E), rgb(0x7A4A3A), rgb(0x5E3830), rgb(0x2C2A38), RoadStyle.PLATING, Flora.CRYSTAL, rgb(0xFFD0C0)),
        ProjectileStyle.ENERGY, "marine", "marine", "marine", "orbital_fighter", "grav_skimmer", "grav_skimmer",
        listOf("grav_skimmer", "orbital_fighter"), listOf("spaceport", "ground_battery")
    ),
    ABUNDANCE(
        "Age of Abundance", AgeTheme(rgb(0x3A6FD8), rgb(0xF4C6E0), rgb(0x3F8F78), rgb(0x57A88A), rgb(0xC9CDD8), RoadStyle.PLATING, Flora.CRYSTAL, rgb(0xFFF0FA)),
        ProjectileStyle.ENERGY, "shock_marine", "shock_marine", "shock_marine", "shock_marine", "space_cruiser", "space_cruiser",
        listOf("space_cruiser", "shock_marine"), emptyList()
    ),
    GALACTIC(
        "Galactic Age", AgeTheme(rgb(0x02030C), rgb(0x1E3A6E), rgb(0x1C2036), rgb(0x2A3458), rgb(0x181B2A), RoadStyle.PLATING, Flora.CRYSTAL, rgb(0xC8D8FF)),
        ProjectileStyle.ENERGY, "shock_marine", "shock_marine", "shock_marine", "shock_marine", "battleship", "battleship",
        listOf("battleship", "battleship"), emptyList()
    );

    /** Model key of a building; an entry may borrow one from another age as `name@age`. */
    fun buildingKey(building: String): String =
        if ('@' in building) "bld.$building" else "bld.$building@${name.lowercase()}"

    /** Model key of a unit, as the baked files are named; `name@age` names the file outright. */
    fun modelKey(unit: String): String = if ('@' in unit) "unit.$unit" else "unit.$unit@${unitAge(unit)}"

    fun unit(unitClass: UnitClass): UnitKind {
        val unit = when (unitClass) {
            UnitClass.TROOPER -> trooper
            UnitClass.MARKSMAN -> marksman
            UnitClass.GUNNER -> gunner
            UnitClass.SIEGE -> siege
            UnitClass.CHAMPION -> champion
            UnitClass.AIR -> aircraft ?: champion
        }
        return UnitKind(modelKey(unit), title(unit))
    }

    /** The age's flying unit; none before powered flight. */
    val aircraft: String?
        get() = when (this) {
            INDUSTRIAL -> "biplane"
            MODERN -> "fighter"
            INFORMATION -> "jet_fighter"
            AUTOMATION -> "drone_bomber"
            FUSION -> "interceptor"
            EXPANSION -> "space_frigate"
            STARFARING -> "orbital_fighter"
            ABUNDANCE, GALACTIC -> "space_cruiser"
            else -> null
        }

    /** What a strike charge calls in, as the age could have done it. */
    val strikeName: String
        get() = when (this) {
            ANCIENT -> "Arrow storm"
            CLASSICAL -> "Catapult volley"
            MEDIEVAL -> "Trebuchet volley"
            GUNPOWDER -> "Bombard salvo"
            ENLIGHTENMENT -> "Grand battery"
            INDUSTRIAL -> "Artillery barrage"
            MODERN, INFORMATION -> "Air strike"
            AUTOMATION -> "Drone strike"
            else -> "Orbital strike"
        }

    fun supportName(support: Support): String = when (support) {
        Support.MEDIC -> when {
            this <= MEDIEVAL -> "Healer"
            this <= AUTOMATION -> "Medic"
            else -> "Nanomedic"
        }
        Support.PRIEST -> if (this <= ENLIGHTENMENT) "Priest" else if (this <= MODERN) "Chaplain" else "Standard bearer"
        Support.SUPPLY -> when {
            this <= ENLIGHTENMENT -> "Supply wagon"
            this <= MODERN -> "Supply truck"
            else -> "Supply drone"
        }
    }

    fun supportKey(support: Support): String = when (support) {
        Support.MEDIC -> if (this < INDUSTRIAL) "unit.scholar@classical" else "unit.medic@industrial"
        Support.PRIEST -> if (this <= ENLIGHTENMENT) "unit.priest@classical" else "unit.citizen@any"
        Support.SUPPLY -> when (this) {
            ANCIENT -> "unit.merchant@ancient"
            CLASSICAL -> "unit.caravan@classical"
            MEDIEVAL, GUNPOWDER -> "unit.supply_wagon@medieval"
            ENLIGHTENMENT -> "unit.freight_wagon@enlightenment"
            INDUSTRIAL -> "unit.supply_truck@industrial"
            MODERN, INFORMATION -> "unit.lorry@modern"
            AUTOMATION, FUSION -> "unit.cargo_drone@automation"
            else -> "unit.space_freighter@starfaring"
        }
    }

    /** The model of an enemy strongpoint of this age. */
    fun emplacementKey(kind: EmplacementKind): String = when (kind) {
        EmplacementKind.TOWER -> when {
            this <= GUNPOWDER -> "bld.tower@${name.lowercase()}"
            this == ENLIGHTENMENT -> "bld.tower@gunpowder"
            this == INDUSTRIAL || this == MODERN -> "bld.tower@${name.lowercase()}"
            this <= AUTOMATION -> "bld.defence_turret@automation"
            else -> "unit.laser_battery@fusion"
        }
        EmplacementKind.REDOUBT -> when (this) {
            ANCIENT -> "bld.barracks@ancient"
            CLASSICAL -> "bld.barracks@classical"
            MEDIEVAL -> "bld.fort@medieval"
            GUNPOWDER -> "bld.fort@gunpowder"
            ENLIGHTENMENT -> "bld.star_fort@enlightenment"
            INDUSTRIAL -> "bld.bastion@industrial"
            MODERN -> "bld.bunker@modern"
            INFORMATION -> "bld.bunker@modern"
            AUTOMATION -> "bld.fortress@automation"
            FUSION, EXPANSION -> "bld.citadel@fusion"
            else -> "bld.ground_battery@starfaring"
        }
        EmplacementKind.AIR_DEFENCE -> when {
            this <= INDUSTRIAL -> "unit.field_gun@industrial"
            this == MODERN -> "unit.flak_gun@modern"
            this == INFORMATION -> "unit.missile_launcher@information"
            this == AUTOMATION -> "bld.defence_turret@automation"
            else -> "unit.laser_battery@fusion"
        }
    }

    /** The model of a building that bars the road. */
    fun structureKey(structure: Structure): String = when (structure) {
        Structure.TOWER -> emplacementKey(EmplacementKind.TOWER)
        Structure.TURRET -> when {
            this <= INDUSTRIAL -> emplacementKey(EmplacementKind.TOWER)
            this <= AUTOMATION -> "bld.defence_turret@automation"
            else -> "unit.laser_battery@fusion"
        }
        Structure.BUNKER -> emplacementKey(EmplacementKind.REDOUBT)
        Structure.FORT -> when (this) {
            INDUSTRIAL -> "bld.fort@industrial"
            MODERN, INFORMATION -> "bld.fort@modern"
            else -> emplacementKey(EmplacementKind.REDOUBT)
        }
        Structure.CITADEL -> when (this) {
            ANCIENT -> "bld.city@ancient"
            CLASSICAL -> "bld.city@classical"
            MEDIEVAL -> "bld.city@medieval"
            GUNPOWDER -> "bld.city@gunpowder"
            ENLIGHTENMENT -> "bld.star_fort@enlightenment"
            INDUSTRIAL -> "bld.star_fort@industrial"
            MODERN, INFORMATION -> "bld.fortress@modern"
            AUTOMATION -> "bld.star_fort@automation"
            FUSION, EXPANSION -> "bld.citadel@fusion"
            else -> "bld.ground_battery@starfaring"
        }
    }

    val enemyKey: String get() = modelKey(enemy)

    /** The last age has ships of its own and keeps the foot soldiers of the one before. */
    private fun unitAge(unit: String): String =
        if (unit == "shock_marine" || unit == "space_cruiser") ABUNDANCE.name.lowercase() else name.lowercase()

    private fun title(unit: String): String = unit.substringBefore('@').replace('_', ' ').replaceFirstChar { it.uppercase() }

    companion object {
        /** The age of a level that does not name one: the campaign spread evenly over the ages. */
        fun forLevel(levelNumber: Int, totalLevels: Int): Age {
            val total = totalLevels.coerceAtLeast(entries.size * 2)
            val index = ((levelNumber - 1).coerceAtLeast(0) * entries.size) / total
            return entries[index.coerceIn(0, entries.lastIndex)]
        }

        fun parse(value: String): Age? =
            entries.firstOrNull { it.name.equals(value.trim(), ignoreCase = true) }
    }
}
