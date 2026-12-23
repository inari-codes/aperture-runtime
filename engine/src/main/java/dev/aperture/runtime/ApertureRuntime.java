package dev.aperture.runtime;

import dev.aperture.api.Host;
import dev.aperture.api.LanguageBackend;

/** Owns the lifecycle and error boundary for one language backend. */
public final class ApertureRuntime {
    private final Host host;
    private final LanguageBackend backend;

    public ApertureRuntime(Host host, LanguageBackend backend) {
        this.host = host;
        this.backend = backend;
    }

    public void run(String source, String identity) {
        try {
            backend.run(source, identity);
        } catch (RuntimeException e) {
            host.print("Error: " + (e.getMessage() == null ? e.toString() : e.getMessage()));
        } catch (StackOverflowError e) {
            host.print("Error: recursion too deep");
        }
    }

    public void close() {
        backend.close();
    }
}
