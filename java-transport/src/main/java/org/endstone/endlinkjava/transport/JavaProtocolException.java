package org.endstone.endlinkjava.transport;

import java.io.IOException;

/** A bounded Java wire decoder rejected malformed or state-invalid peer input. */
public final class JavaProtocolException extends IOException {
    private static final long serialVersionUID = 1L;

    public JavaProtocolException(String message) {
        super(message);
    }

    public JavaProtocolException(String message, Throwable cause) {
        super(message, cause);
    }
}
