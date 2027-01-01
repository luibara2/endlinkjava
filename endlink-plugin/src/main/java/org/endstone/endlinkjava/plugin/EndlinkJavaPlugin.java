/*
 * Copyright (c) 2026 EndlinkJava contributors
 * SPDX-License-Identifier: Apache-2.0
 */
package org.endstone.endlinkjava.plugin;

import org.endstone.proxy.frontend.FrontendAcceptor;
import org.endstone.proxy.frontend.FrontendDescriptor;
import org.endstone.proxy.plugin.EndlinkPlugin;
import org.endstone.proxy.plugin.PluginContext;
import org.endstone.proxy.plugin.PluginRuntime;
import org.endstone.proxy.protocol.CanonicalProtocol;
import org.endstone.endlinkjava.auth.JavaOnlineCrypto;
import org.endstone.endlinkjava.auth.JdkSessionVerifier;
import org.endstone.endlinkjava.core.module.RejectedProtocolModule;

import java.nio.file.Path;
import java.security.KeyPair;
import javax.security.auth.DestroyFailedException;

/** Endlink lifecycle entry point for the standalone Java frontend. */
public final class EndlinkJavaPlugin implements EndlinkPlugin {
    /**
     * The Bedrock release this frontend presents itself to the proxy as.
     *
     * <p>1.26.45, protocol 2169, because it is the one version the proxy can route both ways from.
     * Endlink's graph goes newer client to older backend, plus one upgrade edge it owns: 2169 to
     * 2193. From 2169 a player therefore reaches a 1.26.40-1.26.44 backend by the identity edge and a
     * 1.26.50 backend by that upgrade edge, which is exactly the path a real 1.26.45 Bedrock client
     * takes. This declared 2168 until 2026-09-25, and 2168 has no edge upwards at all: every switch
     * to a 1.26.50 backend was refused with "client 1.26.40 (protocol 2168) cannot connect to backend
     * 1.26.50 (protocol 2193)", whatever Java version the player was actually on.
     *
     * <p>Nothing this side reads changes with it. 2168 and 2169 are one wire format and one block
     * palette (they differ only in a scoreboard constant each codec settles for itself), so the 2168
     * block mapping and every packet reader here see what they always saw; a 1.26.50 backend's
     * blocks arrive already renumbered into that palette by the upgrade edge.
     */
    static final CanonicalProtocol CANONICAL_BEDROCK = CanonicalProtocol.V1_26_45;

    private PluginContext context;
    private EndlinkJavaConfig config;
    private JavaAllowlist allowlist;
    private EndlinkJavaRuntime protocolRuntime;
    private KeyPair loginKeyPair;
    private JdkSessionVerifier sessionVerifier;
    private FrontendAcceptor frontendAcceptor;
    private JavaTcpListener listener;
    private EndlinkJavaPackServer packServer;

