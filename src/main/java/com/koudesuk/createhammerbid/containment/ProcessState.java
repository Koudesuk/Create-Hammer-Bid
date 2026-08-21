package com.koudesuk.createhammerbid.containment;

/**
 * Lifecycle of the Containment Chamber Core. SUCCESS and FAILED are short-lived FX states
 * (a few dozen ticks) that decay back to IDLE on their own.
 */
public enum ProcessState {
    IDLE, PROCESSING, SUCCESS, FAILED;

    public static ProcessState byName(String name) {
        for (ProcessState state : values())
            if (state.name().equals(name))
                return state;
        return IDLE;
    }
}
