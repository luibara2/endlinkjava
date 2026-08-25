package org.endstone.endlinkjava.core.module;

import org.endstone.endlinkjava.api.protocol.JavaProtocolAdapter;
import org.endstone.endlinkjava.api.protocol.JavaProtocolModule;
import org.endstone.endlinkjava.api.protocol.ProtocolCapability;

import java.io.IOException;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.security.CodeSource;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.Enumeration;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.jar.Attributes;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;
import java.util.jar.Manifest;
import java.util.regex.Pattern;

/**
 * Loads optional protocol modules from individual jars.
 *
 * <p>This is classloader isolation, not a security sandbox. Installing a module grants it the same
 * process privileges as any other plugin code. Isolation prevents accidental sibling-module linkage
 * and permits every accepted jar to be closed cleanly on shutdown.</p>
 *
 * <p>All manifest compatibility checks happen before the module entry point is initialized. A
 * candidate is registered atomically only after every adapter has passed validation and conflict
 * checks.</p>
 */
public final class ProtocolModuleLoader implements AutoCloseable {
    public static final int CURRENT_SPI_VERSION = 1;
    public static final int CURRENT_CORE_API_VERSION = 1;

    public static final String ATTRIBUTE_MODULE_CLASS = "EndlinkJava-Module-Class";
    public static final String ATTRIBUTE_MODULE_ID = "EndlinkJava-Module-Id";
    public static final String ATTRIBUTE_MODULE_VERSION = "EndlinkJava-Module-Version";
    public static final String ATTRIBUTE_SPI_VERSION = "EndlinkJava-SPI-Version";
    public static final String ATTRIBUTE_CORE_API_MIN = "EndlinkJava-Core-API-Min";
    public static final String ATTRIBUTE_CORE_API_MAX = "EndlinkJava-Core-API-Max";

    private static final Pattern IDENTIFIER = Pattern.compile("[a-z0-9][a-z0-9._-]{0,63}");
    private static final int MAX_VERSION_TEXT_LENGTH = 128;

    private final int spiVersion;
    private final int coreApiVersion;
    private final Set<Integer> reservedProtocolVersions;
    private final ClassLoader moduleParent;
    private final Map<String, ModuleEntry> modulesById = new LinkedHashMap<>();
    private final Map<String, AdapterEntry> adaptersById = new LinkedHashMap<>();
    private final Map<Integer, AdapterEntry> adaptersByProtocol = new LinkedHashMap<>();
    private final List<URLClassLoader> optionalClassLoaders = new ArrayList<>();
    private boolean closed;

    public ProtocolModuleLoader(
            Collection<? extends JavaProtocolModule> builtInModules,
            Set<Integer> reservedProtocolVersions
    ) {
        this(
                CURRENT_SPI_VERSION,
                CURRENT_CORE_API_VERSION,
                builtInModules,
                reservedProtocolVersions,
                JavaProtocolModule.class.getClassLoader()
        );
    }

    ProtocolModuleLoader(
            int spiVersion,
            int coreApiVersion,
            Collection<? extends JavaProtocolModule> builtInModules,
            Set<Integer> reservedProtocolVersions,
            ClassLoader moduleParent
    ) {
        if (spiVersion < 1 || coreApiVersion < 1) {
            throw new IllegalArgumentException("SPI and core API versions must be positive");
        }
        this.spiVersion = spiVersion;
        this.coreApiVersion = coreApiVersion;
        this.reservedProtocolVersions = positiveProtocols(reservedProtocolVersions);
        this.moduleParent = Objects.requireNonNull(moduleParent, "moduleParent");

        Collection<? extends JavaProtocolModule> modules = Objects.requireNonNull(
                builtInModules,
                "builtInModules"
        );
        for (JavaProtocolModule module : modules) {
            try {
                ValidatedModule validated = validateModule(module, null, null);
                ensureNoConflicts(validated, false);
                commit(validated, true, null, null);
            } catch (ModuleValidationException exception) {
                throw new IllegalArgumentException("Invalid built-in protocol module: " + exception.getMessage(), exception);
            }
        }
    }

