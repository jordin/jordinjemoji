# jordinjemoji

Emoji for Java text rendering: every [twemoji](https://github.com/jdecked/twemoji) emoji (Unicode 17) with its
artwork and names, each given a private-use code point so a string can carry an emoji as one character.

No runtime dependencies. The artwork and names are baked into the jar when it's built, so loading is one small
index read: no classpath scanning or JSON parsing.

```java
EmojiSet emoji = EmojiSet.bundled();

String text = emoji.toCodePoints("gg :thinking: 👋🏽");   // emoji become private-use code points
Emoji thinking = emoji.alias("thinking");                  // also "wave|type_4" for a skin tone
Emoji wave = emoji.find("👋🏽");                             // U+FE0F optional; U+FE0E (text style) refused
URL svg = emoji.svg(emoji.byCodePoint(text.codePointAt(3))); // render it however you like
```

Names come from gemoji (what GitHub, Slack and most chat apps use), then emoji-java's (so old names keep working),
then Unicode's own names in snake case (`melting_face`, `flag_canada`). Sequences without artwork, such as an
unknown ZWJ sequence or a missing flag, are left alone whole, never half converted.

Java 21. Maven: `in.jord:jordinjemoji:1.0.0`.

## Building

```sh
git submodule update --init --depth 1   # the artwork; the build fails without it
./gradlew build
```

To update the emoji: move the `twemoji` submodule to a newer jdecked/twemoji tag and refresh the files in
[`data/`](data/README.md).

## Licences

Code: MIT. Emoji artwork: © Twitter, Inc and other contributors, [CC-BY 4.0](https://creativecommons.org/licenses/by/4.0/)
(jdecked/twemoji). Name data: gemoji and emoji-java (MIT), Unicode emoji data
([Unicode License v3](https://www.unicode.org/license.txt)).

Version 0.x was a different API (`EmojiManager`, built on emoji-java and ClassGraph); its last release is tag `v0.2.6`.
