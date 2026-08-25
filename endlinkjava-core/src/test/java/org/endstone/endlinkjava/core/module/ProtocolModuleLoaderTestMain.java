package org.endstone.endlinkjava.core.module;

import org.endstone.endlinkjava.api.protocol.JavaProtocolAdapter;
import org.endstone.endlinkjava.api.protocol.JavaProtocolModule;
import org.endstone.endlinkjava.api.protocol.ProtocolCapability;

import javax.tools.JavaCompiler;
import javax.tools.StandardJavaFileManager;
import javax.tools.ToolProvider;
import java.io.IOException;
import java.io.StringWriter;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.jar.Attributes;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;
import java.util.jar.Manifest;
import java.util.stream.Stream;

/** JDK-only test harness, avoiding an external test framework in the dependency-free foundation. */
public final class ProtocolModuleLoaderTestMain {
    private static final String PARENT_INITIALIZATION_MARKER = "endlinkjava.test.parent-initialized";

    private int passed;

    public static void main(String[] args) throws Exception {
        new ProtocolModuleLoaderTestMain().run();
    }

    private void run() throws Exception {
        test("loads a valid isolated module", this::loadsValidModule);
        test("rejects incompatible SPI before initialization", this::rejectsIncompatibleSpiBeforeInitialization);
        test("rejects incompatible core API before initialization", this::rejectsIncompatibleCoreBeforeInitialization);
        test("rejects duplicate module ids atomically", this::rejectsDuplicateModuleIds);
        test("rejects duplicate adapter ids atomically", this::rejectsDuplicateAdapterIds);
        test("rejects duplicate protocol ids atomically", this::rejectsDuplicateProtocolIds);
        test("reserves the embedded latest protocol", this::reservesLatestProtocol);
        test("rejects nested jars before initialization", this::rejectsNestedJarBeforeInitialization);
        test("rejects entry points resolved from the parent", this::rejectsParentResolvedEntryPoint);
        test("closes and invalidates the catalog", this::closeInvalidatesCatalog);
        test("MVP release gate requires all six capabilities", this::mvpReleaseGate);
        System.out.println("Protocol module foundation tests passed: " + passed);
    }

    private void loadsValidModule() throws Exception {
        withDirectory(directory -> {
            createModuleJar(directory, "valid.jar", spec(
                    "fixture.ValidModule",
                    "valid-module",
                    "1.0.0",
                    "valid-adapter",
                    700,
                    null
            ));
            try (ProtocolModuleLoader loader = loaderWithoutBuiltIns()) {
                ProtocolModuleLoadReport report = loader.loadDirectory(directory);
                equal(1, report.loaded().size(), "loaded count");
                equal(0, report.rejected().size(), "rejected count");
                equal("valid-module", report.loaded().get(0).id(), "module id");
                JavaProtocolAdapter adapter = loader.adapterForProtocol(700).orElseThrow();
                equal("valid-adapter", adapter.id(), "adapter id");
                check(adapter.capabilities().contains(ProtocolCapability.STATUS), "fixture capability missing");
            }
        });
    }

    private void rejectsIncompatibleSpiBeforeInitialization() throws Exception {
        String marker = "endlinkjava.test.spi." + System.nanoTime();
        withDirectory(directory -> {
            ModuleSpec spec = spec(
                    "fixture.IncompatibleSpi",
                    "incompatible-spi",
                    "1.0.0",
                    "spi-adapter",
                    701,
                    marker
            ).withManifest(ProtocolModuleLoader.ATTRIBUTE_SPI_VERSION, "2");
            createModuleJar(directory, "incompatible-spi.jar", spec);
            try (ProtocolModuleLoader loader = loaderWithoutBuiltIns()) {
                ProtocolModuleLoadReport report = loader.loadDirectory(directory);
                rejectedBecause(report, "SPI version");
                equal(null, System.getProperty(marker), "incompatible class must not initialize");
            }
        });
    }