    /**
     * Creates the directory when absent, then scans its direct {@code *.jar} children by filename.
     * Symlinks and subdirectories are ignored.
     */
    public synchronized ProtocolModuleLoadReport loadDirectory(Path directory) throws IOException {
        requireOpen();
        Objects.requireNonNull(directory, "directory");
        Files.createDirectories(directory);
        if (!Files.isDirectory(directory, LinkOption.NOFOLLOW_LINKS)) {
            throw new IOException("Protocol module path is not a directory: " + directory);
        }

        List<Path> jars;
        try (var entries = Files.list(directory)) {
            jars = entries
                    .filter(path -> Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS))
                    .filter(path -> path.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".jar"))
                    .sorted(Comparator.comparing(path -> path.getFileName().toString()))
                    .toList();
        }

        List<LoadedProtocolModule> loaded = new ArrayList<>();
        List<RejectedProtocolModule> rejected = new ArrayList<>();
        for (Path jar : jars) {
            try {
                loaded.add(loadJar(jar));
            } catch (ModuleValidationException | ReflectiveOperationException | RuntimeException | LinkageError exception) {
                rejected.add(new RejectedProtocolModule(jar, conciseMessage(exception)));
            } catch (IOException exception) {
                rejected.add(new RejectedProtocolModule(jar, "Unable to read module jar: " + conciseMessage(exception)));
            }
        }
        return new ProtocolModuleLoadReport(loaded, rejected);
    }

    /** All built-in and optional modules, in deterministic registration order. */
    public synchronized List<LoadedProtocolModule> modules() {
        requireOpen();
        return modulesById.values().stream().map(ModuleEntry::metadata).toList();
    }

    /** Returns the executable adapter object owned by its built-in or optional module. */
    public synchronized Optional<JavaProtocolAdapter> adapterForProtocol(int protocolVersion) {
        requireOpen();
        AdapterEntry entry = adaptersByProtocol.get(protocolVersion);
        return entry == null ? Optional.empty() : Optional.of(entry.adapter());
    }

    public int spiVersion() {
        return spiVersion;
    }

    public int coreApiVersion() {
        return coreApiVersion;
    }

    private LoadedProtocolModule loadJar(Path jar) throws IOException, ReflectiveOperationException,
            ModuleValidationException {
        Path realJar = jar.toRealPath(LinkOption.NOFOLLOW_LINKS);
        ModuleManifest moduleManifest = readManifest(realJar);

        URLClassLoader classLoader = new URLClassLoader(
                "endlinkjava-protocol-" + moduleManifest.moduleId(),
                new URL[]{realJar.toUri().toURL()},
                moduleParent
        );
        boolean accepted = false;
        try {
            Class<?> entryType = Class.forName(moduleManifest.moduleClass(), false, classLoader);
            requireClassCameFromJar(entryType, realJar);
            Object instance = entryType.getDeclaredConstructor().newInstance();
            if (!(instance instanceof JavaProtocolModule module)) {
                throw new ModuleValidationException(
                        moduleManifest.moduleClass() + " does not implement JavaProtocolModule"
                );
            }

            ValidatedModule validated = validateModule(
                    module,
                    moduleManifest.moduleId(),
                    moduleManifest.moduleVersion()
            );
            ensureNoConflicts(validated, true);
            LoadedProtocolModule loaded = commit(validated, false, realJar, classLoader).metadata();
            optionalClassLoaders.add(classLoader);
            accepted = true;
            return loaded;
        } finally {
            if (!accepted) {
                classLoader.close();
            }
        }
    }

    private ModuleManifest readManifest(Path jar) throws IOException, ModuleValidationException {
        try (JarFile jarFile = new JarFile(jar.toFile())) {
            Manifest manifest = jarFile.getManifest();
            if (manifest == null) {
                throw new ModuleValidationException("Missing META-INF/MANIFEST.MF");
            }
            Attributes attributes = manifest.getMainAttributes();
            String manifestClassPath = attributes.getValue(Attributes.Name.CLASS_PATH);
            if (manifestClassPath != null && !manifestClassPath.isBlank()) {
                throw new ModuleValidationException("Manifest Class-Path is not allowed");
            }

            Enumeration<JarEntry> entries = jarFile.entries();
            while (entries.hasMoreElements()) {
                String name = entries.nextElement().getName();
                if (name.toLowerCase(Locale.ROOT).endsWith(".jar")) {
                    throw new ModuleValidationException("Nested jars are not allowed: " + name);
                }
            }

            String moduleClass = required(attributes, ATTRIBUTE_MODULE_CLASS);
            String moduleId = validateIdentifier(required(attributes, ATTRIBUTE_MODULE_ID), "module id");
            String moduleVersion = validateText(
                    required(attributes, ATTRIBUTE_MODULE_VERSION),
                    "module version"
            );
            int declaredSpi = positiveInteger(attributes, ATTRIBUTE_SPI_VERSION);
            int coreApiMin = positiveInteger(attributes, ATTRIBUTE_CORE_API_MIN);
            int coreApiMax = positiveInteger(attributes, ATTRIBUTE_CORE_API_MAX);

            if (declaredSpi != spiVersion) {
                throw new ModuleValidationException(
                        "SPI version " + declaredSpi + " is incompatible with required version " + spiVersion
                );
            }
            if (coreApiMin > coreApiMax) {
                throw new ModuleValidationException("Core API minimum is greater than maximum");
            }
            if (coreApiVersion < coreApiMin || coreApiVersion > coreApiMax) {
                throw new ModuleValidationException(
                        "Core API " + coreApiVersion + " is outside supported range "
                                + coreApiMin + ".." + coreApiMax
                );
            }
            if (moduleClass.isBlank() || moduleClass.length() > 256 || moduleClass.chars().anyMatch(Character::isWhitespace)) {
                throw new ModuleValidationException("Invalid module entry-point class name");
            }
            return new ModuleManifest(moduleClass, moduleId, moduleVersion);
        }
    }

    private ValidatedModule validateModule(
            JavaProtocolModule module,
            String expectedId,
            String expectedVersion
    ) throws ModuleValidationException {
        if (module == null) {
            throw new ModuleValidationException("Module entry point returned null");
        }
        String id = validateIdentifier(call(module::id, "module id"), "module id");
        String version = validateText(call(module::version, "module version"), "module version");
        if (expectedId != null && !expectedId.equals(id)) {
            throw new ModuleValidationException(
                    "Manifest module id " + expectedId + " does not match implementation id " + id
            );
        }
        if (expectedVersion != null && !expectedVersion.equals(version)) {
            throw new ModuleValidationException(
                    "Manifest module version " + expectedVersion
                            + " does not match implementation version " + version
            );
        }

        Collection<? extends JavaProtocolAdapter> supplied = call(module::adapters, "adapter collection");
        if (supplied == null || supplied.isEmpty()) {
            throw new ModuleValidationException("Module " + id + " supplies no protocol adapters");
        }

        List<AdapterCandidate> adapters = new ArrayList<>();
        Set<String> localIds = new LinkedHashSet<>();
        Set<Integer> localProtocols = new LinkedHashSet<>();
        for (JavaProtocolAdapter adapter : supplied) {
            if (adapter == null) {
                throw new ModuleValidationException("Module " + id + " contains a null adapter");
            }
            String adapterId = validateIdentifier(call(adapter::id, "adapter id"), "adapter id");
            int protocolVersion = call(adapter::protocolVersion, "protocol version");
            if (protocolVersion < 1) {
                throw new ModuleValidationException(
                        "Adapter " + adapterId + " has non-positive protocol version " + protocolVersion
                );
            }
            String minecraftVersion = validateText(
                    call(adapter::minecraftVersion, "Minecraft version"),
                    "Minecraft version"
            );
            Set<ProtocolCapability> capabilities = call(adapter::capabilities, "capabilities");
            if (capabilities == null || capabilities.stream().anyMatch(Objects::isNull)) {
                throw new ModuleValidationException("Adapter " + adapterId + " has invalid capabilities");
            }
            if (!localIds.add(adapterId)) {
                throw new ModuleValidationException("Duplicate adapter id inside module: " + adapterId);
            }
            if (!localProtocols.add(protocolVersion)) {
                throw new ModuleValidationException(
                        "Duplicate protocol version inside module: " + protocolVersion
                );
            }
            ProtocolAdapterMetadata metadata = new ProtocolAdapterMetadata(
                    adapterId,
                    protocolVersion,
                    minecraftVersion,
                    Set.copyOf(capabilities)
            );
            adapters.add(new AdapterCandidate(adapter, metadata));
        }
        return new ValidatedModule(module, id, version, List.copyOf(adapters));
    }

    private void ensureNoConflicts(ValidatedModule module, boolean optional) throws ModuleValidationException {
        if (modulesById.containsKey(module.id())) {
            throw new ModuleValidationException("Duplicate module id: " + module.id());
        }
        for (AdapterCandidate adapter : module.adapters()) {
            ProtocolAdapterMetadata metadata = adapter.metadata();
            if (optional && reservedProtocolVersions.contains(metadata.protocolVersion())) {
                throw new ModuleValidationException(
                        "Protocol " + metadata.protocolVersion() + " is reserved for the embedded latest adapter"
                );
            }
            AdapterEntry idConflict = adaptersById.get(metadata.id());
            if (idConflict != null) {
                throw new ModuleValidationException(
                        "Duplicate adapter id " + metadata.id() + " already supplied by " + idConflict.moduleId()
                );
            }
            AdapterEntry protocolConflict = adaptersByProtocol.get(metadata.protocolVersion());
            if (protocolConflict != null) {
                throw new ModuleValidationException(
                        "Protocol " + metadata.protocolVersion() + " already supplied by "
                                + protocolConflict.moduleId()
                );
            }
        }
    }

    private ModuleEntry commit(
            ValidatedModule module,
            boolean builtIn,
            Path source,
            URLClassLoader classLoader
    ) {
        LoadedProtocolModule metadata = new LoadedProtocolModule(
                module.id(),
                module.version(),
                builtIn,
                source,
                module.adapters().stream().map(AdapterCandidate::metadata).toList()
        );
        ModuleEntry entry = new ModuleEntry(metadata, module.module(), classLoader);
        modulesById.put(module.id(), entry);
        for (AdapterCandidate candidate : module.adapters()) {
            AdapterEntry adapterEntry = new AdapterEntry(module.id(), candidate.adapter(), candidate.metadata());
            adaptersById.put(candidate.metadata().id(), adapterEntry);
            adaptersByProtocol.put(candidate.metadata().protocolVersion(), adapterEntry);
        }
        return entry;
    }

    private static void requireClassCameFromJar(Class<?> entryType, Path expectedJar)
            throws ModuleValidationException {
        CodeSource codeSource = entryType.getProtectionDomain().getCodeSource();
        URL location = codeSource == null ? null : codeSource.getLocation();
        if (location == null) {
            throw new ModuleValidationException("Cannot establish module entry-point origin");
        }
        try {
            URI uri = location.toURI();
            Path actual = Path.of(uri).toRealPath(LinkOption.NOFOLLOW_LINKS);
            if (!actual.equals(expectedJar)) {
                throw new ModuleValidationException(
                        "Module entry point resolved outside its jar: " + actual
                );
            }
        } catch (IOException | URISyntaxException | IllegalArgumentException exception) {
            throw new ModuleValidationException("Cannot verify module entry-point origin", exception);
        }
    }

    private static Set<Integer> positiveProtocols(Set<Integer> protocols) {
        Objects.requireNonNull(protocols, "reservedProtocolVersions");
        LinkedHashSet<Integer> copy = new LinkedHashSet<>();
        for (Integer protocol : protocols) {
            if (protocol == null || protocol < 1) {
                throw new IllegalArgumentException("Reserved protocol versions must be positive");
            }
            copy.add(protocol);
        }
        return Set.copyOf(copy);
    }

    private static String required(Attributes attributes, String name) throws ModuleValidationException {
        String value = attributes.getValue(name);
        if (value == null || value.isBlank()) {
            throw new ModuleValidationException("Missing manifest attribute " + name);
        }
        return value.trim();
    }

    private static int positiveInteger(Attributes attributes, String name) throws ModuleValidationException {
        String value = required(attributes, name);
        try {
            int parsed = Integer.parseInt(value);
            if (parsed < 1) {
                throw new NumberFormatException("not positive");
            }
            return parsed;
        } catch (NumberFormatException exception) {
            throw new ModuleValidationException("Manifest attribute " + name + " must be a positive integer");
        }
    }

    private static String validateIdentifier(String value, String description) throws ModuleValidationException {
        if (value == null || !IDENTIFIER.matcher(value).matches()) {
            throw new ModuleValidationException(
                    "Invalid " + description + "; expected " + IDENTIFIER.pattern()
            );
        }
        return value;
    }

    private static String validateText(String value, String description) throws ModuleValidationException {
        if (value == null
                || value.isBlank()
                || value.length() > MAX_VERSION_TEXT_LENGTH
                || !value.equals(value.trim())
                || value.chars().anyMatch(Character::isISOControl)) {
            throw new ModuleValidationException("Invalid " + description);
        }
        return value;
    }

    private static <T> T call(CheckedSupplier<T> supplier, String description) throws ModuleValidationException {
        try {
            return supplier.get();
        } catch (RuntimeException | LinkageError exception) {
            throw new ModuleValidationException("Module failed while reading " + description, exception);
        }
    }

    private static int call(CheckedIntSupplier supplier, String description) throws ModuleValidationException {
        try {
            return supplier.getAsInt();
        } catch (RuntimeException | LinkageError exception) {
            throw new ModuleValidationException("Module failed while reading " + description, exception);
        }
    }

    private static String conciseMessage(Throwable throwable) {
        String message = throwable.getMessage();
        return message == null || message.isBlank()
                ? throwable.getClass().getSimpleName()
                : message;
    }

    private void requireOpen() {
        if (closed) {
            throw new IllegalStateException("Protocol module loader is closed");
        }
    }

    @Override
    public synchronized void close() {
        if (closed) {
            return;
        }
        closed = true;
        for (int i = optionalClassLoaders.size() - 1; i >= 0; i--) {
            try {
                optionalClassLoaders.get(i).close();
            } catch (IOException ignored) {
                // Shutdown is best-effort; the classloader no longer participates in the catalog.
            }
        }
        optionalClassLoaders.clear();
        modulesById.clear();
        adaptersById.clear();
        adaptersByProtocol.clear();
    }

    @FunctionalInterface
    private interface CheckedSupplier<T> {
        T get();
    }

    @FunctionalInterface
    private interface CheckedIntSupplier {
        int getAsInt();
    }

    private record ModuleManifest(String moduleClass, String moduleId, String moduleVersion) {
    }

    private record AdapterCandidate(JavaProtocolAdapter adapter, ProtocolAdapterMetadata metadata) {
    }

    private record ValidatedModule(
            JavaProtocolModule module,
            String id,
            String version,
            List<AdapterCandidate> adapters
    ) {
    }

    private record ModuleEntry(
            LoadedProtocolModule metadata,
            JavaProtocolModule module,
            URLClassLoader classLoader
    ) {
    }

    private record AdapterEntry(
            String moduleId,
            JavaProtocolAdapter adapter,
            ProtocolAdapterMetadata metadata
    ) {
    }

    private static final class ModuleValidationException extends Exception {
        private static final long serialVersionUID = 1L;

        private ModuleValidationException(String message) {
            super(message);
        }

        private ModuleValidationException(String message, Throwable cause) {
            super(message, cause);
        }
    }
}
