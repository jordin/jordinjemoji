package in.jord.jordinjemoji;

import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.net.URL;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The bundled emoji: twemoji artwork with names, each given a private-use code point so text can carry an emoji
 * as a single character.
 *
 * <p>Lookups ignore variation selector 16 ({@code U+FE0F}), which text often drops or adds, and refuse
 * sequences that ask for text presentation ({@code U+FE0E}). Instances are immutable and thread-safe.</p>
 */
public final class EmojiSet {
    /** The first code point of Supplementary Private Use Area-A. */
    public static final int DEFAULT_BASE_CODE_POINT = 0xF0000;

    private static final int MAGIC = 0x4A454D4A;
    private static final int FORMAT = 1;
    private static final Pattern GRAPHEME = Pattern.compile("\\X");

    private final int baseCodePoint;
    private final List<Emoji> emoji;
    private final Map<String, Emoji> bySequence;
    private final Map<String, Emoji> byAlias;

    private EmojiSet(int baseCodePoint, List<Emoji> emoji, Map<String, Emoji> byAlias) {
        this.baseCodePoint = baseCodePoint;
        this.emoji = emoji;
        this.byAlias = byAlias;
        this.bySequence = new HashMap<>(emoji.size() * 2);
        for (Emoji each : emoji) {
            this.bySequence.put(key(each.unicode()), each);
        }
    }

    private static final class Bundled {
        private static final EmojiSet INSTANCE = load(DEFAULT_BASE_CODE_POINT);
    }

    /** The bundled set at {@link #DEFAULT_BASE_CODE_POINT}, loaded once. */
    public static EmojiSet bundled() {
        return Bundled.INSTANCE;
    }

