package com.onward.delivery.shared;

import java.io.PrintWriter;
import java.io.StringWriter;

/** Turns an exception into one log-friendly string, stack trace included. */
public final class Errors {

    private Errors() {
    }

    public static String describe(Throwable error) {
        StringWriter out = new StringWriter();
        error.printStackTrace(new PrintWriter(out));
        return out.toString();
    }
}
