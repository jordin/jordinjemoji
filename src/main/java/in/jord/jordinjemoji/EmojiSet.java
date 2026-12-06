package in.jord.jordinjemoji;

import java.io.BufferedInputStream;
import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.IntPredicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.DataFormatException;
import java.util.zip.Inflater;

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
    private static final int FORMAT = 2;
    private static final Pattern GRAPHEME = Pattern.compile("\\X");

    private final Data data;
    private final IntPredicate keepAsText;

    /** Everything read from emoji.dat. Shared by sets that differ only in options. */
    private record Data(int baseCodePoint, List<Emoji> emoji, Map<String, Emoji> bySequence,
                        Map<String, Emoji> byAlias, String[] aliasNames, int[] aliasIndexes,
                        int[] svgBlock, int[] svgOffset, int[] svgLength, byte[][] blocks) {
    }

    private EmojiSet(Data data, IntPredicate keepAsText) {
        this.data = data;
        this.keepAsText = keepAsText;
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
            return new EmojiSet(read(new DataInputStream(new BufferedInputStream(stream)), baseCodePoint), c -> false);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static Data read(DataInputStream in, int baseCodePoint) throws IOException {
        if (in.readInt() != MAGIC || in.readUnsignedByte() != FORMAT) {
            throw new IOException("emoji.dat has an unknown format");
        }

        int count = in.readUnsignedShort();
        int last = baseCodePoint + count - 1;
        if (baseCodePoint < 0 || last > Character.MAX_CODE_POINT
                || (baseCodePoint <= Character.MAX_SURROGATE && last >= Character.MIN_SURROGATE)) {
            throw new IllegalArgumentException("Code points " + Integer.toHexString(baseCodePoint) + ".."
                    + Integer.toHexString(last) + " aren't all valid characters");
        }

        String[] unicode = new String[count];
        String[] resource = new String[count];
        int[] svgBlock = new int[count];
        int[] svgOffset = new int[count];
        int[] svgLength = new int[count];
        for (int i = 0; i < count; i++) {
            unicode[i] = in.readUTF();
            resource[i] = in.readUTF();
            svgBlock[i] = in.readUnsignedShort();
            svgOffset[i] = in.readInt();
            svgLength[i] = in.readInt();
        }

        @SuppressWarnings("unchecked")
        List<String>[] aliases = new List[count];
        String[] aliasNames = new String[in.readInt()];
        int[] aliasIndexes = new int[aliasNames.length];
        for (int i = 0; i < aliasNames.length; i++) {
            aliasNames[i] = in.readUTF();
            aliasIndexes[i] = in.readUnsignedShort();
            if (aliases[aliasIndexes[i]] == null) {
                aliases[aliasIndexes[i]] = new ArrayList<>(2);
            }
            aliases[aliasIndexes[i]].add(aliasNames[i]);
        }

        byte[][] blocks = new byte[in.readUnsignedShort()][];
        for (int i = 0; i < blocks.length; i++) {
            in.readInt(); // inflated length; each SVG's offset and length are enough
            blocks[i] = new byte[in.readInt()];
            in.readFully(blocks[i]);
        }

        Emoji[] emoji = new Emoji[count];
        Map<String, Emoji> bySequence = new HashMap<>(count * 2);
        for (int i = 0; i < count; i++) {
            emoji[i] = new Emoji(baseCodePoint + i, unicode[i], resource[i],
                    aliases[i] == null ? List.of() : List.copyOf(aliases[i]));
            bySequence.put(key(unicode[i]), emoji[i]);
        }

        Map<String, Emoji> byAlias = new HashMap<>(aliasNames.length * 2);
        for (int i = 0; i < aliasNames.length; i++) {
            byAlias.put(aliasNames[i], emoji[aliasIndexes[i]]);
        }

        return new Data(baseCodePoint, Collections.unmodifiableList(Arrays.asList(emoji)), bySequence, byAlias,
                aliasNames, aliasIndexes, svgBlock, svgOffset, svgLength, blocks);
    }

    /**
     * The same set, except that a symbol which is text by default (©, ™, ♀, ❤: one code point that isn't
     * {@code Emoji_Presentation}) stays text when {@code keepAsText} accepts it, for example when the font can
     * draw it. Written with {@code U+FE0F} ({@code ❤️}) or by name ({@code :heart:}) it is still an emoji.
     */
    public EmojiSet keepingTextSymbols(IntPredicate keepAsText) {
        return new EmojiSet(this.data, keepAsText);
    }

    public int baseCodePoint() {
        return this.data.baseCodePoint();
    }

    public int size() {
        return this.data.emoji().size();
    }

    /** Every emoji, in code point order. */
    public List<Emoji> all() {
        return this.data.emoji();
    }

    /** Whether {@code codePoint} is one of this set's private-use code points. */
    public boolean contains(int codePoint) {
        return codePoint >= this.data.baseCodePoint() && codePoint - this.data.baseCodePoint() < this.size();
    }

    /** The emoji for one of this set's private-use code points, or null. */
    public Emoji byCodePoint(int codePoint) {
        return this.contains(codePoint) ? this.data.emoji().get(codePoint - this.data.baseCodePoint()) : null;
    }

    /**
     * The emoji for exactly this Unicode sequence (with or without {@code U+FE0F}), or null. Null too for a
     * text-presentation request ({@code U+FE0E}) and for a symbol kept as text (see {@link #keepingTextSymbols}).
     */
    public Emoji find(CharSequence sequence) {
        String text = sequence.toString();
        if (text.indexOf('︎') >= 0 || this.keptAsText(text)) {
            return null;
        }
        return this.data.bySequence().get(key(text));
    }

    private boolean keptAsText(String text) {
        if (text.isEmpty()) {
            return false;
        }
        int codePoint = text.codePointAt(0);
        return Character.charCount(codePoint) == text.length() && !Character.isEmojiPresentation(codePoint)
                && this.keepAsText.test(codePoint);
    }

    /**
     * The emoji named {@code name} (without colons), or null. A skin tone can follow a bar, as emoji-java allowed:
     * {@code wave|type_4}, with {@code type_1_2} and {@code type_3} to {@code type_6}.
     */
    public Emoji alias(String name) {
        int bar = name.indexOf('|');
        if (bar < 0) {
            return this.data.byAlias().get(name);
        }

        Emoji base = this.data.byAlias().get(name.substring(0, bar));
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
        return this.data.bySequence().get(plain.substring(0, split) + Character.toString(modifier)
                + plain.substring(split));
    }

    /**
     * Emoji whose names match {@code query}, best first, at most {@code limit}: an exact name, then names that start
     * with it, then names with a word that starts with it ({@code face} finds {@code melting_face}). Shorter names
     * rank first within each group. Meant for {@code :} suggestions as someone types.
     */
    public List<Emoji> search(String query, int limit) {
        if (query.isEmpty() || limit <= 0) {
            return List.of();
        }

        record Hit(int rank, int length, int order, Emoji emoji) {
        }
        List<Hit> hits = new ArrayList<>();
        String[] names = this.data.aliasNames();
        for (int i = 0; i < names.length; i++) {
            String name = names[i];
            int rank = name.equals(query) ? 0 : name.startsWith(query) ? 1 : name.contains("_" + query) ? 2 : -1;
            if (rank >= 0) {
                hits.add(new Hit(rank, name.length(), i, this.data.emoji().get(this.data.aliasIndexes()[i])));
            }
        }
        hits.sort(Comparator.comparingInt(Hit::rank).thenComparingInt(Hit::length).thenComparingInt(Hit::order));

        Set<Emoji> found = new LinkedHashSet<>();
        for (Hit hit : hits) {
            if (found.add(hit.emoji()) && found.size() == limit) {
                break;
            }
        }
        return List.copyOf(found);
    }

    /** The emoji's SVG, byte for byte as twemoji ships it. */
    public byte[] svg(Emoji emoji) {
        int index = emoji.codePoint() - this.data.baseCodePoint();
        if (!this.contains(emoji.codePoint()) || !this.data.emoji().get(index).equals(emoji)) {
            throw new IllegalArgumentException(emoji + " isn't from this set");
        }

        int offset = this.data.svgOffset()[index];
        byte[] inflated = new byte[offset + this.data.svgLength()[index]];
        Inflater inflater = new Inflater();
        try {
            inflater.setInput(this.data.blocks()[this.data.svgBlock()[index]]);
            for (int done = 0; done < inflated.length; ) {
                int read = inflater.inflate(inflated, done, inflated.length - done);
                if (read == 0 && (inflater.finished() || inflater.needsInput())) {
                    throw new IllegalStateException("emoji.dat is damaged at " + emoji.resource());
                }
                done += read;
            }
        } catch (DataFormatException e) {
            throw new IllegalStateException("emoji.dat is damaged at " + emoji.resource(), e);
        } finally {
            inflater.end();
        }
        return Arrays.copyOfRange(inflated, offset, inflated.length);
    }

    /** The emoji's SVG as a stream. */
    public InputStream openSvg(Emoji emoji) {
        return new ByteArrayInputStream(this.svg(emoji));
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
