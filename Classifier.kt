package com.amine.streamtv

object Classifier {
    const val OTHER_CAT = "Other"
    const val OTHER_COUNTRY = "International / Other"

    val categoryOrder = listOf(
        "Sports", "News", "Movies & Series", "Kids", "Music & Radio",
        "Documentary", "Religious", "Entertainment", OTHER_CAT
    )

    // Short terms (<=3 chars) must match a whole word; longer ones match word starts
    private fun rx(terms: String): List<Regex> =
        terms.split(",").map { it.trim().lowercase() }.filter { it.isNotEmpty() }.map { t ->
            val q = Regex.escape(t)
            when {
                t.any { it.code >= 128 } -> Regex(q)
                t.length <= 3 -> Regex("(?<![a-z0-9])$q(?![a-z0-9])")
                else -> Regex("(?<![a-z0-9])$q")
            }
        }

    private val cats: List<Pair<String, List<Regex>>> = listOf(
        "Sports" to rx("sport,football,soccer,bein,espn,eurosport,arryadia,dazn,nba,nfl,nhl,mlb,ufc,wwe,f1,formula 1,golf,tennis,boxing,racing,premier league,laliga,la liga,ligue 1,serie a,bundesliga,champions league,supersport,ريادة,رياضة,الرياضية"),
        "News" to rx("news,actualit,akhbar,cnn,bbc world,jazeera,france 24,euronews,bloomberg,cnbc,alarabiya,al arabiya,i24,أخبار,الإخبارية,الجزيرة,الحدث"),
        "Kids" to rx("kids,kid,cartoon,enfant,jeunesse,disney,nick,baby,toon,junior,children,boomerang,cbeebies,gulli,tiji,أطفال,سبيس تون"),
        "Religious" to rx("quran,quraan,koran,islam,religio,sunna,makkah,mecca,madina,iqraa,church,christian,bible,قرآن,القرآن,السنة,مكة,اقرأ"),
        "Documentary" to rx("documentary,docu,discovery,national geographic,nat geo,history,animal planet,science,nature,planète,planete,وثائقي,وثائقية"),
        "Music & Radio" to rx("music,musique,mtv,hits,radio,fm,melody,mazzika,أغاني,موسيقى"),
        "Movies & Series" to rx("movie,cinema,cine,film,vod,series,série,serie,hbo,drama,أفلام,مسلسلات,سينما,فيلم"),
        "Entertainment" to rx("entertainment,general,divertissement,variety,lifestyle,comedy,reality,ترفيه,منوعات")
    )

    private fun catOf(t: String): String? {
        val l = t.lowercase()
        return cats.firstOrNull { (_, rs) -> rs.any { it.containsMatchIn(l) } }?.first
    }

    fun category(group: String, name: String): String =
        catOf(group) ?: catOf(name) ?: OTHER_CAT

    // ---- Countries ----
    private class Country(val code: String, val name: String, val kw: List<Regex>)

