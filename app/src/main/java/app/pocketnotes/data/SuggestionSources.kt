package app.pocketnotes.data

import java.lang.Character.UnicodeScript

enum class Language(val code: String, val english: String, private val own: String?, private val script: UnicodeScript) {
    ENGLISH("en", "English", null, UnicodeScript.LATIN),
    BENGALI("bn", "Bengali", "বাংলা", UnicodeScript.BENGALI),
    GUJARATI("gu", "Gujarati", "ગુજરાતી", UnicodeScript.GUJARATI),
    HINDI("hi", "Hindi", "हिन्दी", UnicodeScript.DEVANAGARI),
    KANNADA("kn", "Kannada", "ಕನ್ನಡ", UnicodeScript.KANNADA),
    MALAYALAM("ml", "Malayalam", "മലയാളം", UnicodeScript.MALAYALAM),
    MARATHI("mr", "Marathi", "मराठी", UnicodeScript.DEVANAGARI),
    PUNJABI("pa", "Punjabi", "ਪੰਜਾਬੀ", UnicodeScript.GURMUKHI),
    TAMIL("ta", "Tamil", "தமிழ்", UnicodeScript.TAMIL),
    TELUGU("te", "Telugu", "తెలుగు", UnicodeScript.TELUGU);

    val label get() = listOfNotNull(english, own).joinToString(" · ")

    /** False when the text uses the letters of another language. English words are common in every one of them. */
    fun canRead(text: String): Boolean = text.codePoints().filter(Character::isLetter).allMatch {
        // Letters such as the "ª" belong to no script.
        UnicodeScript.of(it) in setOf(script, UnicodeScript.LATIN, UnicodeScript.COMMON, UnicodeScript.INHERITED)
    }
}

enum class Place(val label: String) {
    ANDHRA_PRADESH("Andhra Pradesh"),
    GUJARAT("Gujarat"),
    KARNATAKA("Karnataka"),
    KERALA("Kerala"),
    NORTH_EAST("North-East India"),
    TAMIL_NADU("Tamil Nadu"),
    TELANGANA("Telangana"),
    ELSEWHERE_IN_INDIA("Elsewhere in India"),
    OUTSIDE_INDIA("Outside India"),
}

/** A public feed the app reads directly. None of them needs an account or a key. */
data class SuggestionSource(
    val kind: LinkKind,
    val name: String,
    val url: String,
    val language: Language = Language.ENGLISH,
    /** Only for people who live there. Null suits everyone who knows the language. */
    val places: Set<Place>? = null,
    /** Leaves out items whose address has this in it, such as the videos in a feed of articles. */
    val skip: String? = null,
) {
    fun suits(languages: Set<Language>, place: Place?) = language in languages && (places == null || place in places)
}

private val india = Place.entries.toSet() - Place.OUTSIDE_INDIA
private val abroad = setOf(Place.OUTSIDE_INDIA)

/** Apple answers per country, so [country] is the two-letter code of the phone's region. */
fun suggestionSources(country: String): List<SuggestionSource> = articles + recipes + videos + podcasts(country.lowercase())

private val articles = listOf(
    newsMinute("andhra-pradesh", Place.ANDHRA_PRADESH),
    newsMinute("karnataka", Place.KARNATAKA),
    newsMinute("kerala", Place.KERALA),
    newsMinute("tamil-nadu", Place.TAMIL_NADU),
    newsMinute("telangana", Place.TELANGANA),
    article("DeshGujarat", "https://deshgujarat.com/feed/", places = setOf(Place.GUJARAT)),
    article("EastMojo", "https://www.eastmojo.com/feed/", places = setOf(Place.NORTH_EAST)),
    article("Mongabay India", "https://india.mongabay.com/feed/", places = india),
    article("Local Samosa", "https://www.localsamosa.com/rss", places = india),
    article("Aeon", "https://aeon.co/feed.rss", places = abroad, skip = "/videos/"),
    article("Smithsonian Magazine", "https://www.smithsonianmag.com/rss/latest_articles/", places = abroad),
    article("Quanta Magazine", "https://www.quantamagazine.org/feed/", places = abroad),
    bbc("bengali", Language.BENGALI),
    bbc("gujarati", Language.GUJARATI),
    bbc("hindi", Language.HINDI),
    bbc("marathi", Language.MARATHI),
    bbc("punjabi", Language.PUNJABI),
    bbc("tamil", Language.TAMIL),
    bbc("telugu", Language.TELUGU),
    article("Oneindia Kannada", "https://kannada.oneindia.com/rss/feeds/kannada-news-fb.xml", Language.KANNADA),
    article("Oneindia Malayalam", "https://malayalam.oneindia.com/rss/feeds/malayalam-news-fb.xml", Language.MALAYALAM),
)

