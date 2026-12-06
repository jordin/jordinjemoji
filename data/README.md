# Build-time data

Read only by `buildSrc/src/main/groovy/GenerateEmojiData.groovy`; none of it ships in the jar as-is.

| File | From | Licence |
| --- | --- | --- |
| `gemoji.json` | [github/gemoji](https://github.com/github/gemoji) `db/emoji.json` at ``fadaeaf`` | MIT |
| `emoji-java.json` | [vdurmont/emoji-java](https://github.com/vdurmont/emoji-java) `src/main/resources/emojis.json` at `v5.1.1` | MIT |
| `emoji-test.txt` | [unicode.org/Public/17.0.0/emoji/emoji-test.txt](https://unicode.org/Public/17.0.0/emoji/emoji-test.txt) | [Unicode License v3](https://www.unicode.org/license.txt) |

The artwork is the `twemoji` submodule ([jdecked/twemoji](https://github.com/jdecked/twemoji) `v17.0.3`,
`assets/svg`). Keep `emoji-test.txt` at the Unicode version the artwork covers.
