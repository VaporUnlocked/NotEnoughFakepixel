import java.io.BufferedOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;
import java.util.jar.JarOutputStream;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Handle;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.InvokeDynamicInsnNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.TypeInsnNode;

public final class PatchRuntime {
    private record Key(String kind, String owner, String name, String desc) { }
    private record Rule(String op, String owner, String name, String desc, String value) { }

    private final Map<Key, Rule> rules = new HashMap<>();
    private final Map<String, String> callbacks = new HashMap<>();
    private final Map<String, Map<String, String>> selectors = new HashMap<>();
    private final Set<Key> used = new HashSet<>();

    private PatchRuntime(Path path) throws IOException {
        for (String line : Files.readAllLines(path, StandardCharsets.UTF_8)) {
            if (line.isBlank() || line.startsWith("#")) {
                continue;
            }
            String[] row = line.split("\t", -1);
            if (row[0].equals("lambda")) {
                callbacks.put(row[1] + "/" + row[2], row[3]);
                continue;
            }
            if (row[0].equals("selector")) {
                selectors.computeIfAbsent(row[1], ignored -> new HashMap<>()).put(row[2], row[3]);
                continue;
            }
            if (row.length != 9) {
                throw new IOException("Invalid rewrite row: " + line);
            }
            Key key = new Key(row[0], row[1], row[2], row[3]);
            Rule rule = new Rule(row[4], row[5], row[6], row[7], row[8]);
            if (rules.putIfAbsent(key, rule) != null) {
                throw new IOException("Duplicate rewrite rule: " + key);
            }
        }
    }

    private static void rewriteAnnotations(List<?> values, Map<String, String> replacements, int first, int step) {
        if (values == null) return;
        @SuppressWarnings("unchecked") var mutable = (List<Object>) values;
        for (int i = first; i < values.size(); i += step) {
            Object value = values.get(i);
            if (value instanceof String text) {
                mutable.set(i, replacements.getOrDefault(text, text));
            } else if (value instanceof AnnotationNode annotation) {
                rewriteAnnotations(annotation.values, replacements, 1, 2);
            } else if (value instanceof List<?> items) {
                rewriteAnnotations(items, replacements, 0, 1);
            }
        }
    }

    private byte[] apply(byte[] data) {
        ClassNode cls = new ClassNode();
        new ClassReader(data).accept(cls, 0);
        var replacements = selectors.get(cls.name.substring(cls.name.lastIndexOf('/') + 1));
        if (replacements != null) {
            rewriteAnnotations(cls.invisibleAnnotations, replacements, 0, 1);
            rewriteAnnotations(cls.visibleAnnotations, replacements, 0, 1);
        }
        for (var method : cls.methods) {
            if (replacements != null) {
                rewriteAnnotations(method.invisibleAnnotations, replacements, 0, 1);
                rewriteAnnotations(method.visibleAnnotations, replacements, 0, 1);
            }
            var definition = new Key("definition", cls.name, method.name, method.desc);
            Rule renamed = rules.get(definition);
            if (renamed != null) {
                used.add(definition);
                method.name = renamed.name();
            }
            for (var insn : method.instructions.toArray()) {
                if (insn instanceof MethodInsnNode call) {
                    var key = new Key("method", call.owner, call.name, call.desc);
                    Rule rule = rules.get(key);
                    if (rule == null) {
                        continue;
                    }
                    used.add(key);
                    if (rule.op().equals("constructor")) {
                        var allocation = call.getPrevious();
                        while (allocation != null && !(allocation instanceof TypeInsnNode type
                                && type.getOpcode() == Opcodes.NEW && type.desc.equals(call.owner))) {
                            allocation = allocation.getPrevious();
                        }
                        if (allocation == null || allocation.getNext().getOpcode() != Opcodes.DUP) {
                            throw new IllegalStateException("Cannot rewrite constructor in " + cls.name + "." + method.name);
                        }
                        method.instructions.remove(allocation.getNext());
                        method.instructions.remove(allocation);
                    }
                    if (rule.op().equals("f2d")) {
                        method.instructions.insertBefore(call, new InsnNode(Opcodes.F2D));
                    }
                    if (rule.op().equals("pushFalse")) {
                        method.instructions.insertBefore(call, new InsnNode(Opcodes.ICONST_0));
                    }
                    if (rule.op().equals("pushTwoZeroes")) {
                        method.instructions.insertBefore(call, new InsnNode(Opcodes.ICONST_0));
                        method.instructions.insertBefore(call, new InsnNode(Opcodes.ICONST_0));
                    }
                    if (rule.op().equals("pop")) {
                        method.instructions.insert(call, new InsnNode(Opcodes.POP));
                    }
                    call.owner = rule.owner();
                    call.name = rule.name();
                    call.desc = rule.desc();
                    switch (rule.op()) {
                        case "static", "constructor" -> {
                            call.setOpcode(Opcodes.INVOKESTATIC);
                            call.itf = false;
                        }
                        case "static-interface" -> {
                            call.setOpcode(Opcodes.INVOKESTATIC);
                            call.itf = true;
                        }
                        case "interface" -> {
                            call.setOpcode(Opcodes.INVOKEINTERFACE);
                            call.itf = true;
                        }
                        case "virtual" -> {
                            call.setOpcode(Opcodes.INVOKEVIRTUAL);
                            call.itf = false;
                        }
                        default -> { }
                    }
                } else if (insn instanceof FieldInsnNode field) {
                    var key = new Key("field", field.owner, field.name, field.desc);
                    Rule rule = rules.get(key);
                    if (rule == null) {
                        continue;
                    }
                    used.add(key);
                    if (rule.op().equals("same")) {
                        field.owner = rule.owner();
                        field.name = rule.name();
                        field.desc = rule.desc();
                    } else {
                        if (!rule.value().isEmpty()) {
                            method.instructions.insertBefore(field, new LdcInsnNode(rule.value()));
                        }
                        method.instructions.set(field, new MethodInsnNode(Opcodes.INVOKESTATIC, rule.owner(),
                                rule.name(), rule.desc(), false));
                    }
                } else if (insn instanceof InvokeDynamicInsnNode indy) {
                    Type type = Type.getReturnType(indy.desc);
                    if (type.getSort() == Type.OBJECT) {
                        indy.name = callbacks.getOrDefault(type.getInternalName() + "/" + indy.name, indy.name);
                    }
                    for (int i = 0; i < indy.bsmArgs.length; i++) {
                        if (!(indy.bsmArgs[i] instanceof Handle handle)) {
                            continue;
                        }
                        var key = new Key("method", handle.getOwner(), handle.getName(), handle.getDesc());
                        Rule rule = rules.get(key);
                        if (rule != null && (rule.op().equals("same") || rule.op().equals("static"))) {
                            indy.bsmArgs[i] = new Handle(rule.op().equals("static") ? Opcodes.H_INVOKESTATIC : handle.getTag(),
                                    rule.owner(), rule.name(), rule.desc(), handle.isInterface() && !rule.op().equals("static"));
                            used.add(key);
                        }
                    }
                }
            }
        }
        var writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        cls.accept(writer);
        return writer.toByteArray();
    }

