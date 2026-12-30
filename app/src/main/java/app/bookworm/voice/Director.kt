package app.bookworm.voice

/** One sound in a sentence: the letter at which it is to be heard, which one, and how loud. */
data class Hit(val at: Int, val sound: String, val gain: Float = 1f)

/** What is to be heard with a sentence: what goes on behind it ([bed], null for silence), and what happens in it. */
data class Scene(val bed: String?, val hits: List<Hit>)

/**
 * Reads a book the way a sound maker would, sentence by sentence, and says what is to be heard. It would rather leave a sound out
 * than play one that did not happen: what is said, wished, denied, remembered or compared makes no sound. Who laughs or
 * weeps is told by the words round it, see [Who]; where they do not tell, nobody is heard.
 */
class Director {
    private var bed: String? = null; private var left = 0; private var quoted = false; private val signs = HashMap<String, Int>(); private val last = HashMap<String, Int>(); private var count = 0

    /** Another chapter: whatever was going on is over. */
    fun fresh() { bed = null; left = 0; quoted = false; signs.clear() }

    /** The next sentence of the book. [apart] when it begins a paragraph. */
    fun hear(sentence: String, apart: Boolean = false): Scene {
        count++; if (apart) quoted = false
        val told = unsaid(sentence); val low = told.lowercase(); val hits = ArrayList<Hit>()
        if (left > 0 && --left == 0) bed = null
        for (r in ENDS) if (bed in r.beds && r.at.containsMatchIn(low)) { bed = null; left = 0; signs.clear() }
        var where = -1; for (r in ALL_BEDS) for (m in r.at.findAll(low)) if (m.range.first > where && real(low, m.range)) { where = m.range.first; bed = r.sound; left = LASTS }
        // a place may also show itself bit by bit: a sail here, a mast there, and we are at sea
        for (r in ALL_SIGNS) { val m = r.at.findAll(low).filter { real(low, it.range) }.map { it.value }.toSet().size; if (m == 0) continue
            if (r.sound == bed) { left = LASTS; continue }; val before = signs[r.sound]; signs[r.sound] = count; if (where < 0 && (m > 1 || before != null && count - before <= CLOSE)) { bed = r.sound; left = LASTS; signs.clear() } }
        for (r in ALL_HITS) { val m = r.at.findAll(low).firstOrNull { real(low, it.range) } ?: continue; val sound = if (r.sound.endsWith("*")) Who.sound(r.sound, low, m.range.first) ?: continue else r.sound; if (count - (last[sound] ?: -99) < r.every || hits.any { it.sound == sound || kotlin.math.abs(it.at - m.range.first) < 12 }) continue; hits += Hit(m.range.first, sound, r.gain) }
        val keep = hits.sortedBy { it.at }.take(3); keep.forEach { last[it.sound] = count }
        return Scene(bed, keep)
    }

    /** The sentence with what people say in it blanked out, so that every letter keeps its place. */
    private fun unsaid(s: String): String {
        val b = StringBuilder(s.length); for (i in s.indices) {
            val c = s[i]; val next = s.getOrNull(i + 1); val back = s.getOrNull(i - 1)
            when {
                c == '\u201C' || c == '\u00AB' -> { quoted = true; b.append(' ') }
                c == '\u201D' || c == '\u00BB' -> { quoted = false; b.append(' ') }
                c == '"' -> { quoted = !quoted; b.append(' ') }
                c == '\u2018' && next?.isLetter() == true && (back == null || !back.isLetter()) && s.indexOf('\u2019', i).let { it < 0 || it > i + 3 } -> { quoted = true; b.append(' ') }
                c == '\u2019' && quoted && back != null && back in ",.!?\u2014\u2026" -> { quoted = false; b.append(' ') }
                else -> b.append(if (quoted) ' ' else if (c == '\u2019') '\'' else if (c.isWhitespace()) ' ' else c)
            }
        }
        return b.toString()
    }

    private fun real(s: String, r: IntRange): Boolean {
        val from = s.lastIndexOfAny(charArrayOf(';', ':', '\u2014'), r.first).coerceAtLeast(0); val before = s.substring(from, r.first); val said = s.substring(r); val near = (if (said.startsWith("hear")) before.replace("could ", "") else before).replace("could hear", "heard").replace("could see", "saw").trim().split(' ').takeLast(7).joinToString(" "); val clause = " $near ".split(", ", " and ", " but ", " then ").last(); val whole = DOUBT_IN.containsMatchIn(said) || near.endsWith("had") && Regex("^\\w+(ed|t)\\b").containsMatchIn(said)
        return !whole && !DOUBT.containsMatchIn(" $clause ") && !AS.containsMatchIn(" $near ") && !WISH.containsMatchIn(" $before ") && !LIKE.containsMatchIn(s.substring((r.last + 1).coerceAtMost(s.length), (r.last + 26).coerceAtMost(s.length)))
    }

