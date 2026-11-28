package com.example.data

import kotlin.math.roundToInt

/**
 * Original fictional clubs and Ultimate Team player card catalog for KRAS FC.
 * All player names, clubs, and ratings (48..96) are 100% original fictional creations.
 */
object OriginalClubCatalog {

    val opponentClubs: List<OpponentClub> = listOf(
        OpponentClub(
            id = "neo_madrid",
            nameEn = "Neo Madrid CF",
            nameAr = "نيو مدريد",
            shortCode = "NMD",
            rating = 86,
            formation = Formation.F_433,
            kit = KitColors(0xFFF2F5FA, 0xFF1D4ED8, 0xFFE5EAF2, 0xFF00B894),
            starPlayer = "Mateo Valero"
        ),
        OpponentClub(
            id = "atlas_cairo",
            nameEn = "Atlas Cairo SC",
            nameAr = "أطلس القاهرة",
            shortCode = "ATC",
            rating = 81,
            formation = Formation.F_4231,
            kit = KitColors(0xFFE11D48, 0xFF111827, 0xFFFFFFFF, 0xFF38BDF8),
            starPlayer = "Tariq Mansour"
        ),
        OpponentClub(
            id = "zenith_milan",
            nameEn = "Zenith Milan",
            nameAr = "زينيث ميلان",
            shortCode = "ZML",
            rating = 84,
            formation = Formation.F_352,
            kit = KitColors(0xFF2563EB, 0xFF0B1120, 0xFF0B1120, 0xFFF59E0B),
            starPlayer = "Luca Bellini"
        ),
        OpponentClub(
            id = "crescent_riyadh",
            nameEn = "Crescent Riyadh",
            nameAr = "هلال الرياض",
            shortCode = "CRY",
            rating = 83,
            formation = Formation.F_433,
            kit = KitColors(0xFF0284C7, 0xFFE0F2FE, 0xFF0369A1, 0xFFFB7185),
            starPlayer = "Sami Al-Harbi"
        ),
        OpponentClub(
            id = "nord_munich",
            nameEn = "Nord Munich",
            nameAr = "نورد ميونخ",
            shortCode = "NMU",
            rating = 87,
            formation = Formation.F_4231,
            kit = KitColors(0xFFDC2626, 0xFFFFFFFF, 0xFFB91C1C, 0xFF14B8A6),
            starPlayer = "Lukas Brandtner"
        ),
        OpponentClub(
            id = "albion_united",
            nameEn = "Albion United",
            nameAr = "ألبيون يونايتد",
            shortCode = "ALB",
            rating = 82,
            formation = Formation.F_442,
            kit = KitColors(0xFFF59E0B, 0xFF1E293B, 0xFF1E293B, 0xFFA855F7),
            starPlayer = "Callum Mercer"
        ),
        OpponentClub(
            id = "aurora_paris",
            nameEn = "Aurora Paris",
            nameAr = "أورورا باريس",
            shortCode = "APR",
            rating = 85,
            formation = Formation.F_433,
            kit = KitColors(0xFF312E81, 0xFFEC4899, 0xFF1E1B4B, 0xFF22C55E),
            starPlayer = "Kylian Moreau"
        ),
        OpponentClub(
            id = "sol_barcelona",
            nameEn = "Sol Catalunya",
            nameAr = "سول كتالونيا",
            shortCode = "SOL",
            rating = 85,
            formation = Formation.F_433,
            kit = KitColors(0xFF991B1B, 0xFF1D4ED8, 0xFF1E3A8A, 0xFFFACC15),
            starPlayer = "Diego Soler"
        )
    )

    data class PlayerTemplate(
        val catalogId: String,
        val name: String,
        val nation: String,
        val clubTag: String,
        val position: PlayerPosition,
        val ovr: Int,
        val pace: Int,
        val shooting: Int,
        val passing: Int,
        val dribbling: Int,
        val defending: Int,
        val physical: Int,
        val jersey: Int
    ) {
        val rarity: CardRarity
            get() = when {
                ovr >= 88 -> CardRarity.ICON
                ovr >= 76 -> CardRarity.GOLD
                ovr >= 65 -> CardRarity.SILVER
                else -> CardRarity.BRONZE
            }

        val marketPrice: Int
            get() {
                val base = (ovr - 35).coerceAtLeast(10)
                return ((base * base) * rarity.priceMultiplier * 0.65f).roundToInt().coerceAtLeast(350)
            }

        fun toEntity(startingSlot: Int = -1): PlayerCardEntity = PlayerCardEntity(
            catalogId = catalogId,
            name = name,
            nationCode = nation,
            clubTag = clubTag,
            position = position.name,
            ovr = ovr,
            pace = pace,
            shooting = shooting,
            passing = passing,
            dribbling = dribbling,
            defending = defending,
            physical = physical,
            rarity = rarity.name,
            startingSlot = startingSlot,
            jerseyNumber = jersey
        )
    }

