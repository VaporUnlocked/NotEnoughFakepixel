import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.BufferedOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;
import java.util.jar.JarOutputStream;
import org.objectweb.asm.AnnotationVisitor;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.commons.AnnotationRemapper;
import org.objectweb.asm.commons.ClassRemapper;
import org.objectweb.asm.commons.MethodRemapper;
import org.objectweb.asm.commons.Remapper;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;

public final class RemapLegacy {
    private static final String MIXIN = "Lorg/spongepowered/asm/mixin/";
    private static final String MIXIN_EXTRAS = "Lcom/llamalad7/mixinextras/";
    private static final Gson GSON = new Gson();

    private record Member(String owner, String name, String desc) { }

    private static final class Names extends Remapper {
        private final Map<String, String> classes = new HashMap<>();
        private final Map<String, String> aliases = new HashMap<>();
        private final Map<Member, String> methods = new HashMap<>();
        private final Map<Member, String> fields = new HashMap<>();
        private final Map<String, Set<String>> methodsById = new HashMap<>();
        private final Map<String, Set<String>> fieldsById = new HashMap<>();
        private final Map<String, String> yarnClasses = new HashMap<>();
        private final Map<Member, String> yarnMethods = new HashMap<>();
        private final Map<Member, String> yarnFields = new HashMap<>();
        private final Map<String, Set<String>> yarnMethodsByName = new HashMap<>();
        private final Map<String, Set<String>> yarnFieldsByName = new HashMap<>();

        private Names(Path path, Path overrides) throws IOException {
            super(Opcodes.ASM9);
            String owner = "";
            try (var rows = Files.newBufferedReader(path)) {
                String header = rows.readLine();
                if (header == null || !header.startsWith("tiny\t2\t0\tintermediary\tnamed")) {
                    throw new IOException("Expected Tiny v2 intermediary-to-named mappings");
                }
                for (String row; (row = rows.readLine()) != null; ) {
                    String[] columns = row.split("\t", -1);
                    if (columns[0].equals("c")) {
                        owner = columns[1];
                        classes.put(owner, columns[2]);
                        if (columns.length == 4 && !columns[3].isBlank()) yarnClasses.put(columns[3], owner);
                    } else if (columns[0].isEmpty() && columns.length >= 5) {
                        boolean method = columns[1].equals("m");
                        Map<Member, String> members = method ? methods : fields;
                        Map<String, Set<String>> byId = method ? methodsById : fieldsById;
                        members.put(new Member(owner, columns[3], columns[2]), columns[4]);
                        byId.computeIfAbsent(columns[3], ignored -> new HashSet<>()).add(columns[4]);
                        if (columns.length == 6 && !columns[5].isBlank()) {
                            var yarnMembers = method ? yarnMethods : yarnFields;
                            var yarnNames = method ? yarnMethodsByName : yarnFieldsByName;
                            yarnMembers.put(new Member(owner, columns[5], columns[2]), columns[4]);
                            yarnNames.computeIfAbsent(owner + ":" + columns[5], ignored -> new HashSet<>()).add(columns[4]);
                            yarnNames.computeIfAbsent(columns[5], ignored -> new HashSet<>()).add(columns[4]);
                        }
                    }
                }
            }
            if (overrides != null) {
                for (String line : Files.readAllLines(overrides)) {
                    if (line.isBlank() || line.startsWith("#")) {
                        continue;
                    }
                    String[] row = line.split("\t", -1);
                    if (row.length != 2 || row[0].isBlank() || row[1].isBlank()) {
                        throw new IOException("Invalid class alias: " + line);
                    }
                    aliases.put(row[0], row[1]);
                }
            }
        }

        @Override
        public String map(String name) {
            String official = classes.getOrDefault(name, name);
            String exact = aliases.get(official);
            if (exact != null) {
                return exact;
            }
            int separator = official.lastIndexOf('$');
            if (separator >= 0) {
                String outer = official.substring(0, separator);
                String target = aliases.get(outer);
                if (target != null) {
                    return target + official.substring(separator);
                }
            }
            return official;
        }

        private static String unique(Map<String, Set<String>> table, String name) {
            Set<String> candidates = table.get(name);
            return candidates != null && candidates.size() == 1 ? candidates.iterator().next() : name;
        }

        @Override
        public String mapMethodName(String owner, String name, String desc) {
            return methods.getOrDefault(new Member(owner, name, desc), unique(methodsById, name));
        }

        @Override
        public String mapFieldName(String owner, String name, String desc) {
            return fields.getOrDefault(new Member(owner, name, desc), unique(fieldsById, name));
        }

