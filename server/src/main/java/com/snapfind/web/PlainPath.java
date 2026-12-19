package com.snapfind.web;

import jakarta.servlet.http.HttpServletRequest;

/**
 * Security checks compare the address as it was typed, but controllers see it decoded, so "/%61pi/search" would slip past
 * a check for "/api/". SnapFind never needs an address like that, so every check refuses them first.
 */
public final class PlainPath {
    private PlainPath() {}

    public static boolean is(HttpServletRequest req) {
        String path = req.getRequestURI();
        return path.startsWith("/") && !path.contains("//") && !path.contains("/.") && path.chars().noneMatch(c -> c == '%' || c == ';' || c == '\\' || c <= ' ' || c > '~');
    }
}
