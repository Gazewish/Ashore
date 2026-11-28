package com.example.ashore.backend.service;

import com.example.ashore.backend.entity.UserAccount;
import com.example.ashore.backend.repository.UserAccountRepository;
import jakarta.annotation.PostConstruct;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

@Service
public class UserAccountService {

    private static final DateTimeFormatter TS_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private final SecureRandom rng = new SecureRandom();
    private final UserAccountRepository repository;
    private final Map<String, Long> activeSessions = new ConcurrentHashMap<>();

    public UserAccountService(UserAccountRepository repository) {
        this.repository = repository;
    }

    @PostConstruct
    public void initDefaultAccounts() {
        if (repository.count() > 0) {
            return;
        }
        saveSeed("admin", "admin123", "研岸管理员", "研岸运营中心", "平台管理", 400, "ADMIN");
        saveSeed("kaoyan01", "123456", "林同学", "浙江大学", "计算机", 390, "USER");
        saveSeed("kaoyan02", "123456", "周同学", "南京大学", "软件工程", 385, "USER");
    }

    private void saveSeed(String username, String rawPwd, String nick, String school, String major, int score, String role) {
        UserAccount u = new UserAccount();
        u.setUsername(username);
        u.setPasswordHash(encodePassword(rawPwd));
        u.setNickname(nick);
        u.setTargetSchool(school);
        u.setTargetMajor(major);
        u.setTargetScore(score);
        u.setExamDate("2027-12-18");
        u.setRole(role);
        u.setStatus("ACTIVE");
        repository.save(u);
    }

    public UserAccount createAccount(String username, String rawPassword, String nickname,
                                     String school, String major, Integer score, String examDate, String role) {
        String cleanUser = trim(username);
        if (cleanUser.length() < 3 || cleanUser.length() > 32) {
            throw new IllegalArgumentException("账号长度需在 3~32 位之间");
        }
        if (rawPassword == null || rawPassword.length() < 6) {
            throw new IllegalArgumentException("密码至少需要 6 位");
        }
        if (repository.existsByUsername(cleanUser)) {
            throw new IllegalArgumentException("账号已存在：" + cleanUser);
        }
        UserAccount entity = new UserAccount();
        entity.setUsername(cleanUser);
        entity.setPasswordHash(encodePassword(rawPassword));
        entity.setNickname(blank(nickname) ? cleanUser : nickname.trim());
        entity.setTargetSchool(blank(school) ? "待填写" : school.trim());
        entity.setTargetMajor(blank(major) ? "待填写" : major.trim());
        entity.setTargetScore((score == null || score <= 0) ? 380 : score);
        entity.setExamDate(blank(examDate) ? "2027-12-18" : examDate.trim());
        entity.setRole("ADMIN".equalsIgnoreCase(role) ? "ADMIN" : "USER");
        entity.setStatus("ACTIVE");
        entity.setLastLoginAt(nowText());
        return repository.save(entity);
    }

    public Map<String, Object> authenticate(String username, String rawPassword) {
        UserAccount entity = repository.findByUsername(trim(username))
                .orElseThrow(() -> new IllegalArgumentException("账号不存在"));
        if (!"ACTIVE".equalsIgnoreCase(entity.getStatus())) {
            throw new IllegalStateException("该账号已被管理员禁用");
        }
        if (rawPassword == null || !matchesPassword(rawPassword, entity.getPasswordHash())) {
            throw new IllegalArgumentException("账号或密码不正确");
        }
        entity.setLastLoginAt(nowText());
        repository.save(entity);

        String token = createToken(entity.getId());
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("status", "ok");
        out.put("token", token);
        out.put("user", entity);
        return out;
    }

    public String createToken(Long userId) {
        byte[] buf = new byte[24];
        rng.nextBytes(buf);
        String token = HexFormat.of().formatHex(buf);
        activeSessions.put(token, userId);
        return token;
    }

    public Optional<UserAccount> resolveToken(String authHeader) {
        if (blank(authHeader)) return Optional.empty();
        String tk = authHeader.startsWith("Bearer ") ? authHeader.substring(7).trim() : authHeader.trim();
        Long uid = activeSessions.get(tk);
        if (uid == null) return Optional.empty();
        return repository.findById(uid).filter(u -> "ACTIVE".equalsIgnoreCase(u.getStatus()));
    }

    public void dropUserSessions(Long userId) {
        activeSessions.entrySet().removeIf(entry -> userId.equals(entry.getValue()));
    }

    public Map<String, Object> queryDirectory(String keyword, String statusFilter) {
        List<UserAccount> all = repository.findAllByOrderByIdDesc();
        String today = LocalDate.now().toString();
        long active = 0;
        long todayNew = 0;
        for (UserAccount u : all) {
            if ("ACTIVE".equalsIgnoreCase(u.getStatus())) active++;
            if (u.getCreatedAt() != null && u.getCreatedAt().startsWith(today)) todayNew++;
        }

        String kw = trim(keyword).toLowerCase();
        String st = trim(statusFilter).toUpperCase();
        List<UserAccount> matched = new ArrayList<>();
        for (UserAccount u : all) {
            if (!st.isEmpty() && !"ALL".equals(st) && !st.equalsIgnoreCase(u.getStatus())) {
                continue;
            }
            if (!kw.isEmpty()) {
                String text = (trim(u.getUsername()) + " " + trim(u.getNickname()) + " "
                        + trim(u.getTargetSchool()) + " " + trim(u.getTargetMajor())).toLowerCase();
                if (!text.contains(kw)) continue;
            }
            matched.add(u);
        }

        Map<String, Object> stats = new LinkedHashMap<>();
        stats.put("total", all.size());
        stats.put("active", active);
        stats.put("disabled", all.size() - active);
        stats.put("today_new", todayNew);

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("stats", stats);
        out.put("users", matched);
        return out;
    }

