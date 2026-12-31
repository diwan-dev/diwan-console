// --- about start ---
// desc: How many columns a text takes on a screen.
// outline: CharacterWidth, of, ofCodePoint, isWide, isKana
// --- about end ---
package org.aristonis.diwan.console.internal.style;

/**
 * Counts the columns of a text, one code point at a time. Marks without a width of their own and
 * format characters take none; Han, Kana, Hangul, their punctuation, full-width forms, wide
 * symbols and the code points {@code U+1F300} to {@code U+1FAFF} take two; every other code
 * point takes one.
 */
final class CharacterWidth {

    private static final int CJK_PUNCTUATION_FIRST = 0x3000;
    private static final int CJK_PUNCTUATION_LAST = 0x303E;
    private static final int HALF_WIDTH_FIRST = 0xFF61;
    private static final int HALF_WIDTH_LAST = 0xFFDC;
    private static final int FULL_WIDTH_FIRST = 0xFF01;
    private static final int FULL_WIDTH_LAST = 0xFF60;
    private static final int FULL_WIDTH_SIGN_FIRST = 0xFFE0;
    private static final int FULL_WIDTH_SIGN_LAST = 0xFFE6;
    // The vowels and final consonants of Korean written letter by letter join the first one.
    private static final int JOINED_HANGUL_FIRST = 0x1160;
    private static final int JOINED_HANGUL_LAST = 0x11FF;
    private static final int SQUARED_WORD_FIRST = 0x1F191;
    private static final int SQUARED_WORD_LAST = 0x1F19A;
    private static final int PICTURE_FIRST = 0x1F300;
    private static final int PICTURE_LAST = 0x1FAFF;
    // Symbols and emoji that Unicode calls wide and that stand outside the picture range.
    private static final String WIDE_SYMBOLS =
            "\uD83C\uDC04\uD83C\uDCCF\uD83C\uDD8E"
            + "\u231A\u231B\u2329\u232A\u23E9\u23EA\u23EB\u23EC\u23F0\u23F3\u25FD\u25FE"
            + "\u2614\u2615\u2648\u2649\u264A\u264B\u264C\u264D\u264E\u264F\u2650\u2651"
            + "\u2652\u2653\u267F\u2693\u26A1\u26AA\u26AB\u26BD\u26BE\u26C4\u26C5\u26CE"
            + "\u26D4\u26EA\u26F2\u26F3\u26F5\u26FA\u26FD\u2705\u270A\u270B\u2728\u274C"
            + "\u274E\u2753\u2754\u2755\u2757\u2795\u2796\u2797\u27B0\u27BF\u2B1B\u2B1C"
            + "\u2B50\u2B55";

    private CharacterWidth() {
    }

    /**
     * Counts the columns of a text.
     *
     * @param text the text, without line breaks or control characters
     * @return the number of columns
     * @throws NullPointerException if {@code text} is {@code null}
     */
    static int of(String text) {
        int width = 0;
        int index = 0;
        while (index < text.length()) {
            int codePoint = text.codePointAt(index);
            width += ofCodePoint(codePoint);
            index += Character.charCount(codePoint);
        }
        return width;
    }

    private static int ofCodePoint(int codePoint) {
        if (codePoint >= JOINED_HANGUL_FIRST && codePoint <= JOINED_HANGUL_LAST) {
            return 0;
        }
        switch (Character.getType(codePoint)) {
            case Character.NON_SPACING_MARK:
            case Character.ENCLOSING_MARK:
            case Character.FORMAT:
                return 0;
            default:
                return isWide(codePoint) ? 2 : 1;
        }
    }

    private static boolean isWide(int codePoint) {
        // Asked first, because these letters are Kana or Hangul by script and yet narrow.
        if (codePoint >= HALF_WIDTH_FIRST && codePoint <= HALF_WIDTH_LAST) {
            return false;
        }
        Character.UnicodeScript script = Character.UnicodeScript.of(codePoint);
        return script == Character.UnicodeScript.HAN
                || script == Character.UnicodeScript.HANGUL
                || isKana(codePoint, script)
                || codePoint >= CJK_PUNCTUATION_FIRST && codePoint <= CJK_PUNCTUATION_LAST
                || codePoint >= FULL_WIDTH_FIRST && codePoint <= FULL_WIDTH_LAST
                || codePoint >= FULL_WIDTH_SIGN_FIRST && codePoint <= FULL_WIDTH_SIGN_LAST
                || codePoint >= SQUARED_WORD_FIRST && codePoint <= SQUARED_WORD_LAST
                || codePoint >= PICTURE_FIRST && codePoint <= PICTURE_LAST
                || WIDE_SYMBOLS.indexOf(codePoint) >= 0;
    }

    // The blocks are asked too: the long vowel mark of Kana belongs to no single script.
    private static boolean isKana(int codePoint, Character.UnicodeScript script) {
        Character.UnicodeBlock block = Character.UnicodeBlock.of(codePoint);
        return script == Character.UnicodeScript.HIRAGANA
                || script == Character.UnicodeScript.KATAKANA
                || block == Character.UnicodeBlock.HIRAGANA
                || block == Character.UnicodeBlock.KATAKANA;
    }
}
