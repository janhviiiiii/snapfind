package com.snapfind.web;

import jakarta.servlet.http.HttpServletRequest;
import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.Set;

public final class ThisComputer {
    private ThisComputer() {}

    /** Also checks the address used and for proxies, so a tunnel or a hostile website can't pose as this computer. */
    public static boolean sent(HttpServletRequest req) {
        try {
            return InetAddress.getByName(req.getRemoteAddr()).isLoopbackAddress()
                    && Set.of("localhost", "127.0.0.1", "[::1]").contains(req.getServerName())
                    && req.getHeader("X-Forwarded-For") == null && req.getHeader("Forwarded") == null;
        } catch (UnknownHostException e) {
            return false;
        }
    }
}
