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
     * No license is stated on the page. The author gave written permission on 2026-12-13 for what
     * was asked: the annual table, yearly returns only, with his name and a link to his page on
     * every series, refreshed from his page each January (he updates it on January 1).
     */
    val damodaran = Source(
        id = "damodaran-histret",
        title = "Aswath Damodaran, Historical Returns on Stocks, Bonds and Bills: 1928 to the present",
        authors = listOf("Aswath Damodaran"),
        url = "https://pages.stern.nyu.edu/~adamodar/New_Home_Page/datafile/histretSP.html",
        citation = "Damodaran, A., Historical Returns on Stocks, Bonds and Bills, NYU Stern School of Business, updated each January.",
        terms = Terms(
            terms_url = "https://pages.stern.nyu.edu/~adamodar/New_Home_Page/datahistory.html",
            summary = "Used with the author's written permission (email, 2026-12-13): the annual table, yearly returns only, with his name and a link to his page on every series, refreshed each January. No license is stated on the page; its inputs include vendor data (\"Multiple data services\").",
            redistribution = Redistribution.REDISTRIBUTION_PERMITTED_WITH_ATTRIBUTION,
            attribution = "Data: Aswath Damodaran, NYU Stern, used with permission: https://pages.stern.nyu.edu/~adamodar/New_Home_Page/datafile/histretSP.html",
        ),
    )

    /**
     * No license is stated. The files carry "Copyright Eugene F. Fama and Kenneth R. French" and
     * are built from CRSP (US) and Bloomberg (international) data. Permission was asked on
     * 2026-12-14. Until it is given, the series are built only under `~/.fructus/data`.
     */
    val french = Source(
        id = "french-data-library",
        title = "Kenneth R. French, Data Library (Fama/French factors and portfolios)",
        authors = listOf("Eugene F. Fama", "Kenneth R. French"),
        url = "https://mba.tuck.dartmouth.edu/pages/faculty/ken.french/data_library.html",
        citation = "Kenneth R. French Data Library, Tuck School of Business at Dartmouth; US files built from the CRSP database, international files from Bloomberg.",
        terms = Terms(
            terms_url = "https://mba.tuck.dartmouth.edu/pages/faculty/ken.french/data_library.html",
            summary = "No license stated; each file says \"Copyright Eugene F. Fama and Kenneth R. French\" and is built from vendor data (CRSP, Bloomberg). Permission requested 2026-12-14.",
            redistribution = Redistribution.REDISTRIBUTION_UNKNOWN,
            attribution = "Data: Kenneth R. French Data Library (Fama and French), Tuck School of Business at Dartmouth.",
        ),
    )

    /**
     * No license is stated. Part of the file is S&P index data, which is not the author's to
     * license. Permission was asked on 2026-12-14. Until it is given, the series are built only
     * under `~/.fructus/data`.
     */
    /**
     * Simba's backtesting spreadsheet, read from the user's own copy (bring your own): nothing is
     * downloaded, and the series stay on the user's machine.
     */
    val simba = Source(
        id = "simba-backtesting-spreadsheet",
        title = "Simba's backtesting spreadsheet (Bogleheads community workbook)",
        authors = listOf("Simba", "siamond", "Bogleheads contributors"),
        url = "https://www.bogleheads.org/wiki/Simba%27s_backtesting_spreadsheet",
        citation = "Simba's backtesting spreadsheet, Bogleheads forum and wiki; read from the user's own copy.",
        terms = Terms(
            terms_url = "https://www.bogleheads.org/wiki/Simba%27s_backtesting_spreadsheet",
            summary = "The workbook allows personal, non-commercial, educational use. Its returns are spliced from fund, index and research data under their own terms.",
            redistribution = Redistribution.REDISTRIBUTION_UNKNOWN,
            attribution = "Data: Simba's backtesting spreadsheet, Bogleheads.",
        ),
    )

    val shiller = Source(
        id = "shiller-ie-data",
        title = "Robert J. Shiller, Stock Market Data Used in \"Irrational Exuberance\" (ie_data.xls)",
        authors = listOf("Robert J. Shiller"),
        url = "https://shillerdata.com/",
        citation = "Shiller, R. J., Irrational Exuberance, Princeton University Press, 2000, 2005, 2015; monthly data updated at shillerdata.com.",
        terms = Terms(
            terms_url = "https://shillerdata.com/",
            summary = "No license stated. Built partly from S&P index data (S&P Dow Jones Indices). Permission requested 2026-12-14.",
            redistribution = Redistribution.REDISTRIBUTION_UNKNOWN,
            attribution = "Data: Robert J. Shiller, shillerdata.com.",
        ),
    )

    val all = listOf(fedH15, blsCpi, datahubGold, damodaran, french, shiller, simba)
}

/** True when a source's terms let its values be published in the repository. */
val Source.publishable: Boolean
    get() = terms?.redistribution in setOf(
        Redistribution.REDISTRIBUTION_PERMITTED,
        Redistribution.REDISTRIBUTION_PERMITTED_WITH_ATTRIBUTION,
    )