private val recipes = listOf(
    recipe("Onmanorama", "https://www.onmanorama.com/topic/recipe/3/recipe.feeds.rss.xml", setOf(Place.KERALA)),
    recipe("Yummy Tummy", "https://www.yummytummyaarthi.com/feed/", setOf(Place.TAMIL_NADU)),
    recipe("Hebbar's Kitchen", "https://hebbarskitchen.com/feed/"),
    recipe("Dassana's Veg Recipes", "https://www.vegrecipesofindia.com/feed/"),
    recipe("Budget Bytes", "https://www.budgetbytes.com/feed/", abroad),
    youTube("Bong Eats Bangla", "UC5w9-0hO0ybzHC-E7DGtTdw", Language.BENGALI, LinkKind.RECIPE),
    youTube("Atanur Rannaghar", "UCT6uolGYpJ5NX_VlsaUdecA", Language.BENGALI, LinkKind.RECIPE),
    youTube("Food Mantra", "UCCqdGAOypTWShXoX18jnYTg", Language.GUJARATI, LinkKind.RECIPE),
    youTube("Kabita's Kitchen", "UCChqsCRFePrP2X897iQkyAA", Language.HINDI, LinkKind.RECIPE),
    youTube("NishaMadhulika", "UCgoxyzvouZM-tCgsYzrYtyg", Language.HINDI, LinkKind.RECIPE),
    youTube("Bhat'n' Bhat", "UCpV-YXzvk_8q_9IWQReFx-w", Language.KANNADA, LinkKind.RECIPE),
    youTube("Shaan Geo", "UCszuS_Rnu6qrynAx8RapcmA", Language.MALAYALAM, LinkKind.RECIPE),
    youTube("Mia Kitchen", "UCuLBML1ZqMKYLsze0HHwdDA", Language.MALAYALAM, LinkKind.RECIPE),
    youTube("MadhurasRecipe", "UCmbua9iiakRr6nuCXxxsKSQ", Language.MARATHI, LinkKind.RECIPE),
    youTube("Chef Deena's Kitchen", "UCAAXHT6P8enChyEwOXDevMA", Language.TAMIL, LinkKind.RECIPE),
    youTube("Vismai Food", "UCBSwcEOp0PMwhvE6FVjgITw", Language.TELUGU, LinkKind.RECIPE),
    youTube("Amma Chethi Vanta", "UCP2JIsLWvpPoS82e49YAAlw", Language.TELUGU, LinkKind.RECIPE),
)

