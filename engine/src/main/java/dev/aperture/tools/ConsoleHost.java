package dev.aperture.tools;

import dev.aperture.api.Host;
import dev.aperture.api.LanguageBackend;
import dev.aperture.runtime.ApertureRuntime;

/** Smoke test for the platform lifecycle boundary. The A Mini VM runs in the app module. */
public final class ConsoleHost {
    public static void main(String[] args) {
        final StringBuilder calls = new StringBuilder();
        Host host = new Host() {
            public void print(String line) { calls.append(line); }
        };
        LanguageBackend backend = new LanguageBackend() {
            public void run(String source, String identity) {
                calls.append(identity).append(":").append(source);
            }
            public void close() { calls.append(":closed"); }
        };
        ApertureRuntime runtime = new ApertureRuntime(host, backend);
        runtime.run("say 42", "test.mini");
        runtime.close();
        if (!"test.mini:say 42:closed".equals(calls.toString())) {
            throw new AssertionError(calls.toString());
        }
        System.out.println("Aperture runtime lifecycle OK");
    }
}
