/*
 * Copyright (c) 2026 EndlinkJava contributors
 * SPDX-License-Identifier: Apache-2.0
 */
package org.endstone.endlinkjava.bundle;

import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Properties;

/** Loads the candidate jar through an Endlink-like isolated classloader and exercises lifecycle. */
public final class StandaloneArtifactTestMain {
    private StandaloneArtifactTestMain() {
    }

    public static void main(String[] arguments) throws Exception {
        if (arguments.length != 2) {
            throw new IllegalArgumentException("expected EndlinkJava.jar and Endlink.jar paths");
        }
        Path pluginJar = Path.of(arguments[0]).toRealPath();
        Path endlinkJar = Path.of(arguments[1]).toRealPath();
        Path dataFolder = Files.createTempDirectory("endlinkjava-artifact-smoke-");
        int port = unusedPort();
        Files.writeString(dataFolder.resolve("config.properties"), config(port));

        try (URLClassLoader hostLoader = new URLClassLoader(
                "endlinkjava-artifact-host",
                new URL[] {endlinkJar.toUri().toURL()},
                ClassLoader.getPlatformClassLoader()
        ); URLClassLoader pluginLoader = new URLClassLoader(
                "endlinkjava-artifact-plugin",
                new URL[] {pluginJar.toUri().toURL()},
                hostLoader
        )) {
            ClassLoader previousContextLoader = Thread.currentThread().getContextClassLoader();
            Thread.currentThread().setContextClassLoader(hostLoader);
            try {
                Properties descriptor = descriptor(pluginLoader);
                equal("EndlinkJava", descriptor.getProperty("name"), "plugin name");
                String mainClass = descriptor.getProperty("main");
                equal("org.endstone.endlinkjava.plugin.EndlinkJavaPlugin", mainClass, "plugin main class");

                Class<?> endlinkPluginType = Class.forName(
                        "org.endstone.proxy.plugin.EndlinkPlugin",
                        true,
                        hostLoader
                );
                Class<?> pluginType = Class.forName(mainClass, true, pluginLoader);
                check(endlinkPluginType.isAssignableFrom(pluginType), "candidate implements host EndlinkPlugin");
                equal(pluginJar.toUri().toURL(), pluginType.getProtectionDomain().getCodeSource().getLocation(),
                        "plugin class originates in candidate jar");
                equal(endlinkJar.toUri().toURL(), endlinkPluginType.getProtectionDomain().getCodeSource().getLocation(),
                        "host API class originates in separate Endlink jar");

                Object plugin = pluginType.getDeclaredConstructor().newInstance();
                List<String> messages = new ArrayList<>();
                Class<?> contextType = Class.forName("org.endstone.proxy.plugin.PluginContext", true, hostLoader);
                Object context = Proxy.newProxyInstance(
                        hostLoader,
                        new Class<?>[] {contextType},
                        (proxy, method, methodArguments) -> switch (method.getName()) {
                            case "dataFolder" -> dataFolder;
                            case "proxyConfig" -> method.getReturnType()
                                    .getMethod("from", java.util.Properties.class)
                                    .invoke(null, new java.util.Properties());
                            case "info" -> {
                                messages.add((String) methodArguments[0]);
                                yield null;
                            }
                            case "addProtocolUpgrade" -> {
                                // The upgrade edges that let the Java frontend's 2169 reach 26.6x and
                                // 26.7x backends; registered by the plugin, recorded here.
                                messages.add("protocol-upgrade:" + methodArguments[0] + "->" + methodArguments[1]);
                                yield null;
                            }
                            case "addTrustedListener" ->
                                    throw new AssertionError("standalone plugin used a legacy Endlink extension path");
                            case "toString" -> "ArtifactPluginContext";
                            case "hashCode" -> System.identityHashCode(proxy);
                            case "equals" -> proxy == methodArguments[0];
                            default -> throw new AssertionError("unexpected PluginContext method " + method);
                        }
                );

                Method disable = pluginType.getMethod("onDisable");
                boolean enabled = false;
                try {
                    invoke(pluginType.getMethod("onEnable", contextType), plugin, context);
                    enabled = true;
                    Object runtime = runtime(hostLoader);
                    Class<?> runtimeType = Class.forName("org.endstone.proxy.plugin.PluginRuntime", true, hostLoader);
                    invoke(pluginType.getMethod("onProxyReady", runtimeType), plugin, runtime);
                    try (Socket socket = new Socket()) {
                        socket.connect(new InetSocketAddress("127.0.0.1", port), 2_000);
                    }
                    check(messages.stream().anyMatch(message -> message.contains("online authentication required")),
                            "isolated artifact reached listener-ready lifecycle");
                } finally {
                    if (enabled) {
                        invoke(disable, plugin);
                    }
                }
                expectConnectionRefused(port);
            } finally {
                Thread.currentThread().setContextClassLoader(previousContextLoader);
            }
        } finally {
            deleteTree(dataFolder);
        }

        System.out.println("Standalone artifact classloader/lifecycle test passed: 1");
    }

