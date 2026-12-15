package jadebridge.audit

import java.nio.file.Files
import java.util.zip.ZipFile

/** Classfile-aware packaging and symbolic-linkage checks shared by the Bukkit B1 modules. */
final class JadeBridgeBytecodeAudit {
    private static final List<String> BUNDLED_FORBIDDEN = [
        'org/bukkit/', 'org/spigotmc/', 'io/papermc/', 'net/minecraft/', 'com/mojang/',
        'io/netty/', 'net/kyori/', 'org/slf4j/'
    ]
    private static final List<String> SYMBOLIC_FORBIDDEN = [
        'org/bukkit/craftbukkit/', 'org/spigotmc/', 'io/papermc/', 'net/minecraft/', 'com/mojang/',
        'io/netty/', 'net/kyori/', 'org/slf4j/', 'java/util/ServiceLoader'
    ]
    private static final List<String> IMPORT_FORBIDDEN = [
        'net.minecraft.', 'org.bukkit.craftbukkit.', 'io.papermc.', 'org.spigotmc.',
        'com.mojang.', 'io.netty.', 'net.kyori.', 'org.slf4j.'
    ]

    static void verifySources(File sourceRoot) {
        if (!sourceRoot.isDirectory()) return
        Files.walk(sourceRoot.toPath()).withCloseable { paths ->
            paths.filter { Files.isRegularFile(it) && it.toString().endsWith('.java') }.forEach { path ->
                Files.readAllLines(path).each { line ->
                    def trimmed = line.trim()
                    if (trimmed.startsWith('import ')) {
                        IMPORT_FORBIDDEN.each { prefix ->
                            if (trimmed.startsWith("import ${prefix}") || trimmed.startsWith("import static ${prefix}")) {
                                throw new IllegalStateException("Forbidden import ${trimmed} in ${path}")
                            }
                        }
                    }
                }
            }
        }
    }

    static List<String> verifyClassDirectory(File root, boolean allowBukkitSymbolic) {
        if (!root.isDirectory()) throw new IllegalStateException("Missing class directory ${root}")
        Set<String> bukkitReferences = new TreeSet<>()
        int count = 0
        Files.walk(root.toPath()).withCloseable { paths ->
            paths.filter { Files.isRegularFile(it) && it.toString().endsWith('.class') }.forEach { path ->
                count++
                auditClass(Files.readAllBytes(path), path.toString(), allowBukkitSymbolic, bukkitReferences)
            }
        }
        if (count == 0) throw new IllegalStateException("No classes found in ${root}")
        return ["Verified ${count} Java 21 classes in ${root.name}; Bukkit symbolic references: ${bukkitReferences}"]
    }

    static List<String> verifyJar(File jarFile, boolean allowBukkitSymbolic, boolean requirePluginDescriptor) {
        if (!jarFile.isFile() || jarFile.length() == 0) {
            throw new IllegalStateException("Missing artifact ${jarFile}")
        }
        def counts = [:].withDefault { 0 }
        Set<String> bukkitReferences = new TreeSet<>()
        int classCount = 0
        def archive = new ZipFile(jarFile)
        try {
            def entries = archive.entries()
            while (entries.hasMoreElements()) {
                def entry = entries.nextElement()
                if (entry.directory) continue
                counts[entry.name]++
                if (BUNDLED_FORBIDDEN.any { entry.name.startsWith(it) }) {
                    throw new IllegalStateException("Bundled server/API entry ${entry.name} in ${jarFile.name}")
                }
                if (entry.name.startsWith('META-INF/versions/') || entry.name.endsWith('.jar')
                        || entry.name.startsWith('META-INF/services/') || entry.name == 'paper-plugin.yml'
                        || (entry.name.endsWith('plugin.yml') && entry.name != 'plugin.yml')) {
                    throw new IllegalStateException("Forbidden hidden/versioned/nested entry ${entry.name} in ${jarFile.name}")
                }
                if (entry.name.endsWith('.class')) {
                    classCount++
                    if (!entry.name.startsWith('com/darkspirit69/jadebridge/')) {
                        throw new IllegalStateException("Unapproved shaded class ${entry.name} in ${jarFile.name}")
                    }
                    auditClass(archive.getInputStream(entry).bytes, entry.name, allowBukkitSymbolic, bukkitReferences)
                }
            }
            def duplicates = counts.findAll { name, count -> count > 1 }.keySet()
            if (!duplicates.isEmpty()) {
                throw new IllegalStateException("Duplicate entries in ${jarFile.name}: ${duplicates.take(20)}")
            }
            if (classCount == 0) throw new IllegalStateException("No classes in ${jarFile.name}")
            if (requirePluginDescriptor) {
                def descriptor = archive.getEntry('plugin.yml')
                if (descriptor == null || counts['plugin.yml'] != 1) {
                    throw new IllegalStateException("${jarFile.name} must contain exactly one root plugin.yml")
                }
                def yaml = archive.getInputStream(descriptor).getText('UTF-8')
                for (String required : ["name: JadeBridgeBukkit", "api-version: '1.21'",
                        'main: com.darkspirit69.jadebridge.bukkit.JadeBridgeBukkitPlugin']) {
                    if (!yaml.readLines().contains(required)) {
                        throw new IllegalStateException("Missing exact descriptor line '${required}'")
                    }
                }
            }
        } finally {
            archive.close()
        }
        return ["Verified ${jarFile.name}: ${classCount} classes, all major 65, unique entries, no bundled APIs or hidden payloads",
                "Symbolic Bukkit API references: ${bukkitReferences}"]
    }

