package org.endstone.endlinkjava.transport;

/**
 * Tracks inbound and outbound packet phases separately across asymmetric protocol transitions.
 */
public final class JavaProtocolState {
    private JavaConnectionPhase inbound = JavaConnectionPhase.HANDSHAKE;
    private JavaConnectionPhase outbound = JavaConnectionPhase.HANDSHAKE;

    public synchronized JavaConnectionPhase inbound() {
        return inbound;
    }

    public synchronized JavaConnectionPhase outbound() {
        return outbound;
    }

    public synchronized void selectStatus() throws JavaProtocolException {
        requireBoth(JavaConnectionPhase.HANDSHAKE, "select status");
        inbound = JavaConnectionPhase.STATUS;
        outbound = JavaConnectionPhase.STATUS;
    }

    public synchronized void selectLogin() throws JavaProtocolException {
        requireBoth(JavaConnectionPhase.HANDSHAKE, "select login");
        inbound = JavaConnectionPhase.LOGIN;
        outbound = JavaConnectionPhase.LOGIN;
    }

    /** Called immediately after writing Login Success with the old outbound registry. */
    public synchronized void sentLoginSuccess() throws JavaProtocolException {
        requireOutbound(JavaConnectionPhase.LOGIN, "send login success");
        if (inbound != JavaConnectionPhase.LOGIN) {
            throw invalid("send login success");
        }
        outbound = JavaConnectionPhase.CONFIGURATION;
    }

    /** Called after decoding the client's Login Acknowledged with the old inbound registry. */
    public synchronized void receivedLoginAcknowledged() throws JavaProtocolException {
        requireInbound(JavaConnectionPhase.LOGIN, "receive login acknowledgment");
        if (outbound != JavaConnectionPhase.CONFIGURATION) {
            throw invalid("receive login acknowledgment before login success");
        }
        inbound = JavaConnectionPhase.CONFIGURATION;
    }

    /** Called immediately after writing Finish Configuration with the old outbound registry. */
    public synchronized void sentFinishConfiguration() throws JavaProtocolException {
        requireOutbound(JavaConnectionPhase.CONFIGURATION, "send finish configuration");
        if (inbound != JavaConnectionPhase.CONFIGURATION) {
            throw invalid("send finish configuration before login acknowledgment");
        }
        outbound = JavaConnectionPhase.PLAY;
    }

    /** Called after decoding the client's Finish Configuration with the old inbound registry. */
    public synchronized void receivedFinishConfiguration() throws JavaProtocolException {
        requireInbound(JavaConnectionPhase.CONFIGURATION, "receive finish configuration");
        if (outbound != JavaConnectionPhase.PLAY) {
            throw invalid("receive finish configuration before server completion");
        }
        inbound = JavaConnectionPhase.PLAY;
    }

    /** Called immediately after writing Start Configuration with the old outbound registry. */
    public synchronized void sentStartConfiguration() throws JavaProtocolException {
        requireBoth(JavaConnectionPhase.PLAY, "send start configuration");
        outbound = JavaConnectionPhase.CONFIGURATION;
    }

    /** Called after decoding Configuration Acknowledged with the old inbound play registry. */
    public synchronized void receivedConfigurationAcknowledged() throws JavaProtocolException {
        requireInbound(JavaConnectionPhase.PLAY, "receive configuration acknowledgment");
        if (outbound != JavaConnectionPhase.CONFIGURATION) {
            throw invalid("receive unsolicited configuration acknowledgment");
        }
        inbound = JavaConnectionPhase.CONFIGURATION;
    }

    public synchronized boolean close() {
        boolean changed = inbound != JavaConnectionPhase.CLOSED || outbound != JavaConnectionPhase.CLOSED;
        inbound = JavaConnectionPhase.CLOSED;
        outbound = JavaConnectionPhase.CLOSED;
        return changed;
    }

    private void requireBoth(JavaConnectionPhase expected, String operation) throws JavaProtocolException {
        if (inbound != expected || outbound != expected) {
            throw invalid(operation);
        }
    }

    private void requireInbound(JavaConnectionPhase expected, String operation) throws JavaProtocolException {
        if (inbound != expected) {
            throw invalid(operation);
        }
    }

    private void requireOutbound(JavaConnectionPhase expected, String operation) throws JavaProtocolException {
        if (outbound != expected) {
            throw invalid(operation);
        }
    }

    private JavaProtocolException invalid(String operation) {
        return new JavaProtocolException(
                "Cannot " + operation + " with inbound=" + inbound + " and outbound=" + outbound
        );
    }
}