    public UserAccount editProfile(Long id, Map<String, Object> patch) {
        UserAccount u = repository.findById(id).orElseThrow(() -> new IllegalArgumentException("用户不存在"));
        if (patch.containsKey("nickname")) u.setNickname(valOr(patch.get("nickname"), u.getNickname()));
        if (patch.containsKey("targetSchool")) u.setTargetSchool(valOr(patch.get("targetSchool"), u.getTargetSchool()));
        if (patch.containsKey("targetMajor")) u.setTargetMajor(valOr(patch.get("targetMajor"), u.getTargetMajor()));
        if (patch.containsKey("examDate")) u.setExamDate(valOr(patch.get("examDate"), u.getExamDate()));
        if (patch.containsKey("targetScore") && patch.get("targetScore") != null) {
            try {
                u.setTargetScore(Integer.parseInt(patch.get("targetScore").toString().trim()));
            } catch (NumberFormatException ignored) {}
        }
        if (patch.containsKey("role") && !"admin".equalsIgnoreCase(u.getUsername())) {
            u.setRole("ADMIN".equalsIgnoreCase(String.valueOf(patch.get("role"))) ? "ADMIN" : "USER");
        }
        return repository.save(u);
    }

    public UserAccount changeStatus(Long id, String status) {
        UserAccount u = repository.findById(id).orElseThrow(() -> new IllegalArgumentException("用户不存在"));
        if ("admin".equalsIgnoreCase(u.getUsername()) && "DISABLED".equalsIgnoreCase(status)) {
            throw new IllegalArgumentException("内置管理员账号不可禁用");
        }
        String next = "DISABLED".equalsIgnoreCase(status) ? "DISABLED" : "ACTIVE";
        u.setStatus(next);
        if ("DISABLED".equals(next)) dropUserSessions(id);
        return repository.save(u);
    }

    public void changePassword(Long id, String newPwd) {
        if (newPwd == null || newPwd.length() < 6) {
            throw new IllegalArgumentException("新密码不能少于 6 位");
        }
        UserAccount u = repository.findById(id).orElseThrow(() -> new IllegalArgumentException("用户不存在"));
        u.setPasswordHash(encodePassword(newPwd));
        repository.save(u);
        dropUserSessions(id);
    }

    /** 当前登录用户凭旧密码自助修改密码（管理员与普通考研用户通用） */
    public void changeOwnPassword(Long id, String oldPwd, String newPwd) {
        if (oldPwd == null || oldPwd.isEmpty()) {
            throw new IllegalArgumentException("请输入当前原密码");
        }
        if (newPwd == null || newPwd.length() < 6) {
            throw new IllegalArgumentException("新密码不能少于 6 位");
        }
        if (oldPwd.equals(newPwd)) {
            throw new IllegalArgumentException("新密码不能与原密码相同");
        }
        UserAccount u = repository.findById(id).orElseThrow(() -> new IllegalArgumentException("用户不存在"));
        if (!matchesPassword(oldPwd, u.getPasswordHash())) {
            throw new IllegalArgumentException("当前原密码不正确");
        }
        u.setPasswordHash(encodePassword(newPwd));
        repository.save(u);
        dropUserSessions(id);
    }

    public void removeAccount(Long id) {
        UserAccount u = repository.findById(id).orElseThrow(() -> new IllegalArgumentException("用户不存在"));
        if ("admin".equalsIgnoreCase(u.getUsername())) {
            throw new IllegalArgumentException("内置管理员账号不可删除");
        }
        dropUserSessions(id);
        repository.deleteById(id);
    }

    private String encodePassword(String raw) {
        byte[] salt = new byte[16];
        rng.nextBytes(salt);
        String saltHex = HexFormat.of().formatHex(salt);
        return saltHex + ":" + digestHex(saltHex + "|" + raw);
    }

    private boolean matchesPassword(String raw, String stored) {
        if (stored == null || !stored.contains(":")) return false;
        String[] pair = stored.split(":", 2);
        return MessageDigest.isEqual(
                digestHex(pair[0] + "|" + raw).getBytes(StandardCharsets.UTF_8),
                pair[1].getBytes(StandardCharsets.UTF_8)
        );
    }

    private String digestHex(String data) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(md.digest(data.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private String nowText() { return LocalDateTime.now().format(TS_FMT); }
    private String trim(String s) { return s == null ? "" : s.trim(); }
    private boolean blank(String s) { return s == null || s.trim().isEmpty(); }
    private String valOr(Object v, String fallback) {
        if (v == null) return fallback;
        String t = v.toString().trim();
        return t.isEmpty() ? fallback : t;
    }
}
