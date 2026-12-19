package com.snapfind.personal;

import com.snapfind.config.AppSettings;
import com.snapfind.read.QrCodes;
import com.snapfind.web.ThisComputer;
import jakarta.servlet.http.HttpServletRequest;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.Inet4Address;
import java.net.NetworkInterface;
import java.util.*;
import javax.imageio.ImageIO;
import org.springframework.context.annotation.Profile;
import org.springframework.web.bind.annotation.*;

/** Helps a phone on the same Wi-Fi find this computer. */
@RestController
@RequestMapping("/api/phone")
@Profile("!accounts")
class PhoneController {
    private final AppSettings settings;

    PhoneController(AppSettings settings) {
        this.settings = settings;
    }

    @GetMapping
    Map<String, Object> phone(HttpServletRequest req) throws IOException {
        return Map.of("on", settings.hasPin(), "urls", urls(req));
    }

    /** One of those addresses as a QR code, for the phone's camera. */
    @GetMapping(value = "/qr", produces = "image/png")
    byte[] code(HttpServletRequest req, @RequestParam String url) throws IOException {
        if (!urls(req).contains(url)) throw new NoSuchElementException();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(QrCodes.draw(url, 480), "png", out);
        return out.toByteArray();
    }

    private List<String> urls(HttpServletRequest req) throws IOException {
        List<String> urls = new ArrayList<>();
        if (settings.hasPin() && ThisComputer.sent(req))
            for (NetworkInterface n : Collections.list(NetworkInterface.getNetworkInterfaces()))
                if (n.isUp() && !n.isLoopback() && !n.isVirtual())
                    for (var a : Collections.list(n.getInetAddresses()))
                        if (a instanceof Inet4Address && a.isSiteLocalAddress()) urls.add("http://" + a.getHostAddress() + ":" + req.getLocalPort());
        // Home routers nearly always use 192.168. The others are often made by virtual machines.
        urls.sort(Comparator.comparing(u -> !u.startsWith("http://192.168.")));
        return urls;
    }
}
