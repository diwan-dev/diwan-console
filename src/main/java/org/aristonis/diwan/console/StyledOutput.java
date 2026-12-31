// --- about start ---
// desc: The coloured status lines and the table of one run.
// outline: StyledOutput, info, comment, success, warn, error, table
// --- about end ---
package org.aristonis.diwan.console;

import java.io.PrintWriter;
import java.util.List;
import org.aristonis.diwan.console.internal.style.LineStyle;
import org.aristonis.diwan.console.internal.style.StyledLines;
import org.aristonis.diwan.console.internal.style.TableText;

/**
 * Writes status lines and tables for one run; {@link CommandRun#styled()} gives it.
 *
 * <p>{@code warn} and {@code error} write to {@link CommandRun#errors()}, everything else to
 * {@link CommandRun#output()}, so a quiet run drops only the latter. A text has colour only when
 * the writer it goes to takes colour. No writer is flushed or closed.
 *
 * <p>A text is printed as data: it is split at its line breaks, a tab becomes a space, and
 * control characters and the characters that override the direction of text are removed, so it
 * cannot move the cursor or set a colour. To write such characters, use the writers of the run.
 *
 * <p>Thread safety: as that of the run it comes from.
 */
public final class StyledOutput {

    private final PrintWriter output;
    private final PrintWriter errors;
    private final boolean colorOutput;
    private final boolean colorErrors;

    StyledOutput(PrintWriter output, PrintWriter errors, boolean colorOutput,
            boolean colorErrors) {
        this.output = output;
        this.errors = errors;
        this.colorOutput = colorOutput;
        this.colorErrors = colorErrors;
    }

    /**
     * Writes a green line to the output.
     *
     * @param text the text
     * @throws NullPointerException if {@code text} is {@code null}
     */
    public void info(String text) {
        StyledLines.print(text, LineStyle.INFO, colorOutput, output);
    }

    /**
     * Writes a yellow line to the output.
     *
     * @param text the text
     * @throws NullPointerException if {@code text} is {@code null}
     */
    public void comment(String text) {
        StyledLines.print(text, LineStyle.COMMENT, colorOutput, output);
    }

    /**
     * Writes a bold green line to the output.
     *
     * @param text the text
     * @throws NullPointerException if {@code text} is {@code null}
     */
    public void success(String text) {
        StyledLines.print(text, LineStyle.SUCCESS, colorOutput, output);
    }

    /**
     * Writes a yellow line to the errors.
     *
     * @param text the text
     * @throws NullPointerException if {@code text} is {@code null}
     */
    public void warn(String text) {
        StyledLines.print(text, LineStyle.WARN, colorErrors, errors);
    }

    /**
     * Writes a white on red line to the errors.
     *
     * <p>This method only prints: unlike the Kotlin function of the same name, it does not throw
     * and the command goes on.
     *
     * @param text the text
     * @throws NullPointerException if {@code text} is {@code null}
     */
    public void error(String text) {
        StyledLines.print(text, LineStyle.ERROR, colorErrors, errors);
    }

    /**
     * Writes a table with plain borders to the output, without colour. A row shorter than the
     * table is filled with empty cells, and a row longer than the headers adds columns. A
     * {@code null} value, or one whose {@code toString} gives {@code null}, is an empty cell. A
     * line break in a cell makes its row taller, and nothing is wrapped or cut.
     *
     * <p>Every line is as wide as the longest cell of each column, and all rows are held in
     * memory, so the caller limits long values and many rows first.
     *
     * @param headers the headers; empty for a table of rows alone
     * @param rows the rows; with no header and no cell, nothing is written
     * @throws NullPointerException if {@code headers}, {@code rows} or a row is {@code null}
     */
    public void table(List<String> headers, List<? extends List<?>> rows) {
        for (String line : TableText.lines(headers, rows)) {
            output.println(line);
        }
    }
}
