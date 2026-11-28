package com.example.ashore.backend.controller;

import com.example.ashore.backend.entity.UserAccount;
import com.example.ashore.backend.service.UserAccountService;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.servlet.function.RouterFunction;
import org.springframework.web.servlet.function.RouterFunctions;
import org.springframework.web.servlet.function.ServerRequest;
import org.springframework.web.servlet.function.ServerResponse;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;

@Configuration
public class AshoreAdminRoutes {

    private static final ParameterizedTypeReference<Map<String, Object>> MAP_TYPE =
            new ParameterizedTypeReference<>() {};

    @Bean
    public RouterFunction<ServerResponse> memberAndAdminRoutes(UserAccountService svc) {
        return RouterFunctions.route()
                .GET("/admin", req -> ServerResponse.ok()
                        .contentType(MediaType.TEXT_HTML)
                        .body(new ClassPathResource("static/index.html")))
                .POST("/api/auth/register", req -> handleRegister(req, svc))
                .POST("/api/auth/login", req -> handleLogin(req, svc))
                .GET("/api/auth/me", req -> handleMe(req, svc))
                .POST("/api/auth/change-password", req -> handleOwnChangePwd(req, svc))
                .PUT("/api/auth/profile", req -> handleOwnProfile(req, svc))
                .GET("/api/admin/users", req -> withAdmin(req, svc, admin -> {
                    String kw = req.param("keyword").orElse("");
                    String st = req.param("status").orElse("ALL");
                    return ServerResponse.ok().body(svc.queryDirectory(kw, st));
                }))
                .POST("/api/admin/users", req -> withAdmin(req, svc, admin -> handleAdminCreate(req, svc)))
                .PUT("/api/admin/users/{id}", req -> withAdmin(req, svc, admin -> handleAdminEdit(req, svc)))
                .PATCH("/api/admin/users/{id}/status", req -> withAdmin(req, svc, admin -> handleStatus(req, svc)))
                .POST("/api/admin/users/{id}/reset-password", req -> withAdmin(req, svc, admin -> handleResetPwd(req, svc)))
                .DELETE("/api/admin/users/{id}", req -> withAdmin(req, svc, admin -> handleDelete(req, svc)))
                .build();
    }

    private ServerResponse withAdmin(ServerRequest req, UserAccountService svc,
                                     Function<UserAccount, ServerResponse> handler) {
        String header = req.headers().firstHeader("Authorization");
        Optional<UserAccount> userOpt = svc.resolveToken(header);
        if (userOpt.isEmpty()) {
            return ServerResponse.status(HttpStatus.UNAUTHORIZED)
                    .body(Map.of("error", "请先登录管理员账号"));
        }
        UserAccount u = userOpt.get();
        if (!"ADMIN".equalsIgnoreCase(u.getRole())) {
            return ServerResponse.status(HttpStatus.FORBIDDEN)
                    .body(Map.of("error", "当前账号无管理员权限"));
        }
        return handler.apply(u);
    }

    private ServerResponse handleRegister(ServerRequest req, UserAccountService svc) {
        try {
            Map<String, Object> body = req.body(MAP_TYPE);
            UserAccount acc = svc.createAccount(
                    str(body.get("username")), str(body.get("password")),
                    str(body.get("nickname")), str(body.get("targetSchool")),
                    str(body.get("targetMajor")), toInt(body.get("targetScore")),
                    str(body.get("examDate")), "USER");
            Map<String, Object> out = new LinkedHashMap<>();
            out.put("status", "ok");
            out.put("token", svc.createToken(acc.getId()));
            out.put("user", acc);
            return ServerResponse.ok().body(out);
        } catch (Exception e) {
            return ServerResponse.badRequest().body(Map.of("error", msg(e)));
        }
    }

    private ServerResponse handleLogin(ServerRequest req, UserAccountService svc) {
        try {
            Map<String, Object> body = req.body(MAP_TYPE);
            return ServerResponse.ok().body(svc.authenticate(
                    str(body.get("username")), str(body.get("password"))));
        } catch (IllegalStateException e) {
            return ServerResponse.status(HttpStatus.FORBIDDEN).body(Map.of("error", msg(e)));
        } catch (Exception e) {
            return ServerResponse.status(HttpStatus.UNAUTHORIZED).body(Map.of("error", msg(e)));
        }
    }

    private ServerResponse handleMe(ServerRequest req, UserAccountService svc) {
        String header = req.headers().firstHeader("Authorization");
        return svc.resolveToken(header)
                .map(u -> ServerResponse.ok().body(Map.of("status", "ok", "user", u)))
                .orElseGet(() -> ServerResponse.status(HttpStatus.UNAUTHORIZED)
                        .body(Map.of("error", "未登录或会话已失效")));
    }

