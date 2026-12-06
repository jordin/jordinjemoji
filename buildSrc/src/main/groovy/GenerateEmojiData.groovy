import groovy.json.JsonSlurper
import org.gradle.api.DefaultTask
import org.gradle.api.GradleException
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.tasks.CacheableTask
import org.gradle.api.tasks.InputDirectory
import org.gradle.api.tasks.InputFile
import org.gradle.api.tasks.OutputDirectory
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction

import java.text.Normalizer
import java.util.zip.Deflater

/**
 * Bakes the emoji into one resource, {@code emoji.dat}: each emoji's sequence, file name and names, and every
 * twemoji SVG byte for byte. The SVGs are deflated together in blocks of about 64 KiB, in file-name order, so
 * near-identical neighbours (skin tones) compress against each other: about 2 MB instead of 5 MB as separate jar
 * entries, and reading one emoji inflates one block (well under a millisecond).
 *
 * <p>Format 2, big-endian ({@link DataOutputStream}): int magic {@code JEMJ}, byte 2, unsigned short emoji count;
 * per emoji: UTF fully-qualified sequence, UTF file name, unsigned short block, int offset and int length of its
 * SVG in the inflated block; int alias count; per alias: UTF alias, unsigned short emoji index (each emoji's
 * aliases best first); unsigned short block count; per block: int inflated length, int deflated length, the
 * zlib-deflated bytes.</p>
 */
@CacheableTask
abstract class GenerateEmojiData extends DefaultTask {
    static final int MAGIC = 0x4A454D4A
    static final int FORMAT = 2
    static final int BLOCK_SIZE = 64 * 1024
    static final String PACKAGE = 'in/jord/jordinjemoji'

    @InputDirectory @PathSensitive(PathSensitivity.RELATIVE)
    abstract DirectoryProperty getArtwork()

    @InputFile @PathSensitive(PathSensitivity.NONE)
    abstract RegularFileProperty getGemoji()

    @InputFile @PathSensitive(PathSensitivity.NONE)
    abstract RegularFileProperty getEmojiJava()

    @InputFile @PathSensitive(PathSensitivity.NONE)
    abstract RegularFileProperty getUnicodeTest()

    @OutputDirectory
    abstract DirectoryProperty getOutput()