    internal class Rule(val sound: String, val at: Regex, val gain: Float, val every: Int, val beds: Set<String> = emptySet())

    companion object {
        /** So many sentences after it was last spoken of, a background fades. */
        const val LASTS = 26; /** Two signs of the same place this near each other make sure of it. */ private const val CLOSE = 7
        /** The languages it understands. */
        fun knows(lang: String) = lang == "en"

        private val DOUBT = Regex(" (no|not|never|nor|neither|without|hardly|scarcely|barely|like|as if|as though|than|if|unless|until|whenever|could|would|should|might|may|must|will|shall|can|cannot|'ll|to be|used to|going to|about to|ready to|wanted to|began to think|instead of|stopped|ceased|threatened|feared|expected|imagined?|dream\\w*|remember\\w*|recall\\w*|forg[eo]t\\w*|thought|idea of|talk\\w* of|spoke of|story of|picture of|photograph of|painting of|sort of|kind of|\\w+n't) ")
        private val AS = Regex(" (like|as if|as though|if|unless|dream\\w*|imagin\\w*) "); private val DOUBT_IN = Regex("\\b(not|never|no)\\b|n't\\b")
        private val WISH = Regex(" (if|as if|as though|suppose|supposing|wished|wondered|hoped|imagined|dreamed|dreamt|remembered) ")
        private val LIKE = Regex("^\\W*(of (applause|laughter|oaths|disapproval|wrath|mirth|joy|protest|emotion|tears|words|abuse|blows|bullets|arrows|faces|people|passion|anger|rage|fury|light|colou?r|hair|grass|sand|life|youth|love|hope|abuse|questions|voices|cheers)|in (his|her|their|my) (eyes?|voice|heart|head|ears|mind|soul|stomach|chest)|-)")

        private fun r(sound: String, at: String, gain: Float = 1f, every: Int = 4) = Rule(sound, Regex("\\b(?:$at)\\b"), gain, every)
        private const val WENT = "(?:walk|stroll|wander|rid|driv|gallop|hurr|stepp|enter|c[ao]m|went|go|ran|runn?|plung|disappear|vanish|pass|march|travell?|creep|crept|rode|drove|stood|sat|lay|liv|camp|stopp|wait|paus)(?:e|ed|ing|s)?"

        private val BEDS = listOf(
            r("storm", "(?:the |a )?(?:thunder)?storm (?:broke|raged|burst|howled|came (?:on|up|down)|was (?:raging|upon|breaking|overhead)|rolled|roared|hit|struck|grew|had (?:broken|begun))|thunder and lightning|(?:the )?(?:tempest|hurricane) (?:raged|roared|broke|howled)|(?:lightning|thunder)(?: \\w+){0,4} (?:rain|downpour)|in the (?:thunder)?storm"),
            r("rain", "it (?:was|had been|began|started|had begun) (?:raining|to rain|pouring)|it (?:rained|poured)|(?:the |a |cold |heavy |light |fine |steady |warm )+(?:rain|drizzle|downpour|shower) (?:\\w+ly )?(?:fell|was|came|poured|began|beat|drummed|streamed|dripped|pattered|ran|lashed|started|continued|had begun|swept|hissed|drove|soaked|kept)|(?:in|through|into) the (?:\\w+ )?(?:rain|downpour|drizzle)|(?:sound|patter|drumming|noise|beat) of (?:the )?rain|raindrops"),
            r("rain-window", "rain(?: \\w+){0,4} (?:against|on|upon|down|at) the (?:\\w+ )?(?:window|windows|pane|panes|roof|glass|windscreen|windshield|shutters|tiles)"),
            r("wind", "(?:the |a |cold |bitter |strong |high |icy |north |west |east |night |sharp )+(?:wind|gale|blizzard) (?:\\w+ly )?(?:blew|howled|moaned|sighed|whistled|roared|rose|was (?:blowing|howling|rising|high|strong)|whipped|swept|shook|tore|screamed|shrieked|drove|cut|rattled|had risen|came|wailed|lifted|tugged|rushed|sang|beat|stirred)|(?:howl|howling|moan|moaning|roar|sound|sighing|rush) of the wind|gusts? of (?:cold |icy )?wind|(?:into|in|against) the (?:\\w+ )?(?:wind|gale|blizzard)"),
            r("sea", "(?:the )?(?:waves|surf|breakers|tide) (?:\\w+ly )?(?:broke|crashed|rolled|lapped|beat|pounded|washed|roared|rushed|dashed|were|was|came|rose|slapped|thundered|boomed)|(?:sound|roar|murmur|noise|wash|boom|crash) of the (?:sea|waves|surf|breakers|ocean|tide)|$WENT (?:\\w+ ){0,3}(?:on|along|down to|across|to|upon|by) the (?:\\w+ )?(?:beach|seashore|shore|sands)|the (?:sea|ocean) (?:\\w+ly )?(?:roared|heaved|broke|murmured|rolled|was (?:calm|rough|running|high|heavy))"),
            r("ship", "on (?:the )?(?:deck|board)|(?:the )?(?:ship|vessel|schooner|brig|frigate) (?:\\w+ly )?(?:rolled|pitched|sailed|heaved|plunged|creaked|lurched|tossed|rocked|set sail|lay at anchor)|timbers creaked|below decks?|in the forecastle|set sail"),
            r("stream", "$WENT (?:\\w+ ){0,3}(?:by|beside|along|across|over|down to|to|through) the (?:\\w+ )?(?:stream|brook|creek|river|rivulet|waterfall)|(?:the )?(?:stream|brook|creek|waterfall|river) (?:\\w+ly )?(?:ran|murmured|babbled|rushed|gurgled|flowed|tumbled|roared|rippled|wound|foamed|sang|sparkled)|(?:sound|murmur|babble|rush|noise|roar) of (?:the )?(?:running |falling )?(?:water|stream|brook|river|creek|waterfall)"),
            r("fire", "(?:the |a |log |camp|bright |good |wood |great |roaring |small |big )+fire (?:\\w+ly )?(?:burned|burnt|crackled|blazed|was (?:burning|blazing|lit|crackling|roaring|low)|glowed|roared|flickered|had burned|burning|crackling|blazing|sank|died down)|(?:by|beside|before|around|round|near|in front of|over|at) the (?:\\w+ )?(?:fire|fireplace|hearth|fireside|campfire)|(?:lit|built|made|kindled|lighted) (?:a |the )(?:\\w+ )?fire|crackl(?:e|ing) of (?:the )?(?:fire|flames|logs)|flames (?:leapt|leaped|roared|crackled|rose|licked|shot|spread)|(?:log|logs) (?:crackled|blazed|burned|hissed)"),
            r("forest", "(?:the )?birds? (?:\\w+ly )?(?:sang|were singing|chirped|twittered|called|were calling|began to sing|warbled|chattered|had begun to sing|were chirping)|(?:birdsong|(?:song|singing|twittering|chirping|chatter) of (?:the )?birds)|$WENT (?:\\w+ ){0,3}(?:in|into|through|in the middle of|across|among|under) the (?:\\w+ )?(?:woods?|forest|trees|orchard|garden|meadows?|grove|park|copse|thicket)|(?:larks?|thrush|robins?|nightingales?|blackbirds?|meadowlarks?) (?:sang|were singing|was singing|singing)"),
            r("night", "(?:the )?(?:crickets|cicadas|frogs) (?:\\w+ly )?(?:sang|chirped|were|had|kept|began|croaked|hummed|shrilled)|(?:chirp|chirping|song|sound|hum) of (?:the )?crickets|$WENT (?:\\w+ ){0,4}(?:in|into|through|out into) the (?:\\w+ )?(?:night|moonlight|starlight)|(?:the )?moon (?:\\w+ly )?(?:rose|shone|was shining|had risen|hung|came (?:up|out)|was (?:up|full|high))|(?:the )?stars (?:\\w+ly )?(?:shone|were (?:out|shining)|came out|glittered|twinkled|had come out)|(?:warm|still|quiet|summer|dark|clear) night (?:was|lay|had fallen|fell|came)|under the stars"),
            r("tavern", "$WENT (?:\\w+ ){0,3}(?:in|into|to|at|inside) the (?:\\w+ )?(?:inn|tavern|pub|bar|saloon|restaurant|caf[eé]|taproom|dining[- ]room|ballroom|canteen|public[- ]house|alehouse)|(?:the )?(?:inn|tavern|pub|bar|saloon|restaurant|caf[eé]|dining[- ]room|ballroom|taproom) was (?:\\w+ )?(?:full|crowded|packed|noisy|busy|loud)|(?:hum|buzz|murmur|babble|clamou?r) of (?:\\w+ )?(?:voices|conversation|talk)|guests (?:were (?:laughing|talking|dancing|arriving)|laughed|talked|danced)"),
            r("market", "$WENT (?:\\w+ ){0,3}(?:in|into|through|to|across|at) the (?:\\w+ )?(?:market|market[- ]?place|bazaar|crowd|square|fair)|(?:the )?crowd (?:\\w+ly )?(?:surged|pressed|gathered|murmured|pushed|filled|swayed|parted|was (?:growing|gathering|pressing))|(?:the )?(?:market|bazaar|square|streets?) (?:was|were) (?:\\w+ )?(?:full|crowded|thronged|packed|busy|alive)"),
            r("city", "(?:traffic (?:\\w+ly )?(?:roared|rumbled|crawled|moved|was|rushed|hummed|streamed)|(?:noise|roar|hum|sound|rumble) of (?:the )?(?:traffic|city))|through the (?:traffic|busy streets?)"),
            r("train", "(?:the |her |his |their |our )train (?:\\w+ly )?(?:rattled|rumbled|rushed|roared|sped|rolled|jolted|clattered|swayed|pulled out|moved|was (?:moving|running|rushing|rolling)|raced|ran|started|crept|thundered|crossed|gathered speed|steamed)|(?:on|in|aboard) (?:the|a) (?:\\w+ )?(?:train|railway carriage|sleeping[- ]car|pullman|compartment)|(?:rattle|rumble|clatter|roar|sound) of (?:the )?(?:train|wheels on the rails)"),
            r("cave", "$WENT (?:\\w+ ){0,3}(?:in|into|through|inside|down) the (?:\\w+ )?(?:cave|cavern|dungeon|crypt|catacombs?|tunnel|vaults?|sewers?|mine)|water dripped|(?:drip|dripping) of water"),
        )
        /** Words that belong to a place, though one alone proves nothing. */
        private val SIGNS = listOf(
            r("storm", "thunder|lightning|thunderstorm|tempest"), r("rain", "rain|raining|rainy|downpour|drizzle|umbrellas?|puddles?|drenched|raincoat"), r("wind", "winds?|windy|gale|gusts?|blizzard|snowstorm"),
            r("sea", "sea|waves|surf|beach|shore|tide|cliffs?|breakers|ocean|seaweed"), r("ship", "ship|schooner|deck|sails?|mast|masts|anchor|crew|helm|bowsprit|rigging|cabin-boy|captain's cabin|bulwarks?|hatchway|tiller|vessel|aboard"),
            r("stream", "stream|brook|creek|river|riverbank|waterfall|ford|banks?"), r("fire", "fire|fireplace|hearth|fireside|embers|andirons|hearthrug|chimney-?piece|logs|flames|grate|firelight|campfire"),
            r("forest", "birds?|woods|forest|trees|orchard|garden|meadows?|grove|blossoms?|flower-?beds?|lawn|hedges?|larks?|thicket|pasture|cornfield|wildflowers|branches"),
            r("night", "moon|moonlight|moonlit|stars|starlight|midnight|crickets|darkness|nightfall"), r("tavern", "inn|tavern|pub|saloon|bar|barman|bartender|innkeeper|landlord|ale|mugs?|waiter|waiters|restaurant|guests|diners|dancers|ballroom"),
            r("market", "market|crowd|crowds|stalls?|bazaar|market-?place|vendors?|peddlers?|merchants"), r("city", "traffic|cabs?|taxis?|omnibus|streetcars?|pavement|sidewalks?|street-?lamps?|buses|trams?"),
            r("train", "train|carriage window|compartment|pullman|conductor|locomotive|railway|rails|luggage rack|porter|engine-driver"), r("cave", "cave|cavern|dungeon|crypt|catacombs?|tunnel|vaults?"),
        )
        /** What brings a background to its end. */
        private val ENDS = listOf(
            Rule("", Regex("\\b(?:the )?(?:rain|storm|downpour|shower|thunder|drizzle)(?: had| has)? (?:stopped|ceased|passed|was over|let up|ended|died|blew over|blown over|slackened)|(?:stopped|ceased) raining|(?:sun|sky) (?:came out|broke through|cleared)"), 1f, 0, setOf("rain", "rain-window", "storm")),
            Rule("", Regex("\\b(?:the )?(?:wind|gale)(?: had)? (?:dropped|died|fell|fallen|ceased|stopped|went down)"), 1f, 0, setOf("wind", "storm")),
            Rule("", Regex("\\b(?:fire|flames)(?: had)? (?:went out|gone out|was out|died|burned out)"), 1f, 0, setOf("fire")),
            Rule("", Regex("\\b(?:went|came|stepped|walked|ran|hurried|stumbled|got|turned) (?:back )?(?:indoors|inside|into the (?:house|hall|room|kitchen|parlou?r|library|bedroom|study|shop|office|church|hotel|cabin|cottage))|(?:shut|closed|slammed) the (?:door|window)"), 1f, 0, setOf("forest", "night", "wind", "city", "market", "stream", "sea", "cave", "rain", "storm")),
            Rule("", Regex("\\b(?:went|stepped|walked|ran|hurried|stumbled|got|came) (?:outside|out of the (?:house|room|inn|tavern|hotel|bar|pub|saloon)|out into)"), 1f, 0, setOf("fire", "tavern")),
            Rule("", Regex("\\btrain (?:stopped|came to a (?:stop|halt)|drew up|halted|pulled in)|(?:got|stepped|climbed) (?:off|down from|out of) the train"), 1f, 0, setOf("train")),
            Rule("", Regex("\\b(?:next|following) (?:day|morning|week|month|year|spring|summer|autumn|winter)\\b|\\b(?:days|weeks|months|years) (?:later|passed|went by|after)|\\bin the morning\\b"), 1f, 0, setOf("rain", "rain-window", "storm", "wind", "forest", "night", "city", "market", "stream", "sea", "cave", "fire", "tavern", "train", "ship")),
        )
        private val HITS = listOf(
            r("thunder", "(?:clap|crash|peal|roll|rumble|crack|burst|growl)s? of thunder|thunder (?:\\w+ly )?(?:rolled|crashed|boomed|rumbled|growled|cracked|muttered|roared|broke|sounded|pealed|shook)|it thundered|lightning (?:flashed|struck|split|tore)|flash of lightning"),
            r("knock", "(?:there (?:was|came) |heard )?(?:a|the) (?:\\w+ ){0,2}(?:knock|rap|tap|knocking|pounding|hammering) (?:at|on|upon|against|came|sounded|was heard)(?: \\w+){0,2} (?:door|window)?|(?:knocked|rapped|pounded|hammered|banged|tapped) (?:\\w+ )?(?:at|on|upon) the (?:\\w+ )?(?:door|window|gate|panel)|there (?:was|came) a (?:\\w+ )?(?:knock|rap|tap)"),
            r("door-creak", "(?:door|gate|hinges|shutter|lid) (?:\\w+ly )?(?:creaked|squeaked|groaned|swung)|creak(?:ing)? of (?:the |a )?(?:\\w+ )?(?:door|gate|hinges|stairs?|boards?|floorboards?)|(?:stairs?|boards?|floorboards?|steps) (?:creaked|groaned)"),
            r("door-slam", "(?:slammed|banged|flung shut|slamming) (?:the|his|her|its) (?:\\w+ )?(?:door|gate|lid)|(?:the |a )?(?:\\w+ )?(?:door|gate) (?:\\w+ly )?(?:slammed|banged|crashed)|slam(?:ming)? of (?:the |a )?(?:\\w+ )?door"),
            r("door-open", "(?:opened|closed|shut|unlocked|pushed open|threw open|flung open|pulled open|drew open) (?:the|his|her|a|their) (?:\\w+ )?door|(?:the |a )(?:\\w+ )?door (?:\\w+ly )?(?:opened|closed|shut|was (?:opened|thrown open|flung open|closed|pushed open)|flew open|burst open)|let (?:himself|herself|them|him|her|us|me) (?:in|out)", .8f, 5),
            r("steps-gravel", "(?:gravel|leaves|twigs|cinders|pebbles) (?:crunched|rustled|cracked|crackled|snapped)|footsteps on the (?:gravel|path|leaves)|(?:crunch|crunching) of (?:gravel|footsteps|feet|boots)"),
            r("steps-snow", "(?:walked|trudged|tramped|waded|plodded|crunched|went|stamped|struggled) (?:\\w+ ){0,3}(?:through|in|over|across|on) the (?:\\w+ )?snow|snow (?:crunched|creaked|squeaked)"),
            r("run", "(?:he|she|they|i|we|boys?|girls?|children|man|woman) (?:\\w+ly )?(?:ran|raced|dashed|sprinted|fled) (?:\\w+ ){0,2}(?:up|down|along|across|over|through|out|away|back|to|toward|towards|into|from)", .7f, 8),
            r("steps", "(?:footsteps?|footfalls?|(?<!my )(?<!his )(?<!her )steps|tread) (?:\\w+ly )?(?:sounded|echoed|approached|came|rang|passed|were heard|receded|died|on the|in the|behind|outside|overhead|crossed)|(?:heard|sound of|hear) (?:\\w+ ){0,3}(?:footsteps?|footfalls?|steps|a step|tread)|(?:paced|walked|strode|pacing) (?:up and down|to and fro|back and forth|about the room|across the (?:room|floor|hall|kitchen))|(?:climbed|mounted|descended|came down|went up|went down|came up) the (?:\\w+ )?(?:stairs|steps|staircase|stairway)|(?:went|came|ran|walked|crept|hurried|climbed) (?:upstairs|downstairs|up the stairs|down the stairs)|(?:he|she|they|i|we|man|woman|boy|girl|doctor|captain|professor) (?:\\w+ly )?(?:walked|strode|stepped|paced|tramped|stalked|marched|shuffled) (?:\\w+ ){0,2}(?:up|down|along|across|over|through|out|away|back|to|toward|towards|into|from|on|off|past|about|round|around|in|forward)", .75f, 7),
            r("neigh", "(?:horses?|mare|pony|ponies|stallion|colt) (?:\\w+ly )?(?:neighed|whinnied|snorted|reared|nickered|shied)|(?:neigh|neighing|whinny|whinnying|snort) of (?:a |the |his |her )?(?:horses?|mare|pony)"),
            r("horse", "(?:horses?|riders?|horsem[ae]n|mare|pony|ponies|team|cavalry|carriage|coach|buggy|wagon|cart|stallion|colt) (?:\\w+ly )?(?:galloped|trotted|cantered|clattered|rattled|rolled|thundered|came (?:up|down|round|along)|dashed|drew up|drove (?:up|off|away|on)|started (?:off|up|forward|down)|plunged|clopped|was at the door)|(?:mounted|spurred|reined in|saddled|whipped up) (?:his|her|the|their|my) (?:\\w+ )?(?:horses?|mare|pony|team)|on horseback|(?:he|she|they|i|we|\\w+) (?:\\w+ly )?(?:galloped|cantered|rode (?:off|away|on(?! the)|up|down|out|along|over|past|by|through|into|back|home)|drove (?:off|away|up|down|out|along|home|over|into|back) in (?:the|his|her) (?:buggy|carriage|cart|wagon))|(?:sound|clatter|thud|beat|clop|trampling|tramp|rattle|roll) of (?:\\w+ )?(?:hoofs?|hooves|hoofbeats|horses|carriage wheels|wheels|a carriage)|hoofbeats|hoof-beats", .85f, 8),
            r("dog", "(?:dogs?|hounds?|terriers?|spaniels?|mastiff|puppy) (?:\\w+ly )?(?:barked|began to bark|were barking|was barking|bayed|yelped|barking)|(?:barking|bark|baying) of (?:the |a |some )?(?:\\w+ )?(?:dogs?|hounds?)"),
            r("wolf", "(?:wol(?:f|ves)|coyotes?) (?:\\w+ly )?(?:howled|were howling|was howling|howling)|howl(?:ing|s)? of (?:the |a )?(?:\\w+ )?(?:wol(?:f|ves)|coyotes?)"),
            r("owl", "(?:an? |the )?(?:\\w+ )?owls? (?:\\w+ly )?(?:hooted|cried|called|was hooting|screeched)|(?:hoot|hooting|cry) of an? (?:\\w+ )?owl"),
            r("rooster", "(?:cocks?|roosters?) (?:\\w+ly )?(?:crowed|crew|were crowing|was crowing|crowing)|cock-?crow|crowing of (?:the |a )?(?:cocks?|roosters?)"),
            r("crow", "(?:crows?|ravens?|rooks?|jackdaws?) (?:\\w+ly )?(?:cawed|croaked|were cawing|called|flapped|rose)|cawing of (?:the )?(?:crows|rooks|ravens)"),
            r("cat", "(?:cat|kitten|tom) (?:\\w+ly )?(?:mewed|meowed|miaowed|mewled|yowled)"),
            r("growl", "(?:beast|monster|creature|dog|wolf|bear|lion|tiger|hound|animal|dragon) (?:\\w+ly )?(?:growled|snarled|roared)|(?:growl|snarl|roar) of (?:the |a |an )?(?:\\w+ )?(?:beast|monster|creature|wolf|bear|lion|tiger|animal|dragon)"),
            r("cannon", "(?:cannons?|guns|artillery|battery|bombs?|shells?|mine|dynamite|bridge) (?:\\w+ly )?(?:boomed|roared|thundered|exploded|burst|blew up|went off|opened fire|fired)|explosion|fired a broadside|broadside (?:\\w+ly )?(?:boomed|roared|crashed|thundered)|(?:roar|boom|booming|thunder|report) of (?:the |a )?(?:\\w+ )?(?:cannons?|guns|artillery)", .9f),
            r("gun", "(?:a |the |two |three |several )?(?:\\w+ )?(?:shots?) (?:\\w+ly )?(?:rang|was fired|were fired|cracked|echoed|sounded|came|went off|broke)|(?:pistol|rifle|gun|revolver|musket|shotgun) (?:\\w+ly )?(?:went off|cracked|barked|exploded|fired|spoke|roared)|(?:fired|pulled the trigger) (?:\\w+ )?(?:the |his |her |a |at |into |twice|again|both)|(?:report|crack|sound|bang) of (?:a |the |his )?(?:\\w+ )?(?:pistol|rifle|gun|shot|revolver|musket|gunfire)|gunshots?"),
            r("sword", "(?:swords?|blades?|steel|cutlass(?:es)?|sabres?|rapiers?) (?:\\w+ly )?(?:clashed|rang|met|clanged|crossed)|clash(?:ing)? of (?:swords|steel|arms|blades|cutlasses)|(?:parried|crossed swords)"),
            r("swish", "(?:drew|unsheathed|swung|brandished) (?:his|her|the|a|their) (?:\\w+ )?(?:swords?|blades?|cutlass|sabre|dagger|axe|whip)|arrows? (?:\\w+ly )?(?:whistled|flew|hissed|sang|whizzed)"),
            r("glass", "(?:glass|window|mirror|bottle|vase|tumbler|goblet|lamp|pane) (?:\\w+ly )?(?:shattered|smashed|broke|crashed|splintered|exploded)|(?:smashed|shattered|broke) (?:the|a|his|her) (?:\\w+ )?(?:glass|window|mirror|bottle|vase|goblet|pane|tumbler)|(?:crash|tinkle|sound|smash) of (?:breaking |broken |shattering )?glass"),
            r("clock", "(?:the |a |tall |old )*clock (?:\\w+ly )?(?:ticked|was ticking|ticking)|tick(?:ing|-tock)? of (?:the |a )?(?:\\w+ )?(?:clock|watch)"),
            r("bell", "(?:church |great |chapel |village |school |ship's )?bells? (?:\\w+ly )?(?:tolled|rang|pealed|chimed|were ringing|began to ring|was ringing|began to toll|clanged|boomed|struck)|(?:tolling|peal|pealing|ringing|chime|chiming|sound) of (?:the |a )?(?:\\w+ )?bells?|clock (?:\\w+ly )?(?:struck|chimed|was striking)"),
            r("doorbell", "(?:door-?bell|front bell) (?:\\w+ )?(?:rang|sounded|buzzed)|(?:rang|pressed|pushed) the (?:door-?)?bell|ring at the (?:door|bell)"),
            r("phone", "(?:tele)?phone (?:\\w+ly )?(?:rang|was ringing|began to ring|shrilled|ringing)"),
            r("car", "(?:started|starting|switched on|turned on) (?:the|his|her) (?:car|engine|motor|ignition)|(?:engine|motor|car) (?:\\w+ly )?(?:started|roared|coughed|sputtered|came to life|purred|turned over)"),
            r("car-pass", "(?:a |the )(?:\\w+ )?(?:car|automobile|taxi|truck|motor-?car|lorry) (?:\\w+ly )?(?:passed|drove (?:by|past|off|away|up)|went by|sped|raced|shot|swept|rushed|turned)|drove (?:off|away) in (?:the|his|her) (?:\\w+ )?(?:car|motor|automobile)"),
            r("horn", "(?:car |motor |taxi )?horns? (?:\\w+ly )?(?:honked|blared|hooted|tooted)|(?:honked|sounded|blew|tooted) (?:the|his|her) (?:car )?horn"),
            r("siren", "sirens? (?:\\w+ly )?(?:wailed|screamed|sounded|howled|were wailing|was wailing)|(?:wail|sound|scream) of (?:a |the )?(?:\\w+ )?sirens?"),
            r("whistle", "(?:train|engine|locomotive|steamer|express) (?:\\w+ly )?(?:whistled|shrieked)|(?:train |engine |steam |locomotive )?whistle (?:\\w+ly )?(?:blew|sounded|shrieked|screamed|shrilled)|(?:whistle|whistling) of (?:the |a )?(?:\\w+ )?(?:train|engine|locomotive|steamer)"),
            r("applause", "(?:audience applauded|burst into applause|(?:they|crowd|audience|people|everyone|everybody|children) (?:all )?clapped (?:their hands)?|broke into applause)|(?:burst|round|storm|thunder|roar|sound) of (?:\\w+ )?(?:applause|clapping)|applause (?:broke|burst|followed|rose|rang)", .9f),
            r("cheer", "(?:the )?(?:crowd|men|crew|people|soldiers|boys|audience) (?:\\w+ly )?(?:cheered|roared|shouted|hurrahed)|(?:burst|roar|chorus|sound) of (?:\\w+ )?(?:cheers|cheering|shouts)|gave (?:a|three) (?:\\w+ )?cheers?", .9f),
            r("baby", "(?:baby|infant) (?:\\w+ly )?(?:cried|wailed|screamed|began to cry|was crying)|(?:cry|wail|crying) of (?:a |an |the )?(?:\\w+ )?(?:baby|infant)", .7f, 7),
            r("splash", "(?:fell|jumped|dived|dove|leapt|leaped|plunged|tumbled|slid|dropped|threw \\w+) (?:\\w+ ){0,3}(?:into|in) the (?:\\w+ )?(?:water|sea|river|lake|pool|pond|creek|stream|ocean|bay)|(?:with a|a) (?:\\w+ )?splash|splashed (?:into|in|through|across|about|water)"),
            r("pour", "(?:poured|filled|pouring|refilled) (?:\\w+ ){0,3}(?:a |the |some |his |her |out |himself |herself )(?:\\w+ ){0,3}(?:glass|glasses|wine|whisky|whiskey|water|tea|coffee|brandy|drink|cup|cups|milk|ale|beer|sherry|champagne|tumbler)", .8f),
            r("clink", "(?:clinked|touched|raised|lifted|drained|emptied|set down|put down) (?:their |his |her |the |a |my )(?:\\w+ )?(?:glass|glasses|goblets?|cup|cups|tumbler)|drank (?:\\w+ ){0,2}(?:wine|whisky|whiskey|brandy|champagne|sherry|ale|beer)|(?:clink|clinking|tinkle|chink) of (?:\\w+ )?(?:glasses|glass|ice|cups|china|silver)|glasses (?:clinked|chinked)|drank (?:a toast|to (?:the|his|her|their))"),
            r("keys", "keys (?:jingled|jangled|rattled)|(?:turned|put|fitted|inserted) the key|key (?:turned|grated|scraped|clicked)|(?:bunch|jingle|jingling) of keys|took (?:out )?(?:the|a|his|her) keys?"),
            r("write", "(?:he|she|i|they) (?:\\w+ly )?(?:wrote|was writing|scribbled|scrawled|began to write|sat writing|scratched) (?:\\w+ )?(?:a |the |his |her |down |in |on |out |at )|(?:scratch|scratching) of (?:a |the |his |her )?(?:pen|pencil|quill)|pen (?:scratched|moved)", .8f, 8),
            r("page", "(?:turned|turning|leafed through|flipped|ruffled) (?:over )?(?:the |a |its |some )(?:\\w+ )?(?:pages?|leaves|leaf)|(?:opened|closed|shut) (?:the|his|her|a) (?:\\w+ )?book|(?:unfolded|crumpled|tore open|tore up|rustled|opened|folded|picked up|took up|took out|laid down|put down|handed \\w+|read) (?:the|his|her|a|my) (?:\\w+ )?(?:papers?|letters?|newspapers?|envelope|note|map|telegram|book|manuscript)", .8f, 5),
            r("match", "(?:struck|lit|lighted|scratched) (?:a|the|another) (?:\\w+ )?(?:match|lamp|candle|cigarette|cigar|pipe|lantern)|(?:lit|lighted) (?:his|her) (?:\\w+ )?(?:pipe|cigar|cigarette|candle|lamp)", .8f, 5),
            r("typewriter", "typewriters? (?:\\w+ly )?(?:clattered|clicked|rattled|tapped)|(?:clatter|click|clicking|rattle|sound) of (?:a |the )?typewriters?|(?:was|began) typing"),
            r("camera", "camera (?:clicked|flashed)|took (?:a|his|her|their|the) (?:photograph|picture)|(?:click|flash) of (?:a |the )?(?:camera|cameras|shutter)"),
            r("thud", "(?:fell|collapsed|dropped|tumbled|sank|crashed|crumpled) (?:\\w+ ){0,3}(?:to|on|upon|onto) the (?:\\w+ )?(?:floor|ground|deck|stones|boards|pavement|flagstones|carpet)|(?:with a|a) (?:\\w+ )?(?:thud|thump)"),
            r("chime", "wind[- ]chimes?|(?:magic|spell|wand) (?:\\w+ )?(?:glowed|sparkled|shimmered|flashed)|waved (?:his|her|the) (?:\\w+ )?wand", .8f),
            r("gong", "gong (?:\\w+ly )?(?:sounded|rang|boomed|was struck|struck)|(?:sound|boom) of (?:a |the )?(?:\\w+ )?gong"),
            r("saw", "(?:was|were|began) sawing|sawed (?:through|the|at|off)|(?:sound|rasp|whine) of (?:a |the )?saws?"),
            r("hammer", "(?:blacksmith|smith|hammers?) (?:\\w+ly )?(?:hammered|rang|struck|beat|fell|clanged)|(?:ring|sound|clang|blows?) of (?:a |the )?hammers?|(?:was|were|began) hammering|hammered (?:the |a |at the |in the )(?:nail|nails|iron|metal|boards?|anvil)"),
            r("coins", "coins? (?:\\w+ly )?(?:clinked|jingled|rang|fell|rolled|chinked|dropped|spilled)|(?:tossed|threw|dropped|flung|counted|slapped|laid|flipped) (?:\\w+ ){0,3}(?:coins?|money|silver|gold|shillings?|sovereigns?|dollars?|pennies|penny|guineas?) (?:on|onto|into|upon|down|in|to|out)|(?:clink|jingle|chink) of (?:\\w+ )?(?:coins?|money|gold|silver)"),
            r("heart", "(?:his|her|my|the) heart (?:\\w+ly )?(?:pounded|thumped|hammered|was (?:pounding|beating|hammering|thumping)|beat|raced|throbbed|began to (?:pound|beat|thump|hammer))", .8f, 8),
        )
        // the closer a rule looks, the earlier it comes: church bells before bells
        private val ALL_BEDS = BEDS + Happenings.BEDS; private val ALL_SIGNS = SIGNS + Happenings.SIGNS; private val ALL_HITS = Happenings.HITS + HITS
        /** Every sound it can ask for. */
        val NEEDS: Set<String> = (ALL_BEDS + ALL_HITS).map { it.sound }.filter { !it.endsWith("*") }.toSet() + Who.SOUNDS
        val BED_NAMES: Set<String> = ALL_BEDS.map { it.sound }.toSet()
    }
}