    private ServerResponse handleOwnChangePwd(ServerRequest req, UserAccountService svc) {
        String header = req.headers().firstHeader("Authorization");
        Optional<UserAccount> userOpt = svc.resolveToken(header);
        if (userOpt.isEmpty()) {
            return ServerResponse.status(HttpStatus.UNAUTHORIZED)
                    .body(Map.of("error", "登录会话已失效，请重新登录"));
        }
        try {
            Map<String, Object> body = req.body(MAP_TYPE);
            svc.changeOwnPassword(userOpt.get().getId(),
                    str(body.get("oldPassword")), str(body.get("newPassword")));
            return ServerResponse.ok().body(Map.of("status", "ok", "message", "密码修改成功，请重新登录"));
        } catch (Exception e) {
            return ServerResponse.badRequest().body(Map.of("error", msg(e)));
        }
    }

    private ServerResponse handleOwnProfile(ServerRequest req, UserAccountService svc) {
        String header = req.headers().firstHeader("Authorization");
        Optional<UserAccount> userOpt = svc.resolveToken(header);
        if (userOpt.isEmpty()) {
            return ServerResponse.status(HttpStatus.UNAUTHORIZED)
                    .body(Map.of("error", "登录会话已失效"));
        }
        try {
            Map<String, Object> body = new LinkedHashMap<>(req.body(MAP_TYPE));
            body.remove("role"); // 普通用户自助更新不允许提权
            UserAccount updated = svc.editProfile(userOpt.get().getId(), body);
            return ServerResponse.ok().body(Map.of("status", "ok", "user", updated));
        } catch (Exception e) {
            return ServerResponse.badRequest().body(Map.of("error", msg(e)));
        }
    }

    private ServerResponse handleAdminCreate(ServerRequest req, UserAccountService svc) {
        try {
            Map<String, Object> body = req.body(MAP_TYPE);
            UserAccount acc = svc.createAccount(
                    str(body.get("username")), str(body.get("password")),
                    str(body.get("nickname")), str(body.get("targetSchool")),
                    str(body.get("targetMajor")), toInt(body.get("targetScore")),
                    str(body.get("examDate")), str(body.get("role")));
            return ServerResponse.ok().body(Map.of("status", "ok", "user", acc));
        } catch (Exception e) {
            return ServerResponse.badRequest().body(Map.of("error", msg(e)));
        }
    }

    private ServerResponse handleAdminEdit(ServerRequest req, UserAccountService svc) {
        try {
            Long id = Long.parseLong(req.pathVariable("id"));
            UserAccount updated = svc.editProfile(id, req.body(MAP_TYPE));
            return ServerResponse.ok().body(Map.of("status", "ok", "user", updated));
        } catch (Exception e) {
            return ServerResponse.badRequest().body(Map.of("error", msg(e)));
        }
    }

    private ServerResponse handleStatus(ServerRequest req, UserAccountService svc) {
        try {
            Long id = Long.parseLong(req.pathVariable("id"));
            Map<String, Object> body = req.body(MAP_TYPE);
            UserAccount updated = svc.changeStatus(id, str(body.get("status")));
            return ServerResponse.ok().body(Map.of("status", "ok", "user", updated));
        } catch (Exception e) {
            return ServerResponse.badRequest().body(Map.of("error", msg(e)));
        }
    }

    private ServerResponse handleResetPwd(ServerRequest req, UserAccountService svc) {
        try {
            Long id = Long.parseLong(req.pathVariable("id"));
            Map<String, Object> body = req.body(MAP_TYPE);
            svc.changePassword(id, str(body.get("password")));
            return ServerResponse.ok().body(Map.of("status", "ok"));
        } catch (Exception e) {
            return ServerResponse.badRequest().body(Map.of("error", msg(e)));
        }
    }

    private ServerResponse handleDelete(ServerRequest req, UserAccountService svc) {
        try {
            Long id = Long.parseLong(req.pathVariable("id"));
            svc.removeAccount(id);
            return ServerResponse.ok().body(Map.of("status", "ok"));
        } catch (Exception e) {
            return ServerResponse.badRequest().body(Map.of("error", msg(e)));
        }
    }

    private String str(Object o) { return o == null ? "" : o.toString().trim(); }
    private String msg(Exception e) { return e.getMessage() == null ? "请求处理失败" : e.getMessage(); }
    private Integer toInt(Object o) {
        if (o == null) return null;
        try { return Integer.parseInt(o.toString().trim()); } catch (Exception e) { return null; }
    }
}
