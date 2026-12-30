package app.bookworm.data

/** Which way a piece of writing runs. */
object Script {
    fun rtl(c: Char) = when (Character.getDirectionality(c)) { Character.DIRECTIONALITY_RIGHT_TO_LEFT, Character.DIRECTIONALITY_RIGHT_TO_LEFT_ARABIC -> true; else -> false }

    /** Whether most of the letters are of a script written from right to left. */
    fun rtl(s: CharSequence): Boolean { var r = 0; var all = 0; for (c in s) if (c.isLetter()) { all++; if (rtl(c)) r++ }; return r * 2 > all }

    fun rtl(book: List<Chapter>): Boolean = rtl(book.asSequence().filter { it.body.length > 40 }.take(8).joinToString(" ") { it.body.take(2500) }.ifEmpty { book.joinToString(" ") { it.body.take(2500) } })

    fun arabic(s: CharSequence) = s.any { it in '\u0600'..'\u06FF' || it in '\u0750'..'\u077F' || it in '\uFB50'..'\uFDFF' || it in '\uFE70'..'\uFEFC' }

    /** Letters that Urdu has and Arabic and Persian do not; Urdu is read in the hanging Nastaliq hand. */
    fun urdu(s: CharSequence): Boolean { var u = 0; var n = 0; for (c in s) if (rtl(c)) { n++; if (c in "\u0679\u0688\u0691\u06BA\u06BE\u06C1\u06C2\u06C3\u06D2\u06D3") u++ }; return u * 40 > n }

    /** Old Arabic text files say nothing about their encoding, but "al" (\u0627\u0644) starts so many words that it gives them away. */
    fun oldArabic(b: ByteArray): Boolean { var al = 0; var high = 0; val n = minOf(b.size, 40_000); for (i in 0 until n) if (b[i] < 0) { high++; if (i + 1 < n && b[i] == 0xC7.toByte() && b[i + 1] == 0xE1.toByte()) al++ }; return high > n / 3 && al * 50 > high }
}