    val allPlayers: List<PlayerTemplate> = listOf(
        // --- KRAS FC STARTER SQUAD (11 Starters + 4 Reserves) ---
        PlayerTemplate("krs_gk_1", "Karim Haddad", "EGY", "KRS", PlayerPosition.GK, 76, 62, 54, 72, 66, 77, 78, 1),
        PlayerTemplate("krs_lb_1", "Tomas Silva", "POR", "KRS", PlayerPosition.LB, 74, 82, 58, 72, 74, 73, 72, 3),
        PlayerTemplate("krs_cb_1", "Omar Zaki", "MAR", "KRS", PlayerPosition.CB, 76, 72, 48, 66, 63, 79, 82, 4),
        PlayerTemplate("krs_cb_2", "Niklas Berg", "SWE", "KRS", PlayerPosition.CB, 75, 70, 50, 68, 62, 78, 80, 5),
        PlayerTemplate("krs_rb_1", "Riku Tanaka", "JPN", "KRS", PlayerPosition.RB, 75, 84, 60, 73, 76, 73, 71, 2),
        PlayerTemplate("krs_cdm_1", "Youssef Nabil", "KSA", "KRS", PlayerPosition.CDM, 77, 74, 66, 78, 75, 79, 81, 6),
        PlayerTemplate("krs_cm_1", "Marco Conti", "ITA", "KRS", PlayerPosition.CM, 78, 75, 72, 82, 80, 70, 73, 8),
        PlayerTemplate("krs_cm_2", "Julian Vance", "ENG", "KRS", PlayerPosition.CM, 76, 77, 71, 79, 78, 69, 74, 14),
        PlayerTemplate("krs_lw_1", "Rafik Benali", "ALG", "KRS", PlayerPosition.LW, 79, 87, 76, 77, 84, 44, 66, 11),
        PlayerTemplate("krs_st_1", "Viktor Krasnov", "CRO", "KRS", PlayerPosition.ST, 81, 83, 84, 74, 80, 42, 79, 9),
        PlayerTemplate("krs_rw_1", "Andre Costa", "BRA", "KRS", PlayerPosition.RW, 78, 86, 75, 76, 85, 43, 65, 7),
        // Starter bench
        PlayerTemplate("krs_res_1", "Faisal Al-Dawsari", "KSA", "KRS", PlayerPosition.CAM, 73, 78, 72, 76, 79, 48, 64, 10),
        PlayerTemplate("krs_res_2", "Dario Mendez", "ARG", "KRS", PlayerPosition.ST, 72, 79, 75, 67, 74, 40, 72, 19),
        PlayerTemplate("krs_res_3", "Samuel Osei", "GHA", "KRS", PlayerPosition.CB, 71, 74, 44, 61, 59, 74, 79, 15),
        PlayerTemplate("krs_res_4", "Liam Gallagher", "IRL", "KRS", PlayerPosition.GK, 68, 56, 48, 63, 58, 70, 71, 23),

        // --- MARKET & PACK POOL (Bronze 48..64, Silver 65..75, Gold 76..87, Icons 88..96) ---
        PlayerTemplate("mkt_01", "Zayd Al-Mansoor", "UAE", "CRY", PlayerPosition.RW, 84, 91, 81, 82, 88, 45, 70, 17),
        PlayerTemplate("mkt_02", "Mateo Valero", "ESP", "NMD", PlayerPosition.ST, 90, 89, 92, 84, 90, 44, 83, 9),
        PlayerTemplate("mkt_03", "Tariq Mansour", "EGY", "ATC", PlayerPosition.RW, 87, 92, 86, 83, 90, 48, 74, 11),
        PlayerTemplate("mkt_04", "Luca Bellini", "ITA", "ZML", PlayerPosition.CAM, 86, 82, 84, 90, 89, 58, 72, 10),
        PlayerTemplate("mkt_05", "Lukas Brandtner", "GER", "NMU", PlayerPosition.ST, 89, 85, 93, 81, 84, 46, 88, 9),
        PlayerTemplate("mkt_06", "Kylian Moreau", "FRA", "APR", PlayerPosition.LW, 92, 96, 90, 84, 94, 42, 79, 7),
        PlayerTemplate("mkt_07", "Diego Soler", "ESP", "SOL", PlayerPosition.CM, 88, 80, 81, 92, 90, 74, 76, 8),
        PlayerTemplate("mkt_08", "Sami Al-Harbi", "KSA", "CRY", PlayerPosition.CAM, 83, 86, 80, 85, 87, 50, 69, 10),
        PlayerTemplate("mkt_09", "Callum Mercer", "ENG", "ALB", PlayerPosition.CDM, 84, 78, 76, 85, 81, 86, 87, 6),
        PlayerTemplate("mkt_10", "Rafael Santoro", "BRA", "NMD", PlayerPosition.CB, 88, 82, 58, 77, 74, 90, 91, 4),
        PlayerTemplate("mkt_11", "Sven Lindholm", "NOR", "NMU", PlayerPosition.GK, 89, 70, 60, 84, 74, 90, 89, 1),
        PlayerTemplate("mkt_12", "Hassan El-Sharif", "MAR", "ATC", PlayerPosition.RB, 85, 92, 72, 81, 84, 82, 80, 2),
        PlayerTemplate("mkt_13", "enzo Ferretti", "ARG", "ZML", PlayerPosition.CM, 85, 81, 79, 88, 86, 77, 80, 8),
        PlayerTemplate("mkt_14", "Koji Watanabe", "JPN", "SOL", PlayerPosition.LM, 82, 89, 77, 81, 87, 52, 67, 18),
        PlayerTemplate("mkt_15", "Bastian Kruger", "GER", "NMU", PlayerPosition.CB, 86, 77, 54, 76, 70, 88, 90, 5),
        PlayerTemplate("mkt_16", "Thierry Laurent", "FRA", "APR", PlayerPosition.LB, 86, 91, 71, 82, 84, 83, 82, 3),
        PlayerTemplate("mkt_17", "Yasin Bouzid", "TUN", "ATC", PlayerPosition.CDM, 80, 76, 69, 81, 78, 82, 84, 6),
        PlayerTemplate("mkt_18", "Gabriel Rocha", "POR", "ALB", PlayerPosition.RM, 81, 87, 78, 80, 85, 51, 71, 20),
        PlayerTemplate("mkt_19", "Nasser Al-Qahtani", "KSA", "CRY", PlayerPosition.GK, 82, 66, 55, 76, 68, 83, 84, 1),
        PlayerTemplate("mkt_20", "Aleksandar Novak", "SRB", "ZML", PlayerPosition.ST, 83, 81, 86, 73, 78, 43, 87, 9),
        // Icons / Legends (91..96)
        PlayerTemplate("ico_01", "Zidane Al-Kras", "MAR", "ICN", PlayerPosition.CAM, 95, 89, 93, 97, 96, 72, 84, 10),
        PlayerTemplate("ico_02", "Vitoriano Rex", "BRA", "ICN", PlayerPosition.ST, 96, 95, 97, 88, 96, 48, 86, 9),
        PlayerTemplate("ico_03", "Paolo Valenti", "ITA", "ICN", PlayerPosition.CB, 94, 86, 66, 84, 82, 97, 95, 3),
        PlayerTemplate("ico_04", "Lev Korolev", "RUS", "ICN", PlayerPosition.GK, 94, 76, 64, 88, 78, 96, 93, 1),
        PlayerTemplate("ico_05", "Johan Veldman", "NED", "ICN", PlayerPosition.CM, 93, 88, 89, 95, 94, 79, 82, 14),
        // Silver & Bronze prospects (48..74)
        PlayerTemplate("sil_01", "Amir Khoury", "JOR", "CRY", PlayerPosition.LW, 74, 84, 70, 71, 78, 40, 62, 21),
        PlayerTemplate("sil_02", "Mateusz Kowal", "POL", "ALB", PlayerPosition.CB, 73, 69, 44, 62, 60, 76, 79, 24),
        PlayerTemplate("sil_03", "Diego Alvarez", "COL", "SOL", PlayerPosition.RB, 72, 83, 56, 69, 73, 70, 71, 22),
        PlayerTemplate("sil_04", "Ibrahim Diallo", "SEN", "APR", PlayerPosition.CDM, 74, 76, 60, 71, 70, 76, 81, 16),
        PlayerTemplate("sil_05", "Noah Lindqvist", "DEN", "NMU", PlayerPosition.ST, 71, 77, 74, 64, 70, 38, 75, 29),
        PlayerTemplate("sil_06", "Kareem Fouad", "EGY", "ATC", PlayerPosition.LB, 70, 81, 52, 67, 71, 69, 68, 12),
        PlayerTemplate("brz_01", "Javi Serrano", "ESP", "NMD", PlayerPosition.CM, 62, 65, 58, 66, 64, 57, 60, 31),
        PlayerTemplate("brz_02", "Bilal Mansouri", "ALG", "ATC", PlayerPosition.RW, 60, 74, 57, 58, 66, 36, 54, 34),
        PlayerTemplate("brz_03", "Benji Carter", "USA", "ALB", PlayerPosition.GK, 58, 48, 42, 54, 49, 60, 61, 30),
        PlayerTemplate("brz_04", "Moussa Traore", "MLI", "APR", PlayerPosition.CB, 56, 61, 38, 49, 48, 60, 66, 35),
        PlayerTemplate("brz_05", "Sami Darwish", "LBN", "CRY", PlayerPosition.ST, 52, 64, 56, 48, 55, 32, 54, 39),
        PlayerTemplate("brz_06", "Leo Navarro", "MEX", "SOL", PlayerPosition.CAM, 48, 56, 48, 52, 54, 35, 46, 40)
    )