    private static void auditClass(byte[] bytes, String owner, boolean allowBukkitSymbolic,
                                   Set<String> bukkitReferences) {
        def input = new DataInputStream(new ByteArrayInputStream(bytes))
        if (input.readInt() != 0xCAFEBABE.intValue()) throw new IllegalStateException("Invalid class ${owner}")
        input.readUnsignedShort()
        int major = input.readUnsignedShort()
        if (major != 65) throw new IllegalStateException("${owner}: expected classfile major 65, found ${major}")
        int count = input.readUnsignedShort()
        def cp = new Object[count]
        int index = 1
        while (index < count) {
            int tag = input.readUnsignedByte()
            switch (tag) {
                case 1: cp[index] = [tag: tag, text: input.readUTF()]; break
                case 3: case 4: input.skipBytes(4); break
                case 5: case 6: input.skipBytes(8); index++; break
                case 7: cp[index] = [tag: tag, name: input.readUnsignedShort()]; break
                case 8: case 19: case 20: input.skipBytes(2); break // String/Module/Package are not symbolic code links.
                case 9: case 10: case 11:
                    cp[index] = [tag: tag, owner: input.readUnsignedShort(), nameType: input.readUnsignedShort()]
                    break
                case 12: cp[index] = [tag: tag, name: input.readUnsignedShort(), descriptor: input.readUnsignedShort()]; break
                case 15:
                    int kind = input.readUnsignedByte()
                    int reference = input.readUnsignedShort()
                    if (kind < 1 || kind > 9) throw new IllegalStateException("Invalid MethodHandle kind in ${owner}")
                    cp[index] = [tag: tag, kind: kind, reference: reference]
                    break
                case 16: cp[index] = [tag: tag, descriptor: input.readUnsignedShort()]; break
                case 17: case 18:
                    cp[index] = [tag: tag, bootstrap: input.readUnsignedShort(), nameType: input.readUnsignedShort()]
                    break
                default: throw new IllegalStateException("Unknown constant-pool tag ${tag} in ${owner}")
            }
            index++
        }
        input.close()

        Closure<String> utf = { int i -> cp[i]?.text as String }
        Closure<Void> checkName = { String raw, String kind ->
            if (raw == null) throw new IllegalStateException("Unresolved ${kind} in ${owner}")
            def names = raw.startsWith('[') || raw.startsWith('(') || raw.startsWith('L')
                ? raw.findAll(/L([^;<]+)/) { match, name -> name }
                : [raw]
            names.each { name ->
                if (name.startsWith('org/bukkit/') && !name.startsWith('org/bukkit/craftbukkit/')) {
                    if (!allowBukkitSymbolic) {
                        throw new IllegalStateException("Unexpected Bukkit ${kind} ${name} in ${owner}")
                    }
                    bukkitReferences.add(name)
                }
                SYMBOLIC_FORBIDDEN.each { prefix ->
                    if (name.startsWith(prefix)) {
                        throw new IllegalStateException("Forbidden symbolic ${kind} ${name} in ${owner}")
                    }
                }
            }
            null
        }

        (1..<count).each { int i ->
            def item = cp[i]
            if (item == null) return
            switch (item.tag) {
                case 7:
                    checkName(utf(item.name as int), 'class reference')
                    break
                case 12:
                case 16:
                    checkName(utf(item.descriptor as int), 'descriptor')
                    break
                case 9: case 10: case 11:
                    if (cp[item.owner as int]?.tag != 7 || cp[item.nameType as int]?.tag != 12) {
                        throw new IllegalStateException("Malformed member reference in ${owner}")
                    }
                    // Owner Class and NameAndType descriptor are checked at their own CP slots.
                    break
                case 15:
                    if (!(cp[item.reference as int]?.tag in [9, 10, 11])) {
                        throw new IllegalStateException("Malformed MethodHandle reference in ${owner}")
                    }
                    break
                case 17: case 18:
                    if (cp[item.nameType as int]?.tag != 12) {
                        throw new IllegalStateException("Malformed dynamic reference in ${owner}")
                    }
                    break
                default:
                    break // Utf8 and CONSTANT_String intentionally remain data, not symbolic links.
            }
        }
    }
}
