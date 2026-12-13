package fructus.sources

import fructus.model.Redistribution
import fructus.model.Source
import fructus.model.Terms

/** The sources fructus reads, with their terms as read on 2026-12-13 (see the README). */
object Sources {
    val fedH15 = Source(
        id = "fed-h15",
        title = "Federal Reserve Board, H.15 Selected Interest Rates",
        authors = listOf("Board of Governors of the Federal Reserve System"),
        url = "https://www.federalreserve.gov/releases/h15/",
        citation = "Board of Governors of the Federal Reserve System, H.15 Selected Interest Rates, retrieved via FRED (Federal Reserve Bank of St. Louis).",
        terms = Terms(
            license = "public-domain",
            terms_url = "https://www.federalreserve.gov/disclaimer.htm",
            summary = "Information on the Board's website is in the public domain and may be copied and distributed without permission; cite the Board.",
            redistribution = Redistribution.REDISTRIBUTION_PERMITTED_WITH_ATTRIBUTION,
            attribution = "Source: Board of Governors of the Federal Reserve System.",
        ),
    )

    val blsCpi = Source(
        id = "bls-cpi",
        title = "US Bureau of Labor Statistics, Consumer Price Index for All Urban Consumers (CPI-U), not seasonally adjusted",
        authors = listOf("US Bureau of Labor Statistics"),
        url = "https://www.bls.gov/cpi/",
        citation = "US Bureau of Labor Statistics, CPI-U, U.S. city average, all items, 1982-84=100 (CUUR0000SA0), retrieved via FRED (CPIAUCNS).",
        terms = Terms(
            license = "public-domain",
            terms_url = "https://www.bls.gov/opub/copyright-information.htm",
            summary = "A work of the US government, in the public domain; BLS asks to be credited.",
            redistribution = Redistribution.REDISTRIBUTION_PERMITTED_WITH_ATTRIBUTION,
            attribution = "Source: US Bureau of Labor Statistics.",
        ),
    )

    val datahubGold = Source(
        id = "datahub-gold-prices",
        title = "DataHub core/gold-prices: annual average gold price, USD per troy ounce",
        authors = listOf("DataHub (Datopian)"),
        url = "https://datahub.io/core/gold-prices",
        citation = "DataHub core/gold-prices, compiled from Timothy Green's historical gold price table (to 1959) and the World Bank Pink Sheet (from 1960).",
        terms = Terms(
            license = "ODC-PDDL-1.0",
            terms_url = "https://opendatacommons.org/licenses/pddl/1-0/",
            summary = "Public domain dedication.",
            redistribution = Redistribution.REDISTRIBUTION_PERMITTED,
            attribution = "Gold prices: DataHub core/gold-prices (Timothy Green; World Bank).",
        ),
    )

    /**
     * No license is stated. The author's usage page says "there are no strings attached"; the
     * inputs are vendor data. Permission was asked on 2026-12-13. Until it is given, the series
     * are built only under `~/.fructus/data`.
     */
    val damodaran = Source(
        id = "damodaran-histret",
        title = "Aswath Damodaran, Historical Returns on Stocks, Bonds and Bills: 1928 to the present",
        authors = listOf("Aswath Damodaran"),
        url = "https://pages.stern.nyu.edu/~adamodar/New_Home_Page/datafile/histretSP.html",
        citation = "Damodaran, A., Historical Returns on Stocks, Bonds and Bills, NYU Stern School of Business, updated each January.",
        terms = Terms(
            terms_url = "https://pages.stern.nyu.edu/~adamodar/New_Home_Page/datahistory.html",
            summary = "No license stated. The author's usage page: \"there are no strings attached\". Built from vendor data (\"Multiple data services\"). Permission requested 2026-12-13.",
            redistribution = Redistribution.REDISTRIBUTION_UNKNOWN,
            attribution = "Data: Aswath Damodaran, NYU Stern.",
        ),
    )

    val all = listOf(fedH15, blsCpi, datahubGold, damodaran)
}

/** True when a source's terms let its values be published in the repository. */
val Source.publishable: Boolean
    get() = terms?.redistribution in setOf(
        Redistribution.REDISTRIBUTION_PERMITTED,
        Redistribution.REDISTRIBUTION_PERMITTED_WITH_ATTRIBUTION,
    )
