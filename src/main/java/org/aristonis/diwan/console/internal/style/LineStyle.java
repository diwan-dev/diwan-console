// --- about start ---
// desc: The kinds of status line and the terminal code of the colour of each.
// outline: LineStyle, code
// --- about end ---
package org.aristonis.diwan.console.internal.style;

/**
 * The kind of a status line, which decides its colour.
 */
public enum LineStyle {

    /** Green. */
    INFO("32"),

    /** Yellow. */
    COMMENT("33"),

    /** Bold green. */
    SUCCESS("32;1"),

    /** Yellow. */
    WARN("33"),

    /** White on red. */
    ERROR("37;41");

    private final String code;

    LineStyle(String code) {
        this.code = code;
    }

    String code() {
        return code;
    }
}
