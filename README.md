# jordinjemoji

Emoji for Java text rendering: every [twemoji](https://github.com/jdecked/twemoji) emoji (Unicode 17) with its
artwork and names, each given a private-use code point so a string can carry an emoji as one character.

No runtime dependencies. The artwork and names are baked into one resource when the jar is built, so loading is
one read: no classpath scanning or JSON parsing. The SVGs are stored byte for byte, deflated together in 64 KiB
blocks (2 MB instead of 5 MB as separate files); reading one inflates one block, well under a millisecond.

```java
EmojiSet emoji = EmojiSet.bundled();

String text = emoji.toCodePoints("gg :thinking: 👋🏽");   // emoji become private-use code points
Emoji thinking = emoji.alias("thinking");                  // also "wave|type_4" for a skin tone
Emoji wave = emoji.find("👋🏽");                             // U+FE0F optional; U+FE0E (text style) refused
byte[] svg = emoji.svg(emoji.byCodePoint(text.codePointAt(3))); // SVG bytes; render them however you like
List<Emoji> hits = emoji.search("thi", 8);              // for :thi suggestions: 🤔 first
EmojiSet symbols = emoji.keepingTextSymbols(font::canDisplay); // ©, ™, ❤ stay text where the font has them
```

Names come from gemoji (what GitHub, Slack and most chat apps use), then emoji-java's (so old names keep working),
then Unicode's own names in snake case (`melting_face`, `flag_canada`). Sequences without artwork, such as an
unknown ZWJ sequence or a missing flag, are left alone whole, never half converted.

Java 21. Maven: `in.jord:jordinjemoji:1.1.0`.

## Building

```sh
git submodule update --init --depth 1   # the artwork; the build fails without it
./gradlew build
```

To update the emoji: move the `twemoji` submodule to a newer jdecked/twemoji tag and refresh the files in
[`data/`](data/README.md).

## Licences

Emoji artwork: © Twitter, Inc and other contributors, [CC-BY 4.0](https://creativecommons.org/licenses/by/4.0/)
(jdecked/twemoji). Name data: gemoji and emoji-java (MIT), Unicode emoji data
([Unicode License v3](https://www.unicode.org/license.txt)). The jar carries these credits in `META-INF/NOTICE`.

Version 0.x was a different API (`EmojiManager`, built on emoji-java and ClassGraph); its last release is tag `v0.2.6`.
