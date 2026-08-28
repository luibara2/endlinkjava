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
    private PluginContext context;
    private EndlinkJavaConfig config;
    private EndlinkJavaRuntime protocolRuntime;
    private KeyPair loginKeyPair;
    private JdkSessionVerifier sessionVerifier;
    private FrontendAcceptor frontendAcceptor;
    private JavaTcpListener listener;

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
                CanonicalProtocol.V1_26_40,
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
        JavaTcpListener currentListener = listener;
        listener = null;
        closeListener(currentListener);
        FrontendAcceptor currentAcceptor = frontendAcceptor;
        frontendAcceptor = null;
        closeAcceptor(currentAcceptor);
        closeOwnedState();
    }

    private void closeOwnedState() {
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
            } catch (DestroyFailedException | RuntimeException exception) {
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