    private static void entry(JarOutputStream output, String name, byte[] bytes) throws IOException {
        output.putNextEntry(new JarEntry(name));
        output.write(bytes);
        output.closeEntry();
    }

    private void patch(Path inputPath, Path outputPath, Path replacements) throws IOException {
        var replaced = new HashSet<String>();
        try (var input = new JarFile(inputPath.toFile());
             var output = new JarOutputStream(new BufferedOutputStream(Files.newOutputStream(outputPath)))) {
            var files = input.entries();
            while (files.hasMoreElements()) {
                JarEntry file = files.nextElement();
                String name = file.getName();
                if (file.isDirectory()) {
                    continue;
                }
                Path fresh = replacements.resolve(name).normalize();
                if (!fresh.startsWith(replacements)) {
                    throw new IOException("Unsafe JAR entry: " + name);
                }
                if (Files.isRegularFile(fresh)) {
                    entry(output, name, Files.readAllBytes(fresh));
                    replaced.add(name);
                    continue;
                }
                try (var stream = input.getInputStream(file)) {
                    byte[] bytes = stream.readAllBytes();
                    entry(output, name, name.endsWith(".class") ? apply(bytes) : bytes);
                }
            }
            try (var paths = Files.walk(replacements)) {
                for (Path path : paths.filter(Files::isRegularFile).sorted().toList()) {
                    String name = replacements.relativize(path).toString().replace('\\', '/');
                    if (!replaced.contains(name)) {
                        entry(output, name, Files.readAllBytes(path));
                    }
                }
            }
        }
        System.out.println("Applied " + used.size() + " distinct JVM reference changes");
    }

    public static void main(String[] args) throws IOException {
        if (args.length != 4) {
            throw new IllegalArgumentException("PatchRuntime <input> <rewrite rules> <replacements directory> <output>");
        }
        Path input = Path.of(args[0]).toAbsolutePath().normalize();
        Path output = Path.of(args[3]).toAbsolutePath().normalize();
        if (input.equals(output)) {
            throw new IOException("Input and output must differ");
        }
        var patcher = new PatchRuntime(Path.of(args[1]));
        patcher.patch(input, output, Path.of(args[2]).toAbsolutePath().normalize());
    }
}
