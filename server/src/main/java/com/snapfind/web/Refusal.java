package com.snapfind.web;

import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;

/** Turns a request away before it reaches any controller. */
public final class Refusal {
    private Refusal() {}

    /** @param message fixed text only, never anything a visitor typed */
    public static void send(HttpServletResponse res, int status, String message) throws IOException {
        res.setStatus(status);
        res.setContentType("application/json;charset=UTF-8");
        res.getWriter().write("{\"message\":\"" + message + "\"}");
    }
}
