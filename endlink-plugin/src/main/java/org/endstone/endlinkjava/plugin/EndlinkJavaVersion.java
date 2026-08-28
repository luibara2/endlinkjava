package org.endstone.endlinkjava.plugin;

import java.io.InputStream;
import java.net.URI;
import java.net.URL;
import java.util.jar.JarFile;
import java.util.jar.Manifest;

/**
 * What this EndlinkJava build calls itself, read from the jar it is running out of.
 *
 * <p>The addon lives inside another process's log, so "which EndlinkJava is this?" is harder to
 * answer than it looks: the proxy prints its own version, the jar sits in a {@code plugins/} folder
 * that a deployment overwrites in place, and two builds of this project produce files with the same
 * name. Naming the build in its first log line is what makes a report about it checkable.
 *
 * <p>Reports the Java protocol too. That is the number a Java player's client is matched against, so
 * a mismatch there explains a refused join on its own, and it is otherwise invisible until someone
 * fails to connect.
 *
 * <p>Values come from the manifest {@code bundle/build.gradle} writes. Running from loose classes
 * there is no manifest, and this reports {@value #UNVERSIONED} rather than inventing a number.
 */
public final class EndlinkJavaVersion {

    /** What an unpackaged build reports. Not a version, and deliberately not shaped like one. */
    public static final String UNVERSIONED = "dev";

    private static final String VERSION = readAttribute("Implementation-Version");
    private static final String JAVA_PROTOCOL = readAttribute("EndlinkJava-Latest-Java-Protocol");

    private EndlinkJavaVersion() {
    }

    /** The build's version, or {@value #UNVERSIONED} when it is not running from a built jar. */
    public static String version() {
        return VERSION == null ? UNVERSIONED : VERSION;
    }

    /** The newest Java protocol this build speaks, or {@value #UNVERSIONED} outside a built jar. */
    public static String javaProtocol() {
        return JAVA_PROTOCOL == null ? UNVERSIONED : JAVA_PROTOCOL;
    }

    /** One line naming the build, for the startup log. */
    public static String describe() {
        return "EndlinkJava " + version() + " (Java protocol " + javaProtocol() + ")";
    }

    /**
     * Reads one manifest attribute of <em>this</em> jar.
     *
     * <p>Deliberately not {@code getResource("/META-INF/MANIFEST.MF")}: this class is loaded by the
     * proxy's plugin classloader alongside the proxy's own jar and everything it bundles, so the
     * first manifest on that classpath is very often not ours. Resolving this class's own location
     * and reading the manifest beside it asks the only question that has one answer.
     */
    private static String readAttribute(String name) {
        try {
            URL location = EndlinkJavaVersion.class.getResource("EndlinkJavaVersion.class");
            if (location == null || !"jar".equals(location.getProtocol())) {
                return null;
            }
            String spec = location.toString();
            int separator = spec.indexOf("!/");
            if (separator < 0) {
                return null;
            }
            URI manifest = URI.create(spec.substring(0, separator + 2) + JarFile.MANIFEST_NAME);
            try (InputStream stream = manifest.toURL().openStream()) {
                String value = new Manifest(stream).getMainAttributes().getValue(name);
                return value == null || value.isBlank() ? null : value;
            }
        } catch (Exception readingTheManifestIsNeverWorthFailingAnEnableFor) {
            // An addon that refuses to enable because it could not read its own version is worse
            // than one whose log line is vague. The proxy runs without it either way.
            return null;
        }
    }
}