    private void rejectsIncompatibleCoreBeforeInitialization() throws Exception {
        String marker = "endlinkjava.test.core." + System.nanoTime();
        withDirectory(directory -> {
            ModuleSpec spec = spec(
                    "fixture.IncompatibleCore",
                    "incompatible-core",
                    "1.0.0",
                    "core-adapter",
                    702,
                    marker
            )
                    .withManifest(ProtocolModuleLoader.ATTRIBUTE_CORE_API_MIN, "2")
                    .withManifest(ProtocolModuleLoader.ATTRIBUTE_CORE_API_MAX, "3");
            createModuleJar(directory, "incompatible-core.jar", spec);
            try (ProtocolModuleLoader loader = loaderWithoutBuiltIns()) {
                ProtocolModuleLoadReport report = loader.loadDirectory(directory);
                rejectedBecause(report, "outside supported range");
                equal(null, System.getProperty(marker), "incompatible class must not initialize");
            }
        });
    }

    private void rejectsDuplicateModuleIds() throws Exception {
        withDirectory(directory -> {
            createModuleJar(directory, "a.jar", spec(
                    "fixture.ModuleIdA", "same-module", "1", "adapter-a", 703, null));
            createModuleJar(directory, "b.jar", spec(
                    "fixture.ModuleIdB", "same-module", "1", "adapter-b", 704, null));
            try (ProtocolModuleLoader loader = loaderWithoutBuiltIns()) {
                ProtocolModuleLoadReport report = loader.loadDirectory(directory);
                equal(1, report.loaded().size(), "one duplicate-id module should load");
                rejectedBecause(report, "Duplicate module id");
                check(loader.adapterForProtocol(703).isPresent(), "first module missing");
                check(loader.adapterForProtocol(704).isEmpty(), "rejected module was partially registered");
            }
        });
    }

    private void rejectsDuplicateAdapterIds() throws Exception {
        withDirectory(directory -> {
            createModuleJar(directory, "a.jar", spec(
                    "fixture.AdapterIdA", "module-a", "1", "same-adapter", 705, null));
            createModuleJar(directory, "b.jar", spec(
                    "fixture.AdapterIdB", "module-b", "1", "same-adapter", 706, null));
            try (ProtocolModuleLoader loader = loaderWithoutBuiltIns()) {
                ProtocolModuleLoadReport report = loader.loadDirectory(directory);
                rejectedBecause(report, "Duplicate adapter id");
                check(loader.adapterForProtocol(705).isPresent(), "first adapter missing");
                check(loader.adapterForProtocol(706).isEmpty(), "rejected adapter was partially registered");
            }
        });
    }

    private void rejectsDuplicateProtocolIds() throws Exception {
        withDirectory(directory -> {
            createModuleJar(directory, "a.jar", spec(
                    "fixture.ProtocolIdA", "module-c", "1", "adapter-c", 707, null));
            createModuleJar(directory, "b.jar", spec(
                    "fixture.ProtocolIdB", "module-d", "1", "adapter-d", 707, null));
            try (ProtocolModuleLoader loader = loaderWithoutBuiltIns()) {
                ProtocolModuleLoadReport report = loader.loadDirectory(directory);
                rejectedBecause(report, "already supplied");
                equal(2, loader.modules().size() + report.rejected().size(), "catalog accounting");
            }
        });
    }

    private void reservesLatestProtocol() throws Exception {
        withDirectory(directory -> {
            createModuleJar(directory, "override.jar", spec(
                    "fixture.LatestOverride", "latest-override", "1", "override", 776, null));
            JavaProtocolModule latest = builtIn("java-latest", "latest", 776, Set.of());
            try (ProtocolModuleLoader loader = new ProtocolModuleLoader(List.of(latest), Set.of(776))) {
                JavaProtocolAdapter expected = loader.adapterForProtocol(776).orElseThrow();
                ProtocolModuleLoadReport report = loader.loadDirectory(directory);
                rejectedBecause(report, "reserved for the embedded latest adapter");
                check(loader.adapterForProtocol(776).orElseThrow() == expected, "reserved adapter was replaced");
            }
        });
    }

