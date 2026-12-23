package dev.aperture.api;

/** Executes source in the language used by Aperture applications. */
public interface LanguageBackend {
    void run(String source, String identity);
    void close();
}
