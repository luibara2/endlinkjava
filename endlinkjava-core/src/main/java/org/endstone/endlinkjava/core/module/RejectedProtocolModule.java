package org.endstone.endlinkjava.core.module;

import java.nio.file.Path;

/** A module jar that was contained and skipped without affecting already loaded adapters. */
public record RejectedProtocolModule(Path source, String reason) {
}