    private static Properties descriptor(ClassLoader pluginLoader) throws IOException {
        Properties descriptor = new Properties();
        try (InputStream input = pluginLoader.getResourceAsStream("endlink-plugin.properties")) {
            if (input == null) {
                throw new AssertionError("candidate has no endlink-plugin.properties");
            }
            descriptor.load(input);
        }
        return descriptor;
    }

    private static Object runtime(ClassLoader hostLoader) throws Exception {
        Class<?> descriptorType = Class.forName("org.endstone.proxy.frontend.FrontendDescriptor", true, hostLoader);
        Class<?> acceptorType = Class.forName("org.endstone.proxy.frontend.FrontendAcceptor", true, hostLoader);
        Class<?> serviceType = Class.forName("org.endstone.proxy.frontend.FrontendService", true, hostLoader);
        Class<?> runtimeType = Class.forName("org.endstone.proxy.plugin.PluginRuntime", true, hostLoader);

        Object[] registeredDescriptor = new Object[1];
        Object acceptor = Proxy.newProxyInstance(
                hostLoader,
                new Class<?>[] {acceptorType},
                (proxy, method, arguments) -> switch (method.getName()) {
                    case "descriptor" -> registeredDescriptor[0];
                    case "open" -> throw new AssertionError("artifact smoke test does not admit a player");
                    case "close" -> null;
                    case "toString" -> "ArtifactFrontendAcceptor";
                    case "hashCode" -> System.identityHashCode(proxy);
                    case "equals" -> proxy == arguments[0];
                    default -> throw new AssertionError("unexpected FrontendAcceptor method " + method);
                }
        );
        Object service = Proxy.newProxyInstance(
                hostLoader,
                new Class<?>[] {serviceType},
                (proxy, method, arguments) -> {
                    if ("register".equals(method.getName())) {
                        Object descriptor = arguments[0];
                        check(descriptorType.isInstance(descriptor), "registered descriptor has host type");
                        equal("java", descriptorType.getMethod("id").invoke(descriptor), "frontend id");
                        // A Bedrock backend validates this prefix inside the forged login's display
                        // name and refuses "*" with Disconnect(INVALID_NAME). See
                        // EndlinkJavaConfig#namePrefix.
                        equal("_", descriptorType.getMethod("namePrefix").invoke(descriptor), "frontend prefix");
                        registeredDescriptor[0] = descriptor;
                        return acceptor;
                    }
                    return objectMethod(proxy, method, arguments, "ArtifactFrontendService");
                }
        );
        return Proxy.newProxyInstance(
                hostLoader,
                new Class<?>[] {runtimeType},
                (proxy, method, arguments) -> {
                    if ("frontends".equals(method.getName())) {
                        return service;
                    }
                    return objectMethod(proxy, method, arguments, "ArtifactPluginRuntime");
                }
        );
    }

    private static Object objectMethod(Object proxy, Method method, Object[] arguments, String name) {
        return switch (method.getName()) {
            case "toString" -> name;
            case "hashCode" -> System.identityHashCode(proxy);
            case "equals" -> proxy == arguments[0];
            default -> throw new AssertionError("unexpected proxy method " + method);
        };
    }

    private static void invoke(Method method, Object receiver, Object... arguments) throws Exception {
        try {
            method.invoke(receiver, arguments);
        } catch (InvocationTargetException exception) {
            Throwable cause = exception.getCause();
            if (cause instanceof Exception checked) {
                throw checked;
            }
            if (cause instanceof Error error) {
                throw error;
            }
            throw new AssertionError("plugin lifecycle threw a non-Exception throwable", cause);
        }
    }

    private static String config(int port) {
        return """
                listener-address=127.0.0.1
                listener-port=%d
                max-java-players=8
                max-connections-per-address=2
                status-description=Artifact smoke test
                compression-threshold=256
                handshake-timeout-seconds=2
                login-timeout-seconds=2
                configuration-timeout-seconds=2
                verify-client-ip=false
                auth-global-attempts-per-minute=60
                auth-global-burst=8
                auth-address-attempts-per-minute=6
                auth-address-burst=2
                auth-upstream-backoff-seconds=30
                """.formatted(port);
    }

    private static int unusedPort() throws IOException {
        InetAddress loopback = InetAddress.getByAddress(new byte[] {127, 0, 0, 1});
        try (ServerSocket socket = new ServerSocket(0, 1, loopback)) {
            return socket.getLocalPort();
        }
    }

    private static void expectConnectionRefused(int port) throws Exception {
        try (Socket socket = new Socket()) {
            try {
                socket.connect(new InetSocketAddress("127.0.0.1", port), 1_000);
            } catch (IOException expected) {
                return;
            }
        }
        throw new AssertionError("listener still accepted after isolated artifact disable");
    }

    private static void deleteTree(Path root) throws IOException {
        try (var paths = Files.walk(root)) {
            for (Path path : paths.sorted(Comparator.reverseOrder()).toList()) {
                Files.deleteIfExists(path);
            }
        }
    }

    private static void equal(Object expected, Object actual, String detail) {
        if (!java.util.Objects.equals(expected, actual)) {
            throw new AssertionError(detail + "; expected=" + expected + " actual=" + actual);
        }
    }

    private static void check(boolean condition, String detail) {
        if (!condition) {
            throw new AssertionError(detail);
        }
    }
}