    @TaskAction
    void generate() {
        File out = output.get().asFile
        out.deleteDir()
        File pkg = new File(out, PACKAGE)
        pkg.mkdirs()

        // One emoji per SVG.
        File[] listed = artwork.get().asFile.listFiles()
        List<File> svgs = (listed ?: new File[0]).findAll { it.name.endsWith('.svg') }.sort { it.name }
        if (svgs.size() < 3000) {
            throw new GradleException("Only ${svgs.size()} SVGs in ${artwork.get().asFile}. " +
                    'Is the twemoji submodule checked out? git submodule update --init --depth 1')
        }
        if (svgs.size() > 0xFFFF) {
            throw new GradleException("${svgs.size()} SVGs don't fit the index")
        }

        Map<String, Integer> indexByKey = [:]
        List<String> unicode = []
        svgs.eachWithIndex { File svg, int i ->
            String sequence = fromHex(svg.name - '.svg')
            if (indexByKey.put(key(sequence), i) != null) {
                throw new GradleException("Two SVGs for the same emoji: ${svg.name}")
            }
            unicode << sequence
        }

        // Names, best first: gemoji (GitHub, Slack and most chat apps), then emoji-java's (what people typed
        // before), then Unicode's own names. A name already taken keeps its first emoji.
        Map<Integer, List<String>> aliases = new TreeMap<>()
        Set<String> taken = new HashSet<>()
        Closure add = { String alias, String sequence ->
            Integer index = indexByKey[key(sequence)]
            if (index != null && alias ==~ /[a-z0-9_+\-]+/ && taken.add(alias)) {
                aliases.computeIfAbsent(index) { [] } << alias
            }
        }

        def slurper = new JsonSlurper()
        slurper.parse(gemoji.get().asFile, 'UTF-8').each { e -> e.aliases.each { add(it, e.emoji) } }
        slurper.parse(emojiJava.get().asFile, 'UTF-8').each { e -> e.aliases.each { add(it, e.emoji) } }

        unicodeTest.get().asFile.eachLine('UTF-8') { String line ->
            def match = line =~ /^([0-9A-F]+(?: [0-9A-F]+)*)\s*; fully-qualified\s*# \S+ E\d+\.\d+ (.+)$/
            if (!match.matches()) {
                return
            }
            String sequence = fromHex(match.group(1).replace(' ', '-'))
            Integer index = indexByKey[key(sequence)]
            if (index != null) {
                unicode[index] = sequence // the fully-qualified form, which the file name may lack
            }
            String name = match.group(2)
            if (!name.contains('skin tone')) {
                add(snake(name), sequence)
            }
        }

        // The SVGs, in blocks.
        List<byte[]> blocks = []
        List<Integer> blockLengths = []
        int[] blockOf = new int[svgs.size()]
        int[] offsetOf = new int[svgs.size()]
        int[] lengthOf = new int[svgs.size()]
        ByteArrayOutputStream current = new ByteArrayOutputStream()
        Closure flush = {
            if (current.size() > 0) {
                blockLengths << current.size()
                blocks << deflate(current.toByteArray())
                current.reset()
            }
        }
        svgs.eachWithIndex { File svg, int i ->
            byte[] bytes = svg.bytes
            if (current.size() > 0 && current.size() + bytes.length > BLOCK_SIZE) {
                flush()
            }
            blockOf[i] = blocks.size()
            offsetOf[i] = current.size()
            lengthOf[i] = bytes.length
            current.write(bytes)
        }
        flush()

        new File(pkg, 'emoji.dat').withDataOutputStream { DataOutputStream data ->
            data.writeInt(MAGIC)
            data.writeByte(FORMAT)
            data.writeShort(svgs.size())
            svgs.eachWithIndex { File svg, int i ->
                data.writeUTF(unicode[i])
                data.writeUTF(svg.name)
                data.writeShort(blockOf[i])
                data.writeInt(offsetOf[i])
                data.writeInt(lengthOf[i])
            }
            data.writeInt(aliases.values().sum { it.size() } as int)
            aliases.each { Integer index, List<String> names ->
                names.each {
                    data.writeUTF(it)
                    data.writeShort(index)
                }
            }
            data.writeShort(blocks.size())
            blocks.eachWithIndex { byte[] block, int i ->
                data.writeInt(blockLengths[i])
                data.writeInt(block.length)
                data.write(block)
            }
        }

        logger.lifecycle("emoji: ${svgs.size()} emoji, ${taken.size()} names, ${blocks.size()} blocks, " +
                "${(blocks.sum { it.length } as int).intdiv(1024)} KiB of artwork")
    }

    static byte[] deflate(byte[] bytes) {
        Deflater deflater = new Deflater(Deflater.BEST_COMPRESSION)
        try {
            deflater.setInput(bytes)
            deflater.finish()
            ByteArrayOutputStream out = new ByteArrayOutputStream(bytes.length.intdiv(3) as int)
            byte[] buffer = new byte[8192]
            while (!deflater.finished()) {
                out.write(buffer, 0, deflater.deflate(buffer))
            }
            return out.toByteArray()
        } finally {
            deflater.end()
        }
    }

    static String fromHex(String hex) {
        int[] codePoints = hex.split('-').collect { Integer.parseInt(it, 16) } as int[]
        return new String(codePoints, 0, codePoints.length)
    }

    /** Variation selector 16 is optional in practice, so lookups ignore it. */
    static String key(String sequence) {
        return sequence.replace('️', '')
    }

    /** "Côte d’Ivoire" → cote_divoire, "keycap: #" → keycap_hash. */
    static String snake(String name) {
        String plain = Normalizer.normalize(name, Normalizer.Form.NFD).replaceAll(/\p{M}/, '')
        plain = plain.toLowerCase(Locale.ROOT).replace('#', 'hash').replace('*', 'asterisk').replaceAll(/[’']/, '')
        return plain.replaceAll(/[^a-z0-9]+/, '_').replaceAll(/^_+|_+$/, '')
    }
}
