package com.snapfind.config;

import java.util.Set;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

/** A typo in the mode must never leave SnapFind running with the wrong rules, so it refuses to start instead. */
@Component
class ModeCheck {
    ModeCheck(Environment env, AppSettings settings) {
        Set<String> modes = Set.of(env.getActiveProfiles());
        if (modes.contains("personal") == modes.contains("accounts"))
            throw new IllegalStateException("SNAPFIND_MODE has to be either personal or accounts");
        if (modes.contains("accounts") && settings.demo())
            throw new IllegalStateException("The demo has no accounts. Use SNAPFIND_MODE=personal with SNAPFIND_DEMO=true, or turn the demo off.");
    }
}
