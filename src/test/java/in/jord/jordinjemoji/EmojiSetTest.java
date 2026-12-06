package in.jord.jordinjemoji;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.IOException;
import java.io.InputStream;
import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class EmojiSetTest {
    private static final EmojiSet SET = EmojiSet.bundled();

    @Test
    void everyEmojiHasItsArtworkAndItsOwnCodePoint() throws IOException {
        assertTrue(SET.size() >= 4000, "only " + SET.size() + " emoji: was the twemoji submodule checked out?");
        Set<String> sequences = new HashSet<>();
        for (int i = 0; i < SET.size(); i++) {
            Emoji emoji = SET.all().get(i);
            assertEquals(SET.baseCodePoint() + i, emoji.codePoint());
            assertSame(emoji, SET.byCodePoint(emoji.codePoint()));
            assertSame(emoji, SET.find(emoji.unicode()));
            assertTrue(sequences.add(emoji.unicode()), emoji.unicode());
            try (InputStream svg = SET.openSvg(emoji)) {
                assertNotNull(svg, emoji.resource());
                assertTrue(new String(svg.readNBytes(256)).contains("<svg"), emoji.resource());
            }
        }
        assertFalse(SET.contains(SET.baseCodePoint() - 1));
        assertFalse(SET.contains(SET.baseCodePoint() + SET.size()));
        assertNull(SET.byCodePoint('a'));
    }

    @ParameterizedTest
    @CsvSource({
            // Common names, and the ones emoji-java used.
            "thinking, 🤔", "+1, 👍", "thumbsup, 👍", "heart, ❤️", "black_chess_pawn, ♟️",
            "permanent_paper_sign, ♾️", "waving_black_flag, 🏴", "runner, 🏃", "pirate_flag, 🏴\u200D☠️",
            "woman_technologist, 👩\u200D💻",
            // Newer emoji, by their Unicode names.
            "melting_face, 🫠", "shaking_face, 🫨", "face_with_bags_under_eyes, 🫩", "fingerprint, 🫆",
            "flag_canada, 🇨🇦", "keycap_hash, #️⃣",
            // Skin tones, the emoji-java way.
            "wave|type_4, 👋🏽", "woman_technologist|type_6, 👩🏿\u200D💻", "+1|type_1_2, 👍🏻"
    })
    void namesFindTheirEmoji(String name, String unicode) {
        Emoji emoji = SET.alias(name);
        assertNotNull(emoji, name);
        assertSame(SET.find(unicode), emoji);
    }

    @ParameterizedTest
    @ValueSource(strings = {"not_an_emoji", "thinking|type_9", "", "|type_4", "Thinking"})
    void unknownNamesFindNothing(String name) {
        assertNull(SET.alias(name));
    }

    @Test
    void variationSelectorsAreOptionalButTextPresentationIsRespected() {
        assertSame(SET.find("❤"), SET.find("❤️"));
        assertSame(SET.find("1⃣"), SET.find("1️⃣"));
        assertNull(SET.find("❤\uFE0E"));
    }

    @ParameterizedTest
    @CsvSource(delimiterString = " => ", value = {
            "x :thinking: y => x {🤔} y",
            "12:34:56 :thinking: => 12:34:56 {🤔}",
            "a::heart::thinking:b => a:{❤️}{🤔}b",
            ":wave|type_4: :wave:🏽 => {👋🏽} {👋🏽}",
            ":woman:\u200D:computer: => {👩\u200D💻}",
            "🏃🏽\u200D♀️\u0301 done => {🏃🏽\u200D♀️}\u0301 done",
            "🤔\u200D🤔 :not_an_emoji: ❤\uFE0E => 🤔\u200D🤔 :not_an_emoji: ❤\uFE0E",
            "🏴\uDB40\uDC75\uDB40\uDC73\uDB40\uDC74\uDB40\uDC78\uDB40\uDC7F => 🏴\uDB40\uDC75\uDB40\uDC73\uDB40\uDC74\uDB40\uDC78\uDB40\uDC7F",
            "🏴\uDB40\uDC67\uDB40\uDC62\uDB40\uDC73\uDB40\uDC63\uDB40\uDC74\uDB40\uDC7F => {🏴\uDB40\uDC67\uDB40\uDC62\uDB40\uDC73\uDB40\uDC63\uDB40\uDC74\uDB40\uDC7F}",
            "plain text, 1 2 3 # * => plain text, 1 2 3 # *"
    })
    void toCodePointsReplacesWholeEmojiOnly(String text, String expected) {
        StringBuilder want = new StringBuilder();
        for (int i = 0; i < expected.length(); i++) {
            if (expected.charAt(i) == '{') {
                int close = expected.indexOf('}', i);
                want.appendCodePoint(SET.find(expected.substring(i + 1, close)).codePoint());
                i = close;
            } else {
                want.append(expected.charAt(i));
            }
        }
        assertEquals(want.toString(), SET.toCodePoints(text));
    }

    @Test
    void anotherBaseShiftsEveryCodePoint() {
        EmojiSet bmp = EmojiSet.load(0xE000);
        assertEquals(0xE000, bmp.baseCodePoint());
        assertEquals(SET.find("🤔").codePoint() - SET.baseCodePoint() + 0xE000, bmp.find("🤔").codePoint());
    }
}