    @Override
    public synchronized void onEnable(PluginContext pluginContext) throws Exception {
        if (context != null) {
            throw new IllegalStateException("EndlinkJava is already enabled");
        }
        context = java.util.Objects.requireNonNull(pluginContext, "pluginContext");
        // First thing this addon says, and before anything that can fail. An enable that dies on a
        // bad config or a rejected protocol module still names the build it died in.
        context.info(EndlinkJavaVersion.describe() + " loading.");

        boolean enabled = false;
        try {
            config = EndlinkJavaConfig.load(context.dataFolder());
            allowlist = new JavaAllowlist(
                    context.dataFolder().resolve(JavaAllowlist.FILE_NAME), context::info);
            allowlist.createIfMissing();
            context.info(config.allowlistEnabled()
                    ? "Java allowlist is on with " + allowlist.entries().size() + " accounts"
                    : "Java allowlist is off: every Java account may join");
            // The Java frontend presents as 2169 (CANONICAL_BEDROCK); the proxy's own graph reaches
            // 2193 through its 2169->2193 upgrade edge, and this edge completes the chain to 2225,
            // so Java players can join 1.26.60-1.26.66 backends. Owned by the addon on purpose:
            // without it the proxy is a plain Bedrock proxy and has no way up to 2225 at all.
            context.addProtocolUpgrade(
                    CanonicalProtocol.V1_26_50,
                    CanonicalProtocol.V1_26_60,
                    LegacyClientTo2225Translator.INSTANCE
            );
            context.addProtocolUpgrade(
                    CanonicalProtocol.V1_26_60,
                    CanonicalProtocol.V1_26_70,
                    LegacyClientTo2259Translator.INSTANCE
            );
            if (!config.captureDirectory().isBlank()) {
                java.nio.file.Path captures = context.dataFolder().resolve(config.captureDirectory());
                org.endstone.endlinkjava.transport.JavaPacketStream.captureTo(captures);
                context.info("Recording every Java connection's packets into " + captures
                        + " - a diagnostic; turn it off again with capture-directory=");
            }
            // Bedrock players' skins, which a Java client draws only when Mojang signed them.
            BedrockSkins.configure(config.mineskinApiKey(), config.geyserSkinLookup(),
                    context.dataFolder(), context::info);
            // The mappings and packs directories, made here if they are absent so an operator finds
            // them with their explanation in them rather than having to be told they exist. Nothing
            // in them is required: with an empty pair every custom thing still draws as a
            // placeholder, and these are what make it draw correctly.
            int translations = BedrockLang.load(context.dataFolder());
            if (translations > 0) {
                context.info("Loaded " + translations + " Bedrock translations from " + BedrockLang.DIRECTORY);
            }
            EndlinkJavaContent content = EndlinkJavaContent.install(context.dataFolder());
            for (String note : content.notes()) {
                context.info("EndlinkJava content configuration: " + note);
            }
            if (!content.isEmpty()) {
                context.info("Loaded content mappings: " + content.summary());
            }
            // The pack EndlinkJava ships, which its clients cannot draw a second line of text
            // without. Built, written where an operator can see it, and served.
            serveShippedPack();
            loginKeyPair = JavaOnlineCrypto.generateRsaKeyPair();
            sessionVerifier = new JdkSessionVerifier();
            Path moduleDirectory = context.dataFolder().resolve("protocols");
            protocolRuntime = EndlinkJavaRuntime.load(moduleDirectory);
            for (RejectedProtocolModule rejected : protocolRuntime.loadReport().rejected()) {
                context.info("Rejected protocol module " + rejected.source().getFileName()
                        + ": " + rejected.reason());
            }
            context.info("Loaded standalone Java protocol 776 foundation; no Via-family runtime is present");
            enabled = true;
        } finally {
            if (!enabled) {
                closeOwnedState();
            }
        }
    }

