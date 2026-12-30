package app.bookworm.voice

/** A piece of music to download. [gain] brings it to the loudness of the others. */
class Track(val title: String, val by: String, val seconds: Int, val gain: Float, val part: Part)

private const val FREE = "https://huggingface.co/datasets/Youmiel/FreePD-Data/resolve/da6aa61dca495ab3b52c30023874e34600d10194/music"
private fun t(title: String, by: String, seconds: Int, gain: Float, path: String, bytes: Long, sha: String) = Track(title, by, seconds, gain, Part("music/${sha.take(12)}.mp3", "$FREE/$path", bytes, sha))

/** Music from FreePD.com, which those who made it have given to everyone (CC0). The makers are named in the app all the same. */
val TRACKS: Map<Mood, List<Track>> = mapOf(
    Mood.Calm to listOf(
        t("Pond", "Rafael Krux", 152, 0.47f, "Romantic_Sentimental_mp3/Pond.mp3", 6090696, "68bf0d67ca7c3304bfecad346547dda5a5d95c7d2f5631d6e4e8bd3d3b87fb8c"),
        t("Motions", "Rafael Krux", 116, 0.43f, "Uplifting_mp3/Motions.mp3", 4677248, "af6380fde14f41dc4762a0a69c558bfd03a8a88c10cb5c8f578a6d0bcb4750be"),
        t("Wisdom in the Sun", "Kevin MacLeod", 155, 0.62f, "Miscellaneaous_Chill_mp3/Wisdom%20in%20the%20Sun.mp3", 4953366, "07ac4ab1f6d54893615d48aeee8bb3f2e5c1f2d16c6385973c97b28ef83c7ee0"),
        t("Mana Two - Part 3", "Kevin MacLeod", 192, 0.43f, "Miscellaneaous_Chill_mp3/Mana%20Two%20-%20Part%203.mp3", 7816827, "1b1024c984cb547aa27670f11e2bd82bb2e27f21991cfd9400fa0943e6fc531d"),
    ),
    Mood.Rain to listOf(
        t("Nostalgic Piano", "Rafael Krux", 196, 0.86f, "Romantic_Sentimental_mp3/Nostalgic%20Piano.mp3", 7853453, "5d932737a07dc1f0fadc713d188a059964bc156371e1569f5a6267dc39547865"),
        t("Isolation Waltz", "Bryan Teoh", 205, 0.33f, "Romantic_Sentimental_mp3/Isolation%20Waltz.mp3", 4108673, "4fb04327dfa8d98c142c4427a05516b525d38740a815f9230d07e9daf8211369"),
        t("Ice and Snow", "Rafael Krux", 141, 0.61f, "Underscoring_mp3/Ice%20and%20Snow.mp3", 5660213, "61e8c88cff9d24eb03ffa8ab55adfefcaaf3f4e2dabf3dec6816d315f49aa99a"),
    ),
    Mood.Fire to listOf(
        t("Champ de tournesol", "Komiku", 118, 0.37f, "Romantic_Sentimental_mp3/Champ%20de%20tournesol.mp3", 4878533, "999bd6b98ffd4a74d6ad1ea1c068886c7e37f76210c202ab79ed52ce2d768fc8"),
        t("La Citadelle", "Komiku", 162, 0.44f, "Romantic_Sentimental_mp3/La%20Citadelle.mp3", 6637096, "20e8c0245d5205af455d0b32c05e2a5402a35ab165c0d4ee3cd3b177d34446f6"),
        t("Patience Party", "Kevin MacLeod", 243, 0.51f, "Romantic_Sentimental_mp3/Patience%20Party.mp3", 9726872, "9fdd4b8b672e04c57c81263a005882ac73d4ae5e43efe0258ff51784fffd9ae9"),
        t("Painting Room", "Kevin MacLeod", 106, 0.99f, "Fantasy_mp3/Painting%20Room.mp3", 3395954, "ddfb9a5aa5420f1894902b290b7afc421ae644f6b5f4d4d9e24e5d464d95b1d1"),
    ),
    Mood.Romance to listOf(
        t("Lovely Piano Song", "Rafael Krux", 96, 0.57f, "Romantic_Sentimental_mp3/Lovely%20Piano%20Song.mp3", 3831480, "4c8e8fbda8f2e6cbfa22db6689faa4eb0fd1bb7f3163ade72aff37fdd0fb9388"),
        t("Romantic Inspiration", "Rafael Krux", 150, 0.43f, "Romantic_Sentimental_mp3/Romantic%20Inspiration.mp3", 5989355, "5d96bd468d1edde0370c2a1d18e9fc5f6b8f208668a772537b7f145ddff8c445"),
        t("Shining Stars", "Rafael Krux", 140, 0.81f, "Romantic_Sentimental_mp3/Shining%20Stars.mp3", 5603148, "751697ea7b30ae698b9dfcf2540d777e2acd01cf4480a98fa3366f246da24d38"),
        t("A Waltz For Naseem", "Dogsounds", 217, 0.47f, "Miscellaneaous_mp3/A%20Waltz%20For%20Naseem.mp3", 3472611, "989363a9d03c6ac5a511cb6c5df6e64ae12e20c8917c6a4d2c02c74b93de23f2"),
    ),
    Mood.Fantasy to listOf(
        t("Forest Night", "Phase Shift", 142, 0.46f, "Fantasy_mp3/Forest%20Night.mp3", 2989749, "f087318d48e22ca27e4ef570e2625b7079cd092424d9b205abc77ad51aa1454c"),
        t("The Britons", "Kevin MacLeod", 307, 0.29f, "Fantasy_mp3/The%20Britons.mp3", 12271315, "00e766ef7a2635b1e7c116bfff794cb3485c17730ec26c114a9b3fb21d7a837d"),
        t("Nordic Wist", "Kevin MacLeod", 149, 0.30f, "Fantasy_mp3/Nordic%20Wist.mp3", 6095881, "43b31fb96cb6a405750a0d490a09059fd28e99d4c6bf1b808fb40ce365856047"),
        t("Magic in the Garden", "Rafael Krux", 99, 0.40f, "Underscoring_mp3/Magic%20in%20the%20Garden.mp3", 5590327, "7d66df34aa3ad0d5e6bc10632e74178b2dd26b5c3cca40317f4d3b8224662b89"),
        t("Connecting Rainbows", "Kevin MacLeod", 116, 1.00f, "World_mp3/Connecting%20Rainbows.mp3", 4646578, "85f77462ba2ff846ed5bfa911a267f8a8ea0b2c579b58278a2bcef1e26efb81a"),
    ),
    Mood.Adventure to listOf(
        t("Travelers Notebook", "Rafael Krux", 123, 0.51f, "Underscoring_mp3/Travelers%20Notebook.mp3", 4923560, "1435dc65a285242e5012ae9e853a9db2a5e303bfdec243cfe67340e67284b7b1"),
        t("The Range", "Rafael Krux", 99, 0.39f, "Epic_Dramatic_mp3/The%20Range.mp3", 3394986, "31123711c4399cbde9145f3aa1878718cd704d7aea6ea752dae4f825161b69e9"),
        t("Royal Coupling", "Kevin MacLeod", 134, 0.28f, "Fantasy_mp3/Royal%20Coupling.mp3", 5497154, "893735fa4e3b0f275a642f5660d3c42402c9ba7bc4d3b2ff9df5c35a2616bbbb"),
        t("Inventing Flight", "Bryan Teoh", 144, 0.26f, "Uplifting_mp3/Inventing%20Flight.mp3", 2840034, "916e736efa3caed4ea8534e727670dbac41af0fb44f00fa667aebaab9b2b6407"),
    ),
    Mood.Mystery to listOf(
        t("Midnight in the Green House", "Kevin MacLeod", 212, 1.00f, "World_mp3/Midnight%20in%20the%20Green%20House.mp3", 8486578, "2a13476ce634cb8ec8fa553f212980e8f25e612c717bbd5133d73700d979571c"),
        t("Go On Without Me", "Bryan Teoh", 195, 0.44f, "Epic_Dramatic_mp3/Go%20On%20Without%20Me.mp3", 3903234, "5101fa0a410cff668fc036f021b12c2175f3bc695c61dd04088a340b9f62373f"),
        t("Aquatic City Vanished", "Bryan Teoh", 149, 0.44f, "World_mp3/Aquatic%20City%20Vanished.mp3", 2977174, "450ea7731fa05cbb1d992540ddf7248d88473dd327bee082a1f8fccbb416a6e4"),
        t("Bass Meant Jazz", "Kevin MacLeod", 280, 0.34f, "Miscellaneaous_mp3/Bass%20Meant%20Jazz.mp3", 4479938, "c876b42602e23df4e46b1c4a686e4e155d32852ea852b77a2e76fdc0c5e71745"),
    ),
    Mood.Suspense to listOf(
        t("Guerilla Tactics", "Rafael Krux", 109, 0.35f, "Underscoring_mp3/Guerilla%20Tactics.mp3", 4367674, "12b42daa4f1f8ca71947bd0d71e3382e3cea8ac29bd6ca291f5b313ada37e8a8"),
        t("Hidden Truth", "Rafael Krux", 99, 0.48f, "Horror_mp3/Hidden%20Truth.mp3", 3954019, "39af66accc2de04c8d21c6bc5a31dd1168bb75f7b723c901699f025d1923aa51"),
        t("Night Vigil", "Kevin MacLeod", 268, 0.38f, "Epic_Dramatic_mp3/Night%20Vigil.mp3", 11667276, "315009fda5154a093570b9f49c1d98202ab5ba4906078713380d130710ada442"),
        t("Desert Fox Underscore", "Rafael Krux", 133, 0.39f, "Underscoring_mp3/Desert%20Fox%20Underscore.mp3", 5328980, "8fb3dfde65cc9686f736ac952a631ac8a88a70742fb9e86237465aae6bd50737"),
    ),
    Mood.Horror to listOf(
        t("Horroriffic", "Kevin MacLeod", 168, 0.97f, "Horror_mp3/Horroriffic.mp3", 3365533, "17e1bdc984b5a968e87f87e3d10292a3c4373b63eff524c87098c923a6a7ff87"),
        t("Mind Chaos", "Kevin MacLeod", 184, 0.84f, "Horror_mp3/Mind%20Chaos.mp3", 4210242, "e4f81e329131070585f44fa2cb23620aef6dc26e4a4df09dbe21cdf9e9f8c736"),
        t("Satin Danger", "Kevin MacLeod", 164, 0.58f, "Horror_mp3/Satin%20Danger.mp3", 5252528, "3298553520ae7f4133010ef578eeb88e7cf8e78d6e93f8f0c7f0d37be37556fb"),
        t("Horror Mytery", "Rafael Krux", 124, 0.37f, "Horror_mp3/Horror%20Mytery.mp3", 4977894, "2b927ffb79014193185940e52656bfcf1ef2d10269f3f19236e68570f81bba98"),
        t("The Land of the Dead", "Rafael Krux", 107, 0.28f, "Horror_mp3/The%20Land%20of%20the%20Dead.mp3", 4296748, "6ff5c986f916a56185bea1cdbaa7dfc8d2cae58314fa8e61a0052ace99bf1baa"),
    ),
    Mood.Space to listOf(
        t("Infinite Wonder", "Kevin MacLeod", 190, 0.87f, "Miscellaneaous_Chill_mp3/Infinite%20Wonder.mp3", 7606774, "490f745de87525dd6da563da266c8823804a3f787573ff317b4788d6d5566e54"),
        t("Mysterious Lights", "Bryan Teoh", 179, 0.36f, "Horror_mp3/Mysterious%20Lights.mp3", 3579715, "1f0fb7f9ba9611bcdb9eef077cb0662d17e50d213e1f14ddfd1f6e6c90d1125f"),
        t("Planeteer Reaction", "Bryan Teoh", 248, 0.21f, "Miscellaneaous_Chill_mp3/Planeteer%20Reaction.mp3", 4968836, "48ea5f463fea19eaa478ba12b88c41bca8a6fe22b3e2eb814a06e3f3a912cdbc"),
    ),
    Mood.History to listOf(
        t("The Celebrated Minuet for Piano", "Rafael Krux", 217, 0.38f, "Miscellaneaous_Classical_mp3/The%20Celebrated%20Minuet%20for%20Piano.mp3", 8669417, "88244d4b968f571260eb0d9cc6025c16232cf59dc60547858e6e601dccfe5eae"),
        t("Ancient Rite", "Kevin MacLeod", 113, 0.45f, "Epic_Dramatic_mp3/Ancient%20Rite.mp3", 4663306, "3a0f9d6fc09c4d0605bfd07577600245fdd6c91394dc4037b5112c94a6d93756"),
        t("Lonely Mountain", "Rafael Krux", 190, 0.40f, "Epic_Dramatic_mp3/Lonely%20Mountain.mp3", 7615217, "244917570f96506dd103bb34ab3b26c01ac007f1ba5b04f38e7c2493b41d060b"),
    ),
    Mood.Eastern to listOf(
        t("Desert Fox", "Rafael Krux", 133, 0.36f, "Underscoring_mp3/Desert%20Fox.mp3", 5328980, "2e27c2d79fdeea66f478c86ca5f0961bfcc36eda90276dcd2543a0f06810eabb"),
        t("Desert Conflict", "Rafael Krux", 159, 0.31f, "World_mp3/Desert%20Conflict.mp3", 6388506, "c8f0e9755b70d22518380ff0aebf7990bf112fb0f237b65dd041716f06fffb5a"),
        t("Breaking Bollywood", "Kevin MacLeod", 225, 0.27f, "World_mp3/Breaking%20Bollywood.mp3", 8996612, "35563387faa3170992afb577897c19a7fe8753ddcbf413d559c715604382e0ae"),
    ),
    Mood.Children to listOf(
        t("Slice of Life", "Bryan Teoh", 141, 0.23f, "Underscoring_mp3/Slice%20of%20Life.mp3", 2817471, "39e0543fbeb06ced8a5f023daf7375385235238ea9063677f3ff71ab15bc04dc"),
        t("Managing Mischief", "Bryan Teoh", 164, 0.45f, "Comedy_mp3/Managing%20Mischief.mp3", 3283555, "bd4edf542d4875e79de7aa70a2d64aaab84624b22c4bb60b311a2a8590a4fb0b"),
        t("Night in the Castle", "Kevin MacLeod", 189, 0.53f, "Comedy_mp3/Night%20in%20the%20Castle.mp3", 7567068, "1e5a5e015431db907e9c6f9e0a84e699b3a8d56d985a96c5369cf49eed5aa7d7"),
    ),
    Mood.Sleep to listOf(
        t("Mana Two - Part 1", "Kevin MacLeod", 234, 0.59f, "Miscellaneaous_Chill_mp3/Mana%20Two%20-%20Part%201.mp3", 9497023, "41047f29ea1679a0139947bde8864c7b38b3e97744285583efba5079a88f5a34"),
        t("Mana Two - Part 2", "Kevin MacLeod", 362, 0.48f, "Miscellaneaous_Chill_mp3/Mana%20Two%20-%20Part%202.mp3", 14617023, "68b491c3bd53f6acb63802c798832baddb61a609452658d586764dc1b03ed311"),
        t("Kalimba Relaxation Music", "Kevin MacLeod", 428, 0.44f, "Miscellaneaous_Chill_mp3/Kalimba%20Relaxation%20Music.mp3", 17257632, "96e24b49f4da2956bb626f1d7465b7cd7a0dc1e35565870c001e850b2140c6a0"),
    ),
    Mood.Jazz to listOf(
        t("Martini Sunset", "Anonymous", 174, 0.50f, "Miscellaneaous_Jazz_mp3/Martini%20Sunset.mp3", 5571850, "b9d12b5d59c187e07316cab61e82ccbea0f48f2f64a3e8062abbf1861acc7add"),
        t("Night in Venice", "Kevin MacLeod", 218, 0.27f, "Romantic_Sentimental_mp3/Night%20in%20Venice.mp3", 8860758, "c61435f6f86853b5aefcf4479f3a1266f8887da97d8022c8f1137798076129e4"),
        t("Compy Jazz", "Kevin MacLeod", 247, 0.57f, "Miscellaneaous_Jazz_mp3/Compy%20Jazz.mp3", 9895100, "bd7e017374891f01dc5ffad74880ecb773131ffe3706f60c49c1aa79cc2e3f24"),
        t("Fake It Til You Fake It", "Kevin MacLeod", 174, 0.57f, "Miscellaneaous_Jazz_mp3/Fake%20It%20Til%20You%20Fake%20It.mp3", 6949533, "12f4697e38c7fd9ec2f1f3f672eca4d23c5cea3f468caec3bdfbfa18d7f9439c"),
    ),
    Mood.Lofi to listOf(
        t("Study and Relax", "Kevin MacLeod", 223, 0.61f, "Featured_mp3/Study%20and%20Relax.mp3", 9070686, "9cba2a3c2d1c9d364220db1691f618a0f25b8d9cf6f2a857fe389ef614fd18a4"),
        t("3 am West End", "Statusq", 291, 0.68f, "Electronic_mp3/3%20am%20West%20End.mp3", 5826013, "590bb9833cfb0d6610a6ac00093f9b3d062d604863d6e44bdac61d526d33cab8"),
        t("Soundtrack From the Starcourt Mall", "Bryan Teoh", 217, 0.26f, "Miscellaneaous_Chill_mp3/Soundtrack%20From%20the%20Starcourt%20Mall.mp3", 4352052, "9199da36aefbe7974a75ad22084768ec77c1a98e14ac14ce36f193ece668b867"),
    ),
    Mood.Epic to listOf(
        t("Emotional Blockbuster 2", "Rafael Krux", 132, 0.23f, "Epic_Dramatic_mp3/Emotional%20Blockbuster%202.mp3", 5598069, "c852ba17efb6ea4967b60b533fac93770362c369ca9811c50f146cf855350f0d"),
        t("Rulers of Our Lands", "Rafael Krux", 139, 0.44f, "Epic_Dramatic_mp3/Rulers%20of%20Our%20Lands.mp3", 5887115, "f235254a60bf99b6b090de3e360de308edb38df2f441f0c112884f6f59ddf17f"),
        t("Video Game Blockbuster", "Rafael Krux", 143, 0.29f, "Epic_Dramatic_mp3/Video%20Game%20Blockbuster.mp3", 5702009, "c2f2e5010c6b62547c3b7eb9de14b58cb68b40fe036b8e6712a45a6a574c7262"),
        t("Epic Blockbuster 2", "Rafael Krux", 160, 0.21f, "Epic_Dramatic_mp3/Epic%20Blockbuster%202.mp3", 6706793, "092be72a6750f66979bea319a2d5b39731238da9e5e4118b70f2a00ae5e04fb7"),
    ),
)

/** Each kind of music is one download. */
val MUSIC: List<Pack> = TRACKS.map { (m, l) -> Pack("music-${m.name}", m.label, m.note, Kind.Music, emptySet(), l.map { it.part }) }
