package com.snapfind.personal;

import com.snapfind.config.AppSettings;
import com.snapfind.web.ThisComputer;
import jakarta.servlet.http.HttpServletRequest;
import java.io.IOException;
import java.util.List;
import java.util.Map;
import org.springframework.context.annotation.Profile;
import org.springframework.web.bind.annotation.*;

/** Watched folders. Only this computer can change them, since they give access to the disk. */
@RestController
@RequestMapping("/api/folders")
@Profile("!accounts")
class FolderController {
    private final FolderWatcher folders;
    private final AppSettings settings;

    FolderController(FolderWatcher folders, AppSettings settings) {
        this.folders = folders;
        this.settings = settings;
    }

    @GetMapping
    List<String> list(HttpServletRequest req) {
        return ThisComputer.sent(req) && !settings.demo() ? folders.list() : List.of();
    }

    @PostMapping
    List<String> add(HttpServletRequest req, @RequestBody Map<String, String> body) throws IOException {
        requireThisComputer(req);
        folders.add(body.getOrDefault("path", ""));
        return folders.list();
    }

    @DeleteMapping
    List<String> remove(HttpServletRequest req, @RequestParam String path) {
        requireThisComputer(req);
        folders.remove(path);
        return folders.list();
    }

    private static void requireThisComputer(HttpServletRequest req) {
        if (!ThisComputer.sent(req)) throw new IllegalArgumentException("Folders can only be changed on the computer running SnapFind");
    }
}
