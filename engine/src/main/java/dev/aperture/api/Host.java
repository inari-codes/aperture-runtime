package dev.aperture.api;

/** Receives runtime messages from Aperture. Implementations may be called off the UI thread. */
public interface Host {
    void print(String line);
}
