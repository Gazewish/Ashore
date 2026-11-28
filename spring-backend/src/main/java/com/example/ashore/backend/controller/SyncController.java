package com.example.ashore.backend.controller;

import com.example.ashore.backend.entity.UserAccount;
import com.example.ashore.backend.service.UserAccountService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Map;
import java.util.Optional;

/**
 * 学习数据云端同步控制器：
 * - /api/sync/my-snapshot：按当前登录用户 Token 隔离读写，实现 Android 端 -> Web 端实时看板联动。
 * - /api/sync/snapshot   ：保留旧版单文件兼容接口。
 */
@RestController
@RequestMapping("/api/sync")
@CrossOrigin(origins = "*")
public class SyncController {

    private static final DateTimeFormatter FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private final Path snapshotsDir;
    private final Path legacySnapshotFile;
    private final UserAccountService userService;

    public SyncController(@Value("${ashore.data-dir:./data}") String dataDir,
                          UserAccountService userService) {
        this.snapshotsDir = Path.of(dataDir, "snapshots");
        this.legacySnapshotFile = Path.of(dataDir, "snapshot.json");
        this.userService = userService;
    }

    @PostMapping(value = "/my-snapshot", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<?> uploadMySnapshot(
            @RequestHeader(value = "Authorization", required = false) String auth,
            @RequestBody String rawJson) {
        Optional<UserAccount> userOpt = userService.resolveToken(auth);
        if (userOpt.isEmpty()) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(Map.of("error", "未登录或会话已失效"));
        }
        try {
            Files.createDirectories(snapshotsDir);
            Path file = snapshotsDir.resolve("user_" + userOpt.get().getId() + ".json");
            Files.writeString(file, rawJson, StandardCharsets.UTF_8);
            return ResponseEntity.ok(Map.of(
                    "status", "ok",
                    "user_id", userOpt.get().getId(),
                    "saved_at", LocalDateTime.now().format(FMT),
                    "bytes", rawJson.getBytes(StandardCharsets.UTF_8).length
            ));
        } catch (Exception e) {
            return ResponseEntity.internalServerError().body(Map.of("error", e.getMessage()));
        }
    }

    @GetMapping(value = "/my-snapshot", produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<?> downloadMySnapshot(
            @RequestHeader(value = "Authorization", required = false) String auth) {
        Optional<UserAccount> userOpt = userService.resolveToken(auth);
        if (userOpt.isEmpty()) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(Map.of("error", "未登录或会话已失效"));
        }
        try {
            Path file = snapshotsDir.resolve("user_" + userOpt.get().getId() + ".json");
            if (!Files.exists(file)) {
                return ResponseEntity.ok(Map.of("synced", false));
            }
            String content = Files.readString(file, StandardCharsets.UTF_8);
            return ResponseEntity.ok(content);
        } catch (Exception e) {
            return ResponseEntity.internalServerError().body(Map.of("error", e.getMessage()));
        }
    }

    @PostMapping(value = "/snapshot", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<?> uploadSnapshot(@RequestBody String rawJson) {
        try {
            Files.createDirectories(legacySnapshotFile.getParent());
            Files.writeString(legacySnapshotFile, rawJson, StandardCharsets.UTF_8);
            return ResponseEntity.ok(Map.of(
                    "status", "ok",
                    "saved_at", LocalDateTime.now().format(FMT),
                    "bytes", rawJson.getBytes(StandardCharsets.UTF_8).length
            ));
        } catch (Exception e) {
            return ResponseEntity.internalServerError().body(Map.of("error", e.getMessage()));
        }
    }

    @GetMapping(value = "/snapshot", produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<?> downloadSnapshot() {
        try {
            if (!Files.exists(legacySnapshotFile)) {
                return ResponseEntity.notFound().build();
            }
            String content = Files.readString(legacySnapshotFile, StandardCharsets.UTF_8);
            return ResponseEntity.ok(content);
        } catch (Exception e) {
            return ResponseEntity.internalServerError().body(Map.of("error", e.getMessage()));
        }
    }
}
