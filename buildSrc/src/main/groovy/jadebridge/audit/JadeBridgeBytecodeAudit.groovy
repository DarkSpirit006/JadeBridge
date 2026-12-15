package jadebridge.audit

import java.nio.file.Files
import java.util.zip.ZipEntry
import java.util.zip.ZipFile

/** Classfile-aware packaging and symbolic-linkage checks shared by the Bukkit B1/B2-prep modules. */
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
    private static final List<String> REQUIRED_DESCRIPTOR_LINES = [
        'name: JadeBridgeBukkit', "api-version: '1.21'",
        'main: com.darkspirit69.jadebridge.bukkit.JadeBridgeBukkitPlugin'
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

    static String verifyNoSymbolicClassPrefix(File root, String forbiddenPrefix) {
        if (!root.isDirectory()) throw new IllegalStateException("Missing class directory ${root}")
        int count = 0
        Files.walk(root.toPath()).withCloseable { paths ->
            paths.filter { Files.isRegularFile(it) && it.toString().endsWith('.class') }.forEach { path ->
                count++
                Object[] pool = readConstantPool(Files.readAllBytes(path), path.toString())
                (1..<pool.length).each { int index ->
                    def item = pool[index]
                    if (item != null && item.tag in [7, 12, 16]) {
                        int textIndex = item.tag == 7 ? (item.name as int) : (item.descriptor as int)
                        String raw = poolText(pool, textIndex)
                        if (raw != null && referencedNames(raw).any { it.startsWith(forbiddenPrefix) }) {
                            throw new IllegalStateException("Eager era reference ${raw} in ${path}")
                        }
                    }
                }
            }
        }
        if (count == 0) throw new IllegalStateException("No classes found in ${root}")
        return "Verified ${count} classes in ${root.name} have no symbolic references to ${forbiddenPrefix}"
    }

    static String verifyNoDescriptorEntries(File jarFile) {
        def archive = new ZipFile(jarFile)
        try {
            def entries = archive.entries()
            while (entries.hasMoreElements()) {
                def name = entries.nextElement().name
                if (name ==~ /(.*\/)?descriptors-[^\/]+\.properties/) {
                    throw new IllegalStateException("Populated production descriptor ${name} in ${jarFile.name}")
                }
            }
        } finally {
            archive.close()
        }
        return "Verified zero descriptors-*.properties entries in ${jarFile.name}"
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
                verifyEntryName(entry.name, jarFile.name)
                if (entry.name.endsWith('.class')) {
                    classCount++
                    auditJarClass(archive, entry, jarFile.name, allowBukkitSymbolic, bukkitReferences)
                }
            }
            verifyEntryCounts(counts, classCount, jarFile.name)
            if (requirePluginDescriptor) {
                verifyPluginDescriptor(archive, counts, jarFile.name)
            }
        } finally {
            archive.close()
        }
        return ["Verified ${jarFile.name}: ${classCount} classes, all major 65, unique entries, no bundled APIs or hidden payloads",
                "Symbolic Bukkit API references: ${bukkitReferences}"]
    }

    private static void verifyEntryName(String name, String archiveName) {
        if (BUNDLED_FORBIDDEN.any { name.startsWith(it) }) {
            throw new IllegalStateException("Bundled server/API entry ${name} in ${archiveName}")
        }
        if (isHiddenOrNestedEntry(name)) {
            throw new IllegalStateException("Forbidden hidden/versioned/nested entry ${name} in ${archiveName}")
        }
    }

    private static boolean isHiddenOrNestedEntry(String name) {
        return name.startsWith('META-INF/versions/') || name.endsWith('.jar')
                || name.startsWith('META-INF/services/') || name == 'paper-plugin.yml'
                || (name.endsWith('plugin.yml') && name != 'plugin.yml')
    }

    private static void auditJarClass(ZipFile archive, ZipEntry entry, String archiveName,
                                      boolean allowBukkitSymbolic, Set<String> bukkitReferences) {
        if (!entry.name.startsWith('com/darkspirit69/jadebridge/')) {
            throw new IllegalStateException("Unapproved shaded class ${entry.name} in ${archiveName}")
        }
        auditClass(archive.getInputStream(entry).bytes, entry.name, allowBukkitSymbolic, bukkitReferences)
    }

    private static void verifyEntryCounts(Map counts, int classCount, String archiveName) {
        def duplicates = counts.findAll { name, count -> count > 1 }.keySet()
        if (!duplicates.isEmpty()) {
            throw new IllegalStateException("Duplicate entries in ${archiveName}: ${duplicates.take(20)}")
        }
        if (classCount == 0) throw new IllegalStateException("No classes in ${archiveName}")
    }

    private static void verifyPluginDescriptor(ZipFile archive, Map counts, String archiveName) {
        def descriptor = archive.getEntry('plugin.yml')
        if (descriptor == null || counts['plugin.yml'] != 1) {
            throw new IllegalStateException("${archiveName} must contain exactly one root plugin.yml")
        }
        def lines = archive.getInputStream(descriptor).getText('UTF-8').readLines()
        REQUIRED_DESCRIPTOR_LINES.each { required ->
            if (!lines.contains(required)) {
                throw new IllegalStateException("Missing exact descriptor line '${required}'")
            }
        }
    }

    private static void auditClass(byte[] bytes, String owner, boolean allowBukkitSymbolic,
                                   Set<String> bukkitReferences) {
        Object[] constantPool = readConstantPool(bytes, owner)
        (1..<constantPool.length).each { int index ->
            auditPoolEntry(constantPool, index, owner, allowBukkitSymbolic, bukkitReferences)
        }
    }

    private static Object[] readConstantPool(byte[] bytes, String owner) {
        def input = new DataInputStream(new ByteArrayInputStream(bytes))
        try {
            verifyClassHeader(input, owner)
            int count = input.readUnsignedShort()
            def constantPool = new Object[count]
            int index = 1
            while (index < count) {
                index += readPoolEntry(input, constantPool, index, owner)
            }
            return constantPool
        } finally {
            input.close()
        }
    }

    private static void verifyClassHeader(DataInputStream input, String owner) {
        if (input.readInt() != 0xCAFEBABE.intValue()) throw new IllegalStateException("Invalid class ${owner}")
        input.readUnsignedShort()
        int major = input.readUnsignedShort()
        if (major != 65) throw new IllegalStateException("${owner}: expected classfile major 65, found ${major}")
    }

    /** Returns the number of constant-pool slots consumed (two for long/double). */
    private static int readPoolEntry(DataInputStream input, Object[] constantPool, int index, String owner) {
        int tag = input.readUnsignedByte()
        switch (tag) {
            case 1:
                constantPool[index] = [tag: tag, text: input.readUTF()]
                return 1
            case 3: case 4:
                input.skipBytes(4)
                return 1
            case 5: case 6:
                input.skipBytes(8)
                return 2
            case 7:
                constantPool[index] = [tag: tag, name: input.readUnsignedShort()]
                return 1
            case 8: case 19: case 20:
                input.skipBytes(2) // String/Module/Package are not symbolic code links.
                return 1
            default:
                return readSymbolicPoolEntry(input, constantPool, index, tag, owner)
        }
    }

    private static int readSymbolicPoolEntry(DataInputStream input, Object[] constantPool,
                                             int index, int tag, String owner) {
        switch (tag) {
            case 9: case 10: case 11:
                constantPool[index] = [tag: tag, owner: input.readUnsignedShort(), nameType: input.readUnsignedShort()]
                break
            case 12:
                constantPool[index] = [tag: tag, name: input.readUnsignedShort(), descriptor: input.readUnsignedShort()]
                break
            case 15:
                constantPool[index] = readMethodHandle(input, tag, owner)
                break
            case 16:
                constantPool[index] = [tag: tag, descriptor: input.readUnsignedShort()]
                break
            case 17: case 18:
                constantPool[index] = [tag: tag, bootstrap: input.readUnsignedShort(), nameType: input.readUnsignedShort()]
                break
            default:
                throw new IllegalStateException("Unknown constant-pool tag ${tag} in ${owner}")
        }
        return 1
    }

    private static Map readMethodHandle(DataInputStream input, int tag, String owner) {
        int kind = input.readUnsignedByte()
        int reference = input.readUnsignedShort()
        if (kind < 1 || kind > 9) throw new IllegalStateException("Invalid MethodHandle kind in ${owner}")
        return [tag: tag, kind: kind, reference: reference]
    }

    private static void auditPoolEntry(Object[] constantPool, int index, String owner,
                                       boolean allowBukkitSymbolic, Set<String> bukkitReferences) {
        def item = constantPool[index]
        if (item == null) return
        switch (item.tag) {
            case 7:
                checkSymbolicName(poolText(constantPool, item.name as int), 'class reference',
                        owner, allowBukkitSymbolic, bukkitReferences)
                break
            case 12: case 16:
                checkSymbolicName(poolText(constantPool, item.descriptor as int), 'descriptor',
                        owner, allowBukkitSymbolic, bukkitReferences)
                break
            case 9: case 10: case 11:
                verifyMemberReference(constantPool, item, owner)
                break
            default:
                auditIndirectPoolEntry(constantPool, item, owner)
        }
    }

    private static String poolText(Object[] constantPool, int index) {
        return constantPool[index]?.text as String
    }

    private static void auditIndirectPoolEntry(Object[] constantPool, Map item, String owner) {
        switch (item.tag) {
            case 15:
                if (!(constantPool[item.reference as int]?.tag in [9, 10, 11])) {
                    throw new IllegalStateException("Malformed MethodHandle reference in ${owner}")
                }
                break
            case 17: case 18:
                if (constantPool[item.nameType as int]?.tag != 12) {
                    throw new IllegalStateException("Malformed dynamic reference in ${owner}")
                }
                break
            default:
                break // Utf8 and CONSTANT_String intentionally remain data, not symbolic links.
        }
    }

    private static void verifyMemberReference(Object[] constantPool, Map item, String owner) {
        if (constantPool[item.owner as int]?.tag != 7 || constantPool[item.nameType as int]?.tag != 12) {
            throw new IllegalStateException("Malformed member reference in ${owner}")
        }
        // Owner Class and NameAndType descriptor are checked at their own CP slots.
    }

    private static void checkSymbolicName(String raw, String kind, String owner,
                                          boolean allowBukkitSymbolic, Set<String> bukkitReferences) {
        if (raw == null) throw new IllegalStateException("Unresolved ${kind} in ${owner}")
        referencedNames(raw).each { name ->
            checkReferencedName(name, kind, owner, allowBukkitSymbolic, bukkitReferences)
        }
    }

    private static List<String> referencedNames(String raw) {
        return isDescriptor(raw) ? raw.findAll(/L([^;<]+)/) { match, name -> name } : [raw]
    }

    private static boolean isDescriptor(String raw) {
        return raw.startsWith('[') || raw.startsWith('(') || raw.startsWith('L')
    }

    private static void checkReferencedName(String name, String kind, String owner,
                                            boolean allowBukkitSymbolic, Set<String> bukkitReferences) {
        if (name.startsWith('org/bukkit/') && !name.startsWith('org/bukkit/craftbukkit/')) {
            if (!allowBukkitSymbolic) {
                throw new IllegalStateException("Unexpected Bukkit ${kind} ${name} in ${owner}")
            }
            bukkitReferences.add(name)
        }
        def forbidden = SYMBOLIC_FORBIDDEN.find { name.startsWith(it) }
        if (forbidden != null) {
            throw new IllegalStateException("Forbidden symbolic ${kind} ${name} in ${owner}")
        }
    }
}