    /**
     * Builds the pack EndlinkJava ships, writes it where an operator can see it, and serves it.
     *
     * <p>The pack carries the fonts that draw a second line of text, which no Java client can do
     * without, so it is not optional: every client is pushed it and - unless an operator says
     * otherwise - cannot play without it. That only works if something is serving it, so this side
     * serves it rather than asking every operator to host a file first.
     *
     * <p><b>It is a listening socket, and the only one besides the game listener.</b> Turned off by
     * setting {@code resource-pack-port=0}, in which case an operator who still wants the pack hosts
     * the file this writes and names it in {@code packs/pack.properties}.
     *
     * <p>Nothing here may stop the plugin enabling. A pack that cannot be built or served costs
     * players their second line of text, which is worth a loud line in the log and nothing more.
     */
    private void serveShippedPack() {
        java.util.List<String> notes = new java.util.ArrayList<>();
        EndlinkJavaContent.BuiltPack built;
        try {
            built = EndlinkJavaContent.writePack(
                    context.dataFolder(),
                    org.endstone.endlinkjava.protocol.latest.Java776Font.load(),
                    notes);
        } catch (Exception exception) {
            context.info("EndlinkJava could not build its resource pack, so nothing will be drawn on"
                    + " more than one line: " + exception);
            return;
        }
        for (String note : notes) {
            context.info("EndlinkJava resource pack: " + note);
        }
        if (built == null) {
            return;
        }
        java.util.List<EndlinkJavaContent.LoadedPack> operatorPacks =
                EndlinkJavaContent.readServedPacks(context.dataFolder(), notes);
        for (String note : notes) {
            context.info("EndlinkJava resource pack: " + note);
        }
        if (config.resourcePackPort() == 0) {
            context.info("Wrote packs/" + EndlinkJavaContent.SHIPPED_PACK_FILE + ", SHA-1 "
                    + built.sha1() + ". Serving it here is turned off (resource-pack-port=0), so"
                    + " host it yourself and name it in packs/pack.properties.");
            EndlinkJavaContent.publishShipped(
                    config.resourcePackAddress(0, ""), built.sha1(), config.resourcePackRequired());
            return;
        }
        EndlinkJavaContent.publishUnavailable(!operatorPacks.isEmpty());
        String shippedRoute = EndlinkJavaPackServer.routeFor(built.sha1());
        java.util.Map<String, byte[]> routes = new java.util.LinkedHashMap<>();
        routes.put(shippedRoute, built.bytes());
        for (EndlinkJavaContent.LoadedPack pack : operatorPacks) {
            routes.putIfAbsent(EndlinkJavaPackServer.routeFor(pack.sha1()), pack.bytes());
        }
        try {
            packServer = EndlinkJavaPackServer.start(
                    config.resourcePackBindAddress(),
                    config.resourcePackPort(),
                    routes,
                    context::info);
        } catch (Exception exception) {
            context.info("EndlinkJava could not serve its resource pack on port "
                    + config.resourcePackPort() + ", so nothing will be drawn on more than one"
                    + " line: " + exception);
            return;
        }
        String url = config.resourcePackAddress(packServer.port(), shippedRoute);
        if (url.isEmpty()) {
            context.info("EndlinkJava is serving its resource pack on port " + packServer.port()
                    + " but cannot work out an address a client could fetch it from, because"
                    + " nothing here names a concrete host. Set resource-pack-url to the address"
                    + " players can reach this proxy on.");
            return;
        }
        EndlinkJavaContent.publishShipped(url, built.sha1(), config.resourcePackRequired());
        context.info("Serving the EndlinkJava resource pack at " + url + " (SHA-1 " + built.sha1()
                + ")" + (config.resourcePackRequired()
                        ? "; players who refuse it cannot join"
                        : "; it is offered rather than required"));
        publishOperatorPacks(operatorPacks);
    }

    /**
     * Points clients at the operator's own packs, which are served from the same socket.
     *
     * <p>A server whose own content needs a Java resource pack - custom blocks, custom items, an
     * entity that is not one of Java's - would otherwise have to host that pack somewhere and write
     * its address down. Dropping the file in {@code packs/} is the whole of it instead.
     *
     * <p>They are pushed after the shipped pack and in name order, which is the order a client
     * applies them in, so a later file wins. They carry the same requirement as the shipped one: a
     * server that needs a pack to be seen correctly needs it as much as EndlinkJava needs its fonts.
     */
    private void publishOperatorPacks(java.util.List<EndlinkJavaContent.LoadedPack> packs) {
        java.util.List<EndlinkJavaContent.ServedPack> published = new java.util.ArrayList<>();
        for (EndlinkJavaContent.LoadedPack pack : packs) {
            String address = config.resourcePackAddress(
                    packServer.port(), EndlinkJavaPackServer.routeFor(pack.sha1()));
            if (address.isEmpty()) {
                continue;
            }
            published.add(new EndlinkJavaContent.ServedPack(
                    // Named after the hash, so a rebuilt pack is a different pack to the client
                    // rather than the same one it thinks it already has.
                    java.util.UUID.nameUUIDFromBytes(("endlinkjava:served:" + pack.sha1())
                            .getBytes(java.nio.charset.StandardCharsets.UTF_8)),
                    pack.fileName(),
                    address,
                    pack.sha1()));
            context.info("Serving " + pack.fileName() + " at " + address + " (SHA-1 "
                    + pack.sha1() + ", " + pack.bytes().length + " bytes)");
        }
        EndlinkJavaContent.publishServed(published);
        EndlinkJavaContent.publishUnavailable(published.size() < packs.size());
    }