    private void rejectsNestedJarBeforeInitialization() throws Exception {
        String marker = "endlinkjava.test.nested." + System.nanoTime();
        withDirectory(directory -> {
            createModuleJar(directory, "nested.jar", spec(
                    "fixture.NestedJar", "nested-module", "1", "nested-adapter", 708, marker
            ).withNestedJar());
            try (ProtocolModuleLoader loader = loaderWithoutBuiltIns()) {
                ProtocolModuleLoadReport report = loader.loadDirectory(directory);
                rejectedBecause(report, "Nested jars are not allowed");
                equal(null, System.getProperty(marker), "nested-jar class must not initialize");
            }
        });
    }

    private void rejectsParentResolvedEntryPoint() throws Exception {
        System.clearProperty(PARENT_INITIALIZATION_MARKER);
        withDirectory(directory -> {
            ModuleSpec spec = spec(
                    ParentVisibleModule.class.getName(),
                    "parent-module",
                    "1",
                    "parent-adapter",
                    709,
                    null
            ).withoutCompiledClass();
            createModuleJar(directory, "parent.jar", spec);
            try (ProtocolModuleLoader loader = loaderWithoutBuiltIns()) {
                ProtocolModuleLoadReport report = loader.loadDirectory(directory);
                rejectedBecause(report, "resolved outside its jar");
                equal(null, System.getProperty(PARENT_INITIALIZATION_MARKER),
                        "parent-resolved entry point must not initialize");
            }
        });
    }

    private void closeInvalidatesCatalog() throws Exception {
        ProtocolModuleLoader loader = loaderWithoutBuiltIns();
        loader.close();
        loader.close();
        expectThrows(IllegalStateException.class, loader::modules, "closed loader must reject access");
    }

    private void mvpReleaseGate() {
        JavaProtocolAdapter incomplete = adapter("incomplete", 710, Set.of(ProtocolCapability.JOIN));
        check(!ProtocolReleaseGate.meetsMvp(incomplete), "incomplete adapter passed MVP gate");
        equal(5, ProtocolReleaseGate.missingMvpCapabilities(incomplete).size(), "missing capability count");

        JavaProtocolAdapter complete = adapter(
                "complete",
                711,
                EnumSet.copyOf(ProtocolReleaseGate.MVP_CAPABILITIES)
        );
        check(ProtocolReleaseGate.meetsMvp(complete), "complete adapter failed MVP gate");
    }

    private static ProtocolModuleLoader loaderWithoutBuiltIns() {
        return new ProtocolModuleLoader(List.of(), Set.of(776));
    }

    private static JavaProtocolModule builtIn(
            String moduleId,
            String adapterId,
            int protocol,
            Set<ProtocolCapability> capabilities
    ) {
        JavaProtocolAdapter adapter = adapter(adapterId, protocol, capabilities);
        return new JavaProtocolModule() {
            @Override
            public String id() {
                return moduleId;
            }

            @Override
            public String version() {
                return "test";
            }

            @Override
            public Collection<? extends JavaProtocolAdapter> adapters() {
                return List.of(adapter);
            }
        };
    }

    private static JavaProtocolAdapter adapter(
            String adapterId,
            int protocol,
            Set<ProtocolCapability> capabilities
    ) {
        return new JavaProtocolAdapter() {
            @Override
            public String id() {
                return adapterId;
            }

            @Override
            public int protocolVersion() {
                return protocol;
            }

            @Override
            public String minecraftVersion() {
                return "test";
            }

            @Override
            public Set<ProtocolCapability> capabilities() {
                return capabilities;
            }
        };
    }

    private static ModuleSpec spec(
            String className,
            String moduleId,
            String moduleVersion,
            String adapterId,
            int protocol,
            String initializationMarker
    ) {
        Map<String, String> manifest = new LinkedHashMap<>();
        manifest.put(ProtocolModuleLoader.ATTRIBUTE_MODULE_CLASS, className);
        manifest.put(ProtocolModuleLoader.ATTRIBUTE_MODULE_ID, moduleId);
        manifest.put(ProtocolModuleLoader.ATTRIBUTE_MODULE_VERSION, moduleVersion);
        manifest.put(ProtocolModuleLoader.ATTRIBUTE_SPI_VERSION, "1");
        manifest.put(ProtocolModuleLoader.ATTRIBUTE_CORE_API_MIN, "1");
        manifest.put(ProtocolModuleLoader.ATTRIBUTE_CORE_API_MAX, "1");
        return new ModuleSpec(
                className,
                moduleId,
                moduleVersion,
                adapterId,
                protocol,
                initializationMarker,
                manifest,
                false,
                true
        );
    }

