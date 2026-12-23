package dev.aperture.ui;

import dev.aperture.api.Host;

/** Keeps the latest runtime error for the host's status screen. */
public final class AndroidHost implements Host {
    private volatile String message;

    public void print(String line) {
        message = line;
    }

    public String message() {
        return message;
    }
}