        @Override
        public String mapInvokeDynamicMethodName(String name, String desc) {
            return unique(methodsById, name);
        }

        private String annotatedMember(String owner, String name, String descriptor, boolean method) {
            var exact = method ? yarnMethods : yarnFields;
            var named = method ? yarnMethodsByName : yarnFieldsByName;
            if (descriptor != null) {
                String yarn = exact.get(new Member(owner, name, descriptor));
                if (yarn != null) return yarn;
                String found = method ? mapMethodName(owner, name, descriptor) : mapFieldName(owner, name, descriptor);
                if (!found.equals(name)) return found;
            }
            String byOwner = unique(named, owner + ":" + name);
            if (!byOwner.equals(owner + ":" + name)) return byOwner;
            String byId = unique(method ? methodsById : fieldsById, name);
            return byId.equals(name) ? unique(named, name) : byId;
        }

        private String target(String value, String contextOwner) {
            if (value.startsWith("net.minecraft.") && value.indexOf('(') == -1 && value.indexOf(';') == -1) {
                String target = value.replace('.', '/');
                return map(yarnClasses.getOrDefault(target, target)).replace('/', '.');
            }
            String owner = contextOwner;
            boolean qualified = false;
            String entry = value;
            int endOwner = value.indexOf(';');
            if (value.startsWith("L") && endOwner > 0 && value.substring(1, endOwner).contains("/")) {
                owner = value.substring(1, endOwner);
                owner = yarnClasses.getOrDefault(owner, owner);
                qualified = true;
                entry = value.substring(endOwner + 1);
            }
            int method = entry.indexOf('(');
            int field = entry.indexOf(':');
            String head = qualified ? "L" + map(owner) + ";" : "";
            Remapper yarnToIntermediary = new Remapper(Opcodes.ASM9) {
                @Override
                public String map(String name) { return yarnClasses.getOrDefault(name, name); }
            };
            try {
                if (method >= 0) {
                    String desc = yarnToIntermediary.mapMethodDesc(entry.substring(method));
                    return head + annotatedMember(owner, entry.substring(0, method), desc, true) + mapMethodDesc(desc);
                }
                if (field >= 0) {
                    String desc = yarnToIntermediary.mapDesc(entry.substring(field + 1));
                    return head + annotatedMember(owner, entry.substring(0, field), desc, false) + ":" + mapDesc(desc);
                }
            } catch (IllegalArgumentException invalidDescriptor) {
                // Mixin Extras expressions can contain arbitrary language text.
                return value;
            }
            String fieldName = annotatedMember(owner, entry, null, false);
            return head + (!fieldName.equals(entry) ? fieldName : annotatedMember(owner, entry, null, true));
        }

        private String accessWidener(String text) {
            var lines = new ArrayList<String>();
            for (String raw : text.lines().toList()) {
                String line = raw.split("#", 2)[0].strip();
                if (line.isEmpty()) {
                    continue;
                }
                String[] entry = line.split("\\s+");
                if (entry[0].equals("accessWidener") || entry[0].equals("classTweaker")) {
                    entry[2] = "official";
                } else {
                    String owner = entry[2];
                    entry[2] = map(owner);
                    if (entry[1].equals("method")) {
                        entry[3] = mapMethodName(owner, entry[3], entry[4]);
                        entry[4] = mapMethodDesc(entry[4]);
                    } else if (entry[1].equals("field")) {
                        entry[3] = mapFieldName(owner, entry[3], entry[4]);
                        entry[4] = mapDesc(entry[4]);
                    }
                }
                lines.add(String.join("\t", entry));
            }
            return String.join("\n", lines) + "\n";
        }

        private void remapReferenceValues(JsonObject mapping) {
            List<Map.Entry<String, JsonElement>> entries = new ArrayList<>(mapping.entrySet());
            for (Map.Entry<String, JsonElement> entry : entries) {
                JsonElement value = entry.getValue();
                if (value.isJsonObject()) {
                    remapReferenceValues(value.getAsJsonObject());
                } else if (value.isJsonPrimitive() && value.getAsJsonPrimitive().isString()) {
                    mapping.addProperty(entry.getKey(), target(value.getAsString(), ""));
                }
            }
        }
    }

    private static boolean isMixinAnnotation(String desc) {
        return desc != null && (desc.startsWith(MIXIN) || desc.startsWith(MIXIN_EXTRAS));
    }

    private static final class TargetAnnotation extends AnnotationRemapper {
        private final Names names;
        private final boolean targets;
        private final String owner;

        private TargetAnnotation(String desc, AnnotationVisitor parent, Names names, boolean targets, String owner) {
            super(Opcodes.ASM9, desc, parent, names);
            this.names = names;
            this.targets = targets;
            this.owner = owner;
        }