    private val table = """
MA|Morocco|maroc,morocco,المغرب,2m,medi1,al aoula,arryadia
DZ|Algeria|algeri,algérie,الجزائر
TN|Tunisia|tunisi,tunisie,تونس,wataniya
EG|Egypt|egypt,egypte,مصر
SA|Saudi Arabia|saudi,السعودية,saudia
AE|UAE|emirates,uae,الإمارات,dubai,abu dhabi
QA|Qatar|qatar,قطر
KW|Kuwait|kuwait,الكويت
LB|Lebanon|lebanon,liban,لبنان
JO|Jordan|jordan,jordanie,الأردن
IQ|Iraq|iraq,irak,العراق
SY|Syria|syria,syrie,سوريا
PS|Palestine|palestin,فلسطين
LY|Libya|libya,libye,ليبيا
SD|Sudan|sudan,soudan,السودان
OM|Oman|oman,عمان
BH|Bahrain|bahrain,bahreïn,البحرين
YE|Yemen|yemen,yémen,اليمن
FR|France|france,français,french
ES|Spain|spain,españa,espagne,spanish
PT|Portugal|portugal,portuguese
IT|Italy|italy,italia,italie,italian
DE|Germany|german,deutsch,allemagne
GB|United Kingdom|united kingdom,britain,british,england,scotland,uk
IE|Ireland|ireland,irlande
NL|Netherlands|netherlands,dutch,nederland,pays-bas
BE|Belgium|belgium,belgique
CH|Switzerland|switzerland,suisse,swiss
AT|Austria|austria,autriche
TR|Turkey|turkey,turkiye,türkiye,turquie,turk
GR|Greece|greece,grèce,greek
RU|Russia|russia,russie,russian
UA|Ukraine|ukrain
PL|Poland|poland,polska,pologne
RO|Romania|romania,roumanie
US|United States|usa,united states,america
CA|Canada|canada,canadian
MX|Mexico|mexico,méxico,mexique
BR|Brazil|brazil,brasil,brésil
ARG|Argentina|argentina
CO|Colombia|colombia
CL|Chile|chile
PE|Peru|peru,perú
IN|India|india,indian,hindi
PK|Pakistan|pakistan
BD|Bangladesh|bangladesh
IR|Iran|iran,persian
CN|China|china,chine,chinese
JP|Japan|japan,japon
KR|South Korea|korea,corée
ID|Indonesia|indonesia
MY|Malaysia|malaysia
TH|Thailand|thailand,thai
PH|Philippines|philippines,pinoy
VN|Vietnam|vietnam
NG|Nigeria|nigeria
ZA|South Africa|south africa,afrique du sud
KE|Kenya|kenya
SN|Senegal|senegal,sénégal
CI|Ivory Coast|ivory coast,côte d'ivoire
AL|Albania|albania,albanie,shqip
SE|Sweden|sweden,suède,swedish
NO|Norway|norway,norvège
DK|Denmark|denmark,danemark
FI|Finland|finland,finlande
CZ|Czechia|czech,tchèque
HU|Hungary|hungary,hongrie
RS|Serbia|serbia,serbie
HR|Croatia|croatia,croatie
BG|Bulgaria|bulgaria,bulgarie
ARAB|Arabic|arabic,arabe,عربي,arab
"""

    private val countries: List<Country> = table.lines().map { it.trim() }.filter { it.isNotEmpty() }.map { line ->
        val p = line.split("|")
        Country(p[0], p[1], rx(p[2]))
    }
    private val byCode = countries.associateBy { it.code }
    private val alias = mapOf("UK" to "GB", "USA" to "US", "KSA" to "SA", "UAE" to "AE", "AR" to "ARAB", "ARB" to "ARAB")
    private val prefixRe = Regex("^[\\s|\\[(]*([A-Za-z]{2,3})\\s*[|:\\])\\-]")
    private val idSuffixRe = Regex("\\.([a-z]{2})(@.*)?$")

    private fun byPrefix(t: String): String? {
        val m = prefixRe.find(t) ?: return null
        val c = m.groupValues[1].uppercase()
        val code = alias[c] ?: c
        return if (byCode.containsKey(code)) code else null
    }

    private fun byKeyword(t: String): String? {
        val l = t.lowercase()
        return countries.firstOrNull { c -> c.kw.any { it.containsMatchIn(l) } }?.code
    }

    private fun byIdSuffix(id: String): String? {
        val m = idSuffixRe.find(id.lowercase()) ?: return null
        val c = m.groupValues[1].uppercase()
        val code = alias[c] ?: c
        return if (byCode.containsKey(code)) code else null
    }

    private fun label(code: String): String {
        val c = byCode[code] ?: return code
        val flag = when {
            code.length == 2 -> buildString { for (ch in code) appendCodePoint(0x1F1E6 + (ch - 'A')) } + " "
            code == "ARAB" -> "🌍 "
            else -> ""
        }
        return flag + c.name
    }

    fun country(group: String, name: String, tvgCountry: String, tvgId: String): String {
        var code: String? = null
        val tc = tvgCountry.split(';', ',', '|').firstOrNull()?.trim().orEmpty()
        if (tc.isNotEmpty()) {
            val u = tc.uppercase()
            val c = alias[u] ?: u
            code = if (byCode.containsKey(c)) c else byKeyword(tc)
        }
        code = code ?: byPrefix(group) ?: byKeyword(group) ?: byPrefix(name) ?: byIdSuffix(tvgId) ?: byKeyword(name)
        return code?.let { label(it) } ?: OTHER_COUNTRY
    }
}
