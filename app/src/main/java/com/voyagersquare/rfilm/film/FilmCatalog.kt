package com.voyagersquare.rfilm.film

/**
 * Registry of all available analog film emulsions in R-Film.
 */
object FilmCatalog {
    val all: List<FilmProfile> = listOf(
        KodakTriX400.Profile,
        HarmanPhoenix200.Profile,
        LomoChromeMetropolis.Profile,
        LomographyPotsdamKino100.Profile,
        KodakEktar100.Profile,
        AgfaVista200.Profile,
        AdoxColorMission200.Profile,
        HarmanPhoenixII200.Profile,
        KodakColorPlus200.Profile,
        LomographyRedscaleXR.Profile,
        LomographyPeacockXPro200.Profile,
        KonoRekorder100_200.Profile,
        FujichromeVelvia50.Profile,
        SantaColor100.Profile,
        KodakEktachromeE100VS.Profile,
        KodakPortra800.Profile,
        LuckyC200.Profile,
        JchStreetPan400.Profile,
        Lucky400.Profile,
        FujichromeProvia100F.Profile
    )

    fun byId(id: String?): FilmProfile {
        return all.firstOrNull { it.id == id } ?: KodakTriX400.Profile
    }
}