    @Override
    public synchronized void onProxyReady(PluginRuntime runtime) throws Exception {
        java.util.Objects.requireNonNull(runtime, "runtime");
        if (context == null || protocolRuntime == null || config == null
                || loginKeyPair == null || sessionVerifier == null) {
            throw new IllegalStateException("EndlinkJava was not enabled");
        }
        if (listener != null || frontendAcceptor != null) {
            throw new IllegalStateException("EndlinkJava listener is already running");
        }

        FrontendAcceptor acceptor = runtime.frontends().register(new FrontendDescriptor(
                "java",
                CANONICAL_BEDROCK,
                config.namePrefix()
        ));
        JavaTcpListener newListener = null;
        boolean started = false;
        try {
            newListener = new JavaTcpListener(
                    config,
                    acceptor,
                    loginKeyPair,
                    sessionVerifier,
                    allowlist,
                    JavaServerIcon.load(context.dataFolder(), context::info),
                    new ProxyRoom(() -> runtime.players().size(), context.proxyConfig().maxPlayers()),
                    context::info
            );
            newListener.start();
            frontendAcceptor = acceptor;
            listener = newListener;
            context.info("Java listener bound to " + newListener.localAddress()
                    + " with online authentication required");
            started = true;
        } finally {
            if (!started) {
                if (listener == newListener) {
                    listener = null;
                }
                if (frontendAcceptor == acceptor) {
                    frontendAcceptor = null;
                }
                closeListener(newListener);
                closeAcceptor(acceptor);
            }
        }
    }

    @Override
    public synchronized void onDisable() {
        org.endstone.endlinkjava.transport.JavaPacketStream.captureTo(null);
        JavaTcpListener currentListener = listener;
        listener = null;
        closeListener(currentListener);
        FrontendAcceptor currentAcceptor = frontendAcceptor;
        frontendAcceptor = null;
        closeAcceptor(currentAcceptor);
        closeOwnedState();
    }

    private void closeOwnedState() {
        EndlinkJavaPackServer currentPackServer = packServer;
        packServer = null;
        if (currentPackServer != null) {
            try {
                currentPackServer.close();
            } catch (RuntimeException exception) {
                logCleanupFailure("resource pack server", exception);
            }
        }
        EndlinkJavaContent.uninstall();
        BedrockSkins.disable();
        JavaSkinPixels.disable();
        JdkSessionVerifier verifier = sessionVerifier;
        sessionVerifier = null;
        if (verifier != null) {
            try {
                verifier.close();
            } catch (RuntimeException exception) {
                logCleanupFailure("session verifier", exception);
            }
        }

        KeyPair keyPair = loginKeyPair;
        loginKeyPair = null;
        if (keyPair != null) {
            try {
                keyPair.getPrivate().destroy();
            } catch (DestroyFailedException unsupported) {
                keyPair = null;
            } catch (RuntimeException exception) {
                logCleanupFailure("login private key", exception);
            }
        }

        EndlinkJavaRuntime current = protocolRuntime;
        protocolRuntime = null;
        if (current != null) {
            try {
                current.close();
            } catch (RuntimeException exception) {
                logCleanupFailure("protocol runtime", exception);
            }
        }
        config = null;
        context = null;
    }

    private void closeListener(JavaTcpListener current) {
        if (current != null) {
            try {
                current.close();
            } catch (RuntimeException exception) {
                logCleanupFailure("Java listener", exception);
            }
        }
    }

    private void closeAcceptor(FrontendAcceptor current) {
        if (current != null) {
            try {
                current.close();
            } catch (RuntimeException exception) {
                logCleanupFailure("Endlink frontend acceptor", exception);
            }
        }
    }

    private void logCleanupFailure(String resource, Exception exception) {
        PluginContext current = context;
        if (current != null) {
            try {
                current.info("Failed to retire EndlinkJava " + resource + ": " + concise(exception));
            } catch (RuntimeException ignored) {
                // Cleanup must continue even if the host logger is already unavailable.
            }
        }
    }

    private static String concise(Exception exception) {
        String message = exception.getMessage();
        return message == null || message.isBlank() ? exception.getClass().getSimpleName() : message;
    }
}