private val videos = listOf(
    youTube("BBC News India", "UCF4QKhPMP1JybbkIJzIayww", Language.ENGLISH, places = india),
    youTube("Mongabay India", "UCjNWW1M8cVYsMnw3CeKcW4Q", Language.ENGLISH, places = india),
    youTube("Karl Rock", "UCtfXgNnA-QcxjHJjk5wXLFg", Language.ENGLISH, places = india),
    youTube(
        "The News Minute", "UCspQie3i29iIFbCgfGisO9Q", Language.ENGLISH,
        places = setOf(Place.ANDHRA_PRADESH, Place.KARNATAKA, Place.KERALA, Place.TAMIL_NADU, Place.TELANGANA),
    ),
    youTube("TED", "UCAuUUnT6oDeKwE6v1NGQxug", Language.ENGLISH, places = abroad),
    youTube("TED-Ed", "UCsooa4yRKGN_zEE8iknghZA", Language.ENGLISH, places = abroad),
    youTube("Veritasium", "UCHnyfMqiRRG1u-2MsSQLbXA", Language.ENGLISH, places = abroad),
    youTube("Kurzgesagt", "UCsXVk37bltHxD1rDPwtNM8Q", Language.ENGLISH, places = abroad),
    youTube("BBC News Bangla", "UChPD2BQ2dJ-w00klQQkc-Qg", Language.BENGALI),
    youTube("BBC News Gujarati", "UCYUPBf8y9ggcnpBxCKZteHA", Language.GUJARATI),
    youTube("BBC News Hindi", "UCN7B-QD0Qgn2boVH5Q0pOWg", Language.HINDI),
    youTube("DW Hindi", "UCc7pPNFBvIhI4iV7m8plJuA", Language.HINDI),
    youTube("Dr Bro", "UCIsSPTBMJXYL-JtVAr1DcFg", Language.KANNADA),
    youTube("Global Kannadiga", "UCiM71b1uwRZRFKb2nAi-lhA", Language.KANNADA),
    youTube("Safari", "UCfyulcK9tP84epquAb460UQ", Language.MALAYALAM),
    youTube("BBC News Marathi", "UC7pluR6rB5KZIbN2IxamzxQ", Language.MARATHI),
    youTube("BBC News Punjabi", "UCN5piaaZEZBfvFJLd_kBHnA", Language.PUNJABI),
    youTube("BBC News Tamil", "UCxD03AhBg9LWQuJfijnzhhQ", Language.TAMIL),
    youTube("Madan Gowri", "UCY6KjrDBN_tIRFT_QNqQbRQ", Language.TAMIL),
    youTube("DW Tamil", "UCRIrAXzyn11EzeLpEKhVDuQ", Language.TAMIL),
    youTube("BBC News Telugu", "UCiTCB-B_weEmwHk7ifNobQw", Language.TELUGU),
    youTube("Uma Telugu Traveller", "UC-elz6w4sbn_5LB37pJjTRA", Language.TELUGU),
    youTube("Telugu Traveller", "UCy1jB1SahuCXw56KPyjAZpw", Language.TELUGU),
)

/** India's own chart mixes languages without saying which, so people there get shows whose language is known. */
private fun podcasts(country: String) = listOf(
    SuggestionSource(
        LinkKind.PODCAST, "Apple Podcasts",
        "https://rss.marketingtools.apple.com/api/v2/$country/podcasts/top/25/podcast-episodes.json", places = abroad,
    ),
    shows(country, Language.ENGLISH, 1532901566, 1406730235, places = india), // Finshots Daily, 3 Things.
    shows(country, Language.HINDI, 1542452346, 1572421845), // The Ranveer Show, Suno Kahani.
    shows(country, Language.KANNADA, 1627976160, 1683786051), // Nayaka With Vinayaka, Sadhguru Kannada.
    shows(country, Language.MALAYALAM, 1554047942, 1207478137, 1675240936), // Truecopy THINK, Pahayan Talks, Dhanya Varma.
    shows(country, Language.TAMIL, 1539683250, 1525216883, 1516884539), // Tamil Audio Books, Idhayathin Kural, Vada Poche.
    shows(country, Language.TELUGU, 1666577596, 1692547837, 1683785727), // Raw Talks, Yaddanapudi novels, Sadhguru Telugu.
)

private fun article(name: String, url: String, language: Language = Language.ENGLISH, places: Set<Place>? = null, skip: String? = null) =
    SuggestionSource(LinkKind.ARTICLE, name, url, language, places, skip)

private fun newsMinute(section: String, place: Place) =
    article("The News Minute", "https://www.thenewsminute.com/api/v1/collections/$section.rss", places = setOf(place))

private fun bbc(service: String, language: Language) =
    article("BBC News ${language.english}", "https://feeds.bbci.co.uk/$service/rss.xml", language, skip = "/live/")

private fun recipe(name: String, url: String, places: Set<Place>? = null) = SuggestionSource(LinkKind.RECIPE, name, url, places = places)

private fun youTube(name: String, channel: String, language: Language, kind: LinkKind = LinkKind.VIDEO, places: Set<Place>? = null) =
    SuggestionSource(kind, name, "https://www.youtube.com/feeds/videos.xml?channel_id=$channel", language, places, skip = "/shorts/")

/** The newest episodes of these shows, by their numbers at Apple. */
private fun shows(country: String, language: Language, vararg ids: Long, places: Set<Place>? = null) = SuggestionSource(
    LinkKind.PODCAST, "Apple Podcasts",
    "https://itunes.apple.com/lookup?id=${ids.joinToString(",")}&entity=podcastEpisode&limit=5&country=$country", language, places,
)
