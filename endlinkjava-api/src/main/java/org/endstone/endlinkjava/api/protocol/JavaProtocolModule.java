package org.endstone.endlinkjava.api.protocol;

import java.util.Collection;

/**
 * Entry point implemented by an optional EndlinkJava protocol jar.
 *
 * <p>The implementation class is named in the jar manifest. It must have a public no-argument
 * constructor. Optional modules are loaded in isolated classloaders whose parent owns this API;
 * consequently a module must compile this API as {@code compileOnly} and must not bundle a second
 * copy of it.</p>
 */
public interface JavaProtocolModule {

    /** Stable, lowercase module identifier. Must match the jar manifest. */
    String id();

    /** Module implementation version. Must match the jar manifest. */
    String version();

    /** Exact protocol adapters supplied by this module. */
    Collection<? extends JavaProtocolAdapter> adapters();
}
