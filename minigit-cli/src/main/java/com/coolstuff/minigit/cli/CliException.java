package com.coolstuff.minigit.cli;

/** A user-facing CLI failure (bad usage or a refused operation); its message is printed as-is. */
public class CliException extends RuntimeException {

    private final boolean usage;

    public CliException(String message, boolean usage) {
        super(message);
        this.usage = usage;
    }

    /** Whether the usage text should be printed after the message. */
    public boolean isUsage() {
        return usage;
    }
}