    val starterCatalogIds: List<String> = listOf(
        "krs_gk_1", "krs_lb_1", "krs_cb_1", "krs_cb_2", "krs_rb_1",
        "krs_cm_1", "krs_cdm_1", "krs_cm_2", "krs_lw_1", "krs_st_1", "krs_rw_1"
    )

    val starterReserveIds: List<String> = listOf(
        "krs_res_1", "krs_res_2", "krs_res_3", "krs_res_4"
    )

    fun starterEntities(): List<PlayerCardEntity> {
        val list = mutableListOf<PlayerCardEntity>()
        starterCatalogIds.forEachIndexed { index, id ->
            allPlayers.first { it.catalogId == id }.let {
                list.add(it.toEntity(startingSlot = index))
            }
        }
        starterReserveIds.forEach { id ->
            allPlayers.first { it.catalogId == id }.let {
                list.add(it.toEntity(startingSlot = -1))
            }
        }
        return list
    }

    fun generateOpponentRoster(club: OpponentClub): List<PlayerCardEntity> {
        val base = club.rating
        val firstNames = listOf("Alex", "Carlos", "Marco", "Omar", "David", "Youssef", "Lukas", "Hugo", "Rafael", "Daniel", "Samir")
        val lastNames = listOf("Vega", "Silva", "Keller", "Nassar", "Rossi", "Diaz", "Bauer", "Costa", "Saeed", "Moreno", "Hadi")
        return club.formation.slots.mapIndexed { idx, slot ->
            val ovr = (base + ((idx % 3) - 1) * 2).coerceIn(60, 95)
            val name = if (idx == 9) club.starPlayer else "${firstNames[(idx + club.id.length) % firstNames.size]} ${lastNames[(idx * 2 + club.rating) % lastNames.size]}"
            val isGk = slot.position == PlayerPosition.GK
            val isDef = slot.position.roleGroup == PositionGroup.DEF
            val isFwd = slot.position.roleGroup == PositionGroup.FWD
            PlayerCardEntity(
                id = 1000L + idx,
                catalogId = "${club.id}_$idx",
                name = name,
                nationCode = club.shortCode,
                clubTag = club.shortCode,
                position = slot.position.name,
                ovr = ovr,
                pace = (ovr + if (isFwd) 5 else if (isGk) -14 else 0).coerceIn(45, 97),
                shooting = (ovr + if (isFwd) 6 else if (isDef || isGk) -20 else -3).coerceIn(40, 97),
                passing = (ovr + if (!isGk) 1 else -6).coerceIn(45, 96),
                dribbling = (ovr + if (isFwd) 4 else if (isGk) -14 else -2).coerceIn(45, 96),
                defending = (ovr + if (isDef || isGk) 4 else -26).coerceIn(35, 96),
                physical = (ovr + if (isDef) 4 else -2).coerceIn(50, 95),
                rarity = if (ovr >= 88) CardRarity.ICON.name else CardRarity.GOLD.name,
                startingSlot = idx,
                jerseyNumber = if (isGk) 1 else idx + 1
            )
        }
    }
}
