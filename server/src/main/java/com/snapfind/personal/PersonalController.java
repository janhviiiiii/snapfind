package com.snapfind.personal;

import com.snapfind.config.AppSettings;
import com.snapfind.library.Library;
import com.snapfind.web.ThisComputer;
import jakarta.servlet.http.HttpServletRequest;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.context.annotation.Profile;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

/** Getting in without an account: freely on this computer, or with the PIN from another device. */
@RestController
@RequestMapping("/api")
@Profile("!accounts")
class PersonalController {
    private final AppSettings settings;
    private final PersonalAccess access;
    private final Library library;

    PersonalController(AppSettings settings, PersonalAccess access, Library library) {
        this.settings = settings;
        this.access = access;
        this.library = library;
    }

    @GetMapping("/status")
    Map<String, Object> status(HttpServletRequest req) {
        boolean in = access.allowed(req);
        Map<String, Object> out = new LinkedHashMap<>(Map.of("app", "snapfind", "mode", "personal", "demo", settings.demo(), "allowed", in,
                "pinSet", settings.hasPin(), "thisComputer", !settings.demo() && ThisComputer.sent(req)));
        if (in) {
            out.put("total", library.count());
            out.put("waiting", library.waiting());
        }
        return out;
    }

    @PostMapping("/login")
    ResponseEntity<?> login(@RequestBody Map<String, String> body) {
        String token = access.login(body.get("pin"));
        return token != null ? ResponseEntity.ok(Map.of("token", token))
                : ResponseEntity.status(401).body(Map.of("message", "That PIN isn't right"));
    }
}
