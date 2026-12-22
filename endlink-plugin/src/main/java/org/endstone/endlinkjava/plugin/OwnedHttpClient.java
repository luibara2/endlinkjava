/*
 * Copyright (c) 2026 EndlinkJava contributors
 * SPDX-License-Identifier: Apache-2.0
 */
package org.endstone.endlinkjava.plugin;

import java.net.http.HttpClient;
import java.util.function.Supplier;

final class OwnedHttpClient {
    private final Supplier<HttpClient> factory;
    private HttpClient client;

    OwnedHttpClient(Supplier<HttpClient> factory) {
        this.factory = factory;
    }

    synchronized HttpClient get() {
        if (client == null) {
            client = factory.get();
        }
        return client;
    }

    synchronized boolean isOpen() {
        return client != null;
    }

    synchronized void close() {
        HttpClient closing = client;
        client = null;
        if (closing == null) {
            return;
        }
        try {
            HttpClient.class.getMethod("shutdownNow").invoke(closing);
        } catch (ReflectiveOperationException | RuntimeException unsupported) {
            return;
        }
    }
}
