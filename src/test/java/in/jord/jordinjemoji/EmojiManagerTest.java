package in.jord.jordinjemoji;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

class EmojiManagerTest {
    @Test
    void findsTheBundledTwemojiAndMapsThem() {
        EmojiManager manager = new EmojiManager();

        // The twemoji submodule (src/main/resources/twemoji) must be checked out: without it the jar has no artwork.
        Assertions.assertTrue(manager.getEmojiCount() > 3000, "only " + manager.getEmojiCount() + " emoji found");

        // A unicode emoji, an :alias: (parsed by emoji-java, which reads its list with org.json) and a skin tone.
        String converted = manager.convertEmojiToCodePoints("hi 🤔 :thinking: 👋🏽");
        int[] codePoints = converted.codePoints().filter(manager::hasCodePoint).toArray();
        Assertions.assertEquals(3, codePoints.length, converted);
        Assertions.assertEquals("1f914.svg", manager.getResource(codePoints[0]));
        Assertions.assertEquals("1f914.svg", manager.getResource(codePoints[1]));
        Assertions.assertEquals("1f44b-1f3fd.svg", manager.getResource(codePoints[2]));
        Assertions.assertNotNull(manager.getResourceAsUrl("1f914.svg"));
    }
}