    /** Load the bundled set with its code points starting at {@code baseCodePoint}. */
    public static EmojiSet load(int baseCodePoint) {
        try (InputStream stream = EmojiSet.class.getResourceAsStream("emoji.dat")) {
            if (stream == null) {
                throw new IllegalStateException("emoji.dat is missing from the jar");
            }
            return read(new DataInputStream(new BufferedInputStream(stream)), baseCodePoint);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static EmojiSet read(DataInputStream data, int baseCodePoint) throws IOException {
        if (data.readInt() != MAGIC || data.readUnsignedByte() != FORMAT) {
            throw new IOException("emoji.dat has an unknown format");
        }

        int count = data.readUnsignedShort();
        int last = baseCodePoint + count - 1;
        if (baseCodePoint < 0 || last > Character.MAX_CODE_POINT
                || (baseCodePoint <= Character.MAX_SURROGATE && last >= Character.MIN_SURROGATE)) {
            throw new IllegalArgumentException("Code points " + Integer.toHexString(baseCodePoint) + ".."
                    + Integer.toHexString(last) + " aren't all valid characters");
        }

        String[] unicode = new String[count];
        String[] resource = new String[count];
        for (int i = 0; i < count; i++) {
            unicode[i] = data.readUTF();
            resource[i] = data.readUTF();
        }

        @SuppressWarnings("unchecked")
        List<String>[] aliases = new List[count];
        String[] aliasNames = new String[data.readInt()];
        int[] aliasIndexes = new int[aliasNames.length];
        for (int i = 0; i < aliasNames.length; i++) {
            aliasNames[i] = data.readUTF();
            aliasIndexes[i] = data.readUnsignedShort();
            if (aliases[aliasIndexes[i]] == null) {
                aliases[aliasIndexes[i]] = new ArrayList<>(2);
            }
            aliases[aliasIndexes[i]].add(aliasNames[i]);
        }

        Emoji[] emoji = new Emoji[count];
        for (int i = 0; i < count; i++) {
            emoji[i] = new Emoji(baseCodePoint + i, unicode[i], resource[i],
                    aliases[i] == null ? List.of() : List.copyOf(aliases[i]));
        }

        Map<String, Emoji> byAlias = new HashMap<>(aliasNames.length * 2);
        for (int i = 0; i < aliasNames.length; i++) {
            byAlias.put(aliasNames[i], emoji[aliasIndexes[i]]);
        }

        return new EmojiSet(baseCodePoint, Collections.unmodifiableList(Arrays.asList(emoji)), byAlias);
    }

    public int baseCodePoint() {
        return this.baseCodePoint;
    }

    public int size() {
        return this.emoji.size();
    }

    /** Every emoji, in code point order. */
    public List<Emoji> all() {
        return this.emoji;
    }

    /** Whether {@code codePoint} is one of this set's private-use code points. */
    public boolean contains(int codePoint) {
        return codePoint >= this.baseCodePoint && codePoint - this.baseCodePoint < this.emoji.size();
    }

    /** The emoji for one of this set's private-use code points, or null. */
    public Emoji byCodePoint(int codePoint) {
        return this.contains(codePoint) ? this.emoji.get(codePoint - this.baseCodePoint) : null;
    }

    /** The emoji for exactly this Unicode sequence (with or without {@code U+FE0F}), or null. */
    public Emoji find(CharSequence sequence) {
        String text = sequence.toString();
        return text.indexOf('︎') >= 0 ? null : this.bySequence.get(key(text));
    }

    /**
     * The emoji named {@code name} (without colons), or null. A skin tone can follow a bar, as emoji-java allowed:
     * {@code wave|type_4}, with {@code type_1_2} and {@code type_3} to {@code type_6}.
     */
    public Emoji alias(String name) {
        int bar = name.indexOf('|');
        if (bar < 0) {
            return this.byAlias.get(name);
        }

        Emoji base = this.byAlias.get(name.substring(0, bar));
        int modifier = switch (name.substring(bar + 1)) {
            case "type_1_2" -> 0x1F3FB;
            case "type_3" -> 0x1F3FC;
            case "type_4" -> 0x1F3FD;
            case "type_5" -> 0x1F3FE;
            case "type_6" -> 0x1F3FF;
            default -> -1;
        };
        return base == null || modifier < 0 ? null : this.withSkinTone(base, modifier);
    }

    /**
     * {@code emoji} with a skin tone modifier ({@code U+1F3FB} to {@code U+1F3FF}), or null if there's no such
     * artwork. The modifier goes after the first code point, so this works for ZWJ sequences such as 👩‍💻 too.
     */
    public Emoji withSkinTone(Emoji emoji, int modifier) {
        String plain = key(emoji.unicode());
        int split = Character.charCount(plain.codePointAt(0));
        return this.bySequence.get(plain.substring(0, split) + Character.toString(modifier) + plain.substring(split));
    }

    /** The emoji's SVG on the classpath. */
    public URL svg(Emoji emoji) {
        return EmojiSet.class.getResource("svg/" + emoji.resource());
    }

    /** Open the emoji's SVG. The caller closes it. */
    public InputStream openSvg(Emoji emoji) {
        return EmojiSet.class.getResourceAsStream("svg/" + emoji.resource());
    }

    /**
     * Replace every {@code :alias:} and every emoji with artwork by its private-use code point. A sequence without
     * artwork (an unknown ZWJ sequence, a flag the set lacks) stays as it was, whole.
     */
    public String toCodePoints(CharSequence text) {
        String unicode = this.expandAliases(text.toString());
        StringBuilder out = null;
        int copied = 0;
        Matcher graphemes = GRAPHEME.matcher(unicode);

        while (graphemes.find()) {
            int start = graphemes.start();
            int first = unicode.codePointAt(start);
            if (first < 0x80 && graphemes.end() == start + 1) {
                continue;
            }

            int end = coreEnd(unicode, start, graphemes.end());
            Emoji found = this.find(unicode.substring(start, end));
            if (found != null) {
                if (out == null) {
                    out = new StringBuilder(unicode.length());
                }
                out.append(unicode, copied, start).appendCodePoint(found.codePoint());
                copied = end;
            }
        }

        return out == null ? unicode : out.append(unicode, copied, unicode.length()).toString();
    }

    /**
     * Where the emoji part of a grapheme ends: trailing marks that aren't emoji components (a combining accent
     * after an emoji) stay text.
     */
    public static int coreEnd(CharSequence text, int start, int end) {
        int firstEnd = start + Character.charCount(Character.codePointAt(text, start));
        while (end > firstEnd) {
            int last = Character.codePointBefore(text, end);
            if (last == 0xFE0E || Character.isEmoji(last) || Character.isEmojiComponent(last)) {
                break;
            }
            end -= Character.charCount(last);
        }
        return end;
    }

    private String expandAliases(String text) {
        int colon = text.indexOf(':');
        if (colon < 0) {
            return text;
        }

        StringBuilder out = new StringBuilder(text.length());
        int copied = 0;
        while (colon >= 0) {
            int close = text.indexOf(':', colon + 2);
            if (close < 0) {
                break;
            }
            Emoji found = this.alias(text.substring(colon + 1, close));
            if (found == null) {
                colon = text.indexOf(':', colon + 1);
                continue;
            }
            out.append(text, copied, colon).append(found.unicode());
            copied = close + 1;
            colon = text.indexOf(':', copied);
        }
        return out.append(text, copied, text.length()).toString();
    }

    private static String key(String sequence) {
        return sequence.indexOf('️') < 0 ? sequence : sequence.replace("️", "");
    }
}
