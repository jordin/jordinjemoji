# To do

## Newer emoji (parked 2026-12-04)

Emoji up to about 2019 work. For newer ones, two things have to change together:

- **Artwork.** `src/main/resources/twemoji` is Twitter's twemoji at `cf0abdf`, unmaintained since 2023. The
  maintained fork is `jdecked/twemoji` (Unicode 15-16, some redrawn images).
- **The emoji list.** emoji-java 5.1.1 maps emoji and `:aliases:` to code points and knows nothing past about 2019;
  it is abandoned. Swap it for a maintained list, or the new artwork is never reached.

Then check: the private code points come from the order of the artwork files, so new artwork renumbers them (they
are assigned at startup, so probably fine), and run Energetic's emoji tests (`EmojiHelperTest`, the TTF tests).