    private static Path createModuleJar(Path directory, String filename, ModuleSpec spec) throws Exception {
        Path work = Files.createTempDirectory(directory, "compile-");
        Path classes = work.resolve("classes");
        Files.createDirectories(classes);
        if (spec.compileClass()) {
            compileModule(spec, work, classes);
        }

        Manifest manifest = new Manifest();
        manifest.getMainAttributes().put(Attributes.Name.MANIFEST_VERSION, "1.0");
        spec.manifestAttributes().forEach((key, value) ->
                manifest.getMainAttributes().putValue(key, value));

        Path jar = directory.resolve(filename);
        try (JarOutputStream output = new JarOutputStream(Files.newOutputStream(jar), manifest)) {
            try (Stream<Path> files = Files.walk(classes)) {
                for (Path file : files.filter(Files::isRegularFile).sorted().toList()) {
                    String name = classes.relativize(file).toString().replace('\\', '/');
                    JarEntry entry = new JarEntry(name);
                    entry.setTime(0L);
                    output.putNextEntry(entry);
                    Files.copy(file, output);
                    output.closeEntry();
                }
            }
            if (spec.nestedJar()) {
                JarEntry entry = new JarEntry("lib/nested.jar");
                entry.setTime(0L);
                output.putNextEntry(entry);
                output.write(new byte[]{0x50, 0x4b, 0x03, 0x04});
                output.closeEntry();
            }
        }
        deleteRecursively(work);
        return jar;
    }

    private static void compileModule(ModuleSpec spec, Path work, Path classes) throws IOException {
        int split = spec.className().lastIndexOf('.');
        String packageName = split < 0 ? "" : spec.className().substring(0, split);
        String simpleName = split < 0 ? spec.className() : spec.className().substring(split + 1);
        Path sourceDirectory = packageName.isEmpty()
                ? work
                : work.resolve(packageName.replace('.', '/'));
        Files.createDirectories(sourceDirectory);
        Path source = sourceDirectory.resolve(simpleName + ".java");
        Files.writeString(source, moduleSource(spec, packageName, simpleName));

        JavaCompiler compiler = ToolProvider.getSystemJavaCompiler();
        if (compiler == null) {
            throw new IllegalStateException("Tests require a JDK, not a JRE");
        }
        StringWriter diagnostics = new StringWriter();
        try (StandardJavaFileManager files = compiler.getStandardFileManager(null, null, null)) {
            boolean compiled = Boolean.TRUE.equals(compiler.getTask(
                    diagnostics,
                    files,
                    null,
                    List.of(
                            "--release", "17",
                            "-classpath", System.getProperty("java.class.path"),
                            "-d", classes.toString()
                    ),
                    null,
                    files.getJavaFileObjects(source.toFile())
            ).call());
            if (!compiled) {
                throw new AssertionError("Fixture compilation failed:\n" + diagnostics);
            }
        }
    }

    private static String moduleSource(ModuleSpec spec, String packageName, String simpleName) {
        String marker = spec.initializationMarker() == null
                ? ""
                : "static { System.setProperty(\"" + spec.initializationMarker() + "\", \"true\"); }";
        String packageLine = packageName.isEmpty() ? "" : "package " + packageName + ";";
        return packageLine + "\n"
                + "import java.util.*;\n"
                + "import org.endstone.endlinkjava.api.protocol.*;\n"
                + "public final class " + simpleName + " implements JavaProtocolModule {\n"
                + marker + "\n"
                + "  public " + simpleName + "() {}\n"
                + "  public String id() { return \"" + spec.moduleId() + "\"; }\n"
                + "  public String version() { return \"" + spec.moduleVersion() + "\"; }\n"
                + "  public Collection<? extends JavaProtocolAdapter> adapters() {\n"
                + "    return List.of(new JavaProtocolAdapter() {\n"
                + "      public String id() { return \"" + spec.adapterId() + "\"; }\n"
                + "      public int protocolVersion() { return " + spec.protocol() + "; }\n"
                + "      public String minecraftVersion() { return \"fixture\"; }\n"
                + "      public Set<ProtocolCapability> capabilities() { return Set.of(ProtocolCapability.STATUS); }\n"
                + "    });\n"
                + "  }\n"
                + "}\n";
    }

