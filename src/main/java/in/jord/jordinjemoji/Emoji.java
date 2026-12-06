package in.jord.jordinjemoji;

import java.util.List;

/**
 * One emoji that has artwork.
 *
 * @param codePoint the private-use code point that stands for it in converted text
 * @param unicode   its fully-qualified Unicode sequence, e.g. {@code "❤️"}
 * @param resource  its SVG's file name, e.g. {@code "2764.svg"}
 * @param aliases   names that work as {@code :alias:}, best first (may be empty)
 */
public record Emoji(int codePoint, String unicode, String resource, List<String> aliases) {
}
