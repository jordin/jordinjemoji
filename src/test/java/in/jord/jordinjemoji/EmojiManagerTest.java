package in.jord.jordinjemoji;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

class EmojiManagerTest {
    @Test
    void findsEmojiOnTheClasspathAndMapsThem() {
        EmojiManager manager = new EmojiManager();

        Assertions.assertEquals(2, manager.getEmojiCount());

        // Both the unicode emoji and its :alias: (parsed by emoji-java, which reads its list with org.json).
        String converted = manager.convertEmojiToCodePoints("hi 😀 :grinning: 👍🏽");
        int[] codePoints = converted.codePoints().filter(manager::hasCodePoint).toArray();
        Assertions.assertEquals(3, codePoints.length, converted);

        for (int codePoint : codePoints) {
            String resource = manager.getResource(codePoint);
            Assertions.assertTrue(resource.equals("1f600.svg") || resource.equals("1f44d-1f3fd.svg"), resource);
            Assertions.assertNotNull(manager.getResourceAsUrl(resource));
        }
    }
}