        @Override
        public void visit(String name, Object value) {
            if (targets && value instanceof String text) {
                value = names.target(text, owner);
            }
            super.visit(name, value);
        }

        @Override
        protected AnnotationVisitor createAnnotationRemapper(String desc, AnnotationVisitor visitor) {
            return new TargetAnnotation(desc, visitor, names, targets || isMixinAnnotation(desc), owner);
        }
    }

    private static String mixinOwner(ClassReader reader, Names names) {
        ClassNode node = new ClassNode();
        reader.accept(node, ClassReader.SKIP_CODE | ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        var all = new ArrayList<AnnotationNode>();
        if (node.visibleAnnotations != null) all.addAll(node.visibleAnnotations);
        if (node.invisibleAnnotations != null) all.addAll(node.invisibleAnnotations);
        for (AnnotationNode annotation : all) {
            if (!annotation.desc.equals(MIXIN + "Mixin;") || annotation.values == null) continue;
            for (int i = 0; i < annotation.values.size(); i += 2) {
                var key = annotation.values.get(i);
                if (!(annotation.values.get(i + 1) instanceof List<?> entries) || entries.isEmpty()) continue;
                Object target = entries.getFirst();
                if (key.equals("value") && target instanceof Type type) return type.getInternalName();
                if (key.equals("targets") && target instanceof String text) {
                    String internal = text.replace('.', '/');
                    return names.yarnClasses.getOrDefault(internal, internal);
                }
            }
        }
        return "";
    }

    private static byte[] remapClass(byte[] data, Names names) {
        ClassWriter writer = new ClassWriter(0);
        var reader = new ClassReader(data);
        String owner = reader.getClassName().contains("/mixin") ? mixinOwner(reader, names) : "";
        reader.accept(new ClassRemapper(writer, names) {
            @Override
            protected AnnotationVisitor createAnnotationRemapper(String desc, AnnotationVisitor visitor) {
                return new TargetAnnotation(desc, visitor, names, isMixinAnnotation(desc), owner);
            }

            @Override
            protected org.objectweb.asm.MethodVisitor createMethodRemapper(org.objectweb.asm.MethodVisitor visitor) {
                return new MethodRemapper(Opcodes.ASM9, visitor, names) {
                    @Override
                    protected AnnotationVisitor createAnnotationRemapper(String desc, AnnotationVisitor annotation) {
                        return new TargetAnnotation(desc, annotation, names, isMixinAnnotation(desc), owner);
                    }
                };
            }
        }, 0);
        return writer.toByteArray();
    }

    public static void main(String[] args) throws IOException {
        if (args.length < 3 || args.length > 4) {
            throw new IllegalArgumentException("Usage: RemapLegacy <input jar> <mappings tiny> <output jar> [class aliases]");
        }
        Path inputPath = Path.of(args[0]);
        Path outputPath = Path.of(args[2]);
        if (inputPath.toAbsolutePath().normalize().equals(outputPath.toAbsolutePath().normalize())) {
            throw new IOException("Input and output JAR paths must differ");
        }
        var mappings = new Names(Path.of(args[1]), args.length == 4 ? Path.of(args[3]) : null);
        try (var input = new JarFile(inputPath.toFile());
             var output = new JarOutputStream(new BufferedOutputStream(Files.newOutputStream(outputPath)))) {
            var entries = input.entries();
            while (entries.hasMoreElements()) {
                JarEntry entry = entries.nextElement();
                if (entry.isDirectory()) {
                    continue;
                }
                String path = entry.getName();
                if (path.startsWith("META-INF/") && path.matches(".*\\.(SF|DSA|RSA|EC)$")) {
                    continue;
                }
                byte[] data;
                try (var stream = input.getInputStream(entry)) {
                    data = stream.readAllBytes();
                }
                if (path.endsWith(".class")) {
                    data = remapClass(data, mappings);
                } else if (path.endsWith(".accesswidener") || path.endsWith(".classtweaker")) {
                    data = mappings.accessWidener(new String(data, StandardCharsets.UTF_8)).getBytes(StandardCharsets.UTF_8);
                } else if (path.endsWith(".refmap.json")) {
                    JsonObject refmap = JsonParser.parseString(new String(data, StandardCharsets.UTF_8)).getAsJsonObject();
                    mappings.remapReferenceValues(refmap);
                    data = GSON.toJson(refmap).getBytes(StandardCharsets.UTF_8);
                }
                output.putNextEntry(new JarEntry(path));
                output.write(data);
                output.closeEntry();
            }
        }
    }
}