    private static void rejectedBecause(ProtocolModuleLoadReport report, String fragment) {
        equal(1, report.rejected().size(), "rejected count");
        check(
                report.rejected().get(0).reason().contains(fragment),
                "rejection did not contain '" + fragment + "': " + report.rejected().get(0).reason()
        );
    }

    private void test(String name, ThrowingRunnable test) throws Exception {
        try {
            test.run();
            passed++;
        } catch (Throwable throwable) {
            throw new AssertionError("Test failed: " + name, throwable);
        }
    }

    private static void withDirectory(DirectoryTest test) throws Exception {
        Path directory = Files.createTempDirectory("endlinkjava-module-test-");
        try {
            test.run(directory);
        } finally {
            deleteRecursively(directory);
        }
    }

    private static void deleteRecursively(Path path) throws IOException {
        if (!Files.exists(path)) {
            return;
        }
        try (Stream<Path> paths = Files.walk(path)) {
            for (Path entry : paths.sorted(Comparator.reverseOrder()).toList()) {
                Files.deleteIfExists(entry);
            }
        }
    }

    private static void expectThrows(
            Class<? extends Throwable> expected,
            ThrowingRunnable action,
            String message
    ) throws Exception {
        try {
            action.run();
        } catch (Throwable actual) {
            if (expected.isInstance(actual)) {
                return;
            }
            throw new AssertionError(message + "; expected " + expected.getName() + " but got " + actual, actual);
        }
        throw new AssertionError(message + "; expected " + expected.getName());
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }

    private static void equal(Object expected, Object actual, String message) {
        if (!java.util.Objects.equals(expected, actual)) {
            throw new AssertionError(message + "; expected=" + expected + " actual=" + actual);
        }
    }

    @FunctionalInterface
    private interface ThrowingRunnable {
        void run() throws Exception;
    }

    @FunctionalInterface
    private interface DirectoryTest {
        void run(Path directory) throws Exception;
    }

    private record ModuleSpec(
            String className,
            String moduleId,
            String moduleVersion,
            String adapterId,
            int protocol,
            String initializationMarker,
            Map<String, String> manifestAttributes,
            boolean nestedJar,
            boolean compileClass
    ) {
        private ModuleSpec {
            manifestAttributes = Map.copyOf(manifestAttributes);
        }

        private ModuleSpec withManifest(String name, String value) {
            Map<String, String> changed = new LinkedHashMap<>(manifestAttributes);
            changed.put(name, value);
            return new ModuleSpec(
                    className, moduleId, moduleVersion, adapterId, protocol,
                    initializationMarker, changed, nestedJar, compileClass
            );
        }

        private ModuleSpec withNestedJar() {
            return new ModuleSpec(
                    className, moduleId, moduleVersion, adapterId, protocol,
                    initializationMarker, manifestAttributes, true, compileClass
            );
        }

        private ModuleSpec withoutCompiledClass() {
            return new ModuleSpec(
                    className, moduleId, moduleVersion, adapterId, protocol,
                    initializationMarker, manifestAttributes, nestedJar, false
            );
        }
    }

    public static final class ParentVisibleModule implements JavaProtocolModule {
        static {
            System.setProperty(PARENT_INITIALIZATION_MARKER, "true");
        }

        @Override
        public String id() {
            return "parent-module";
        }

        @Override
        public String version() {
            return "1";
        }

        @Override
        public Collection<? extends JavaProtocolAdapter> adapters() {
            return List.of(adapter("parent-adapter", 709, Set.of()));
        }
    }
}
