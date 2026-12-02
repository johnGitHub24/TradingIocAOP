package com.trading.app.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.ApplicationListener;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

import java.io.PrintStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.nio.charset.StandardCharsets;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * 【職責】應用就緒後於 Console 印出常用 URL（health／Swagger／H2／切面報告／靜態 Demo），方便 IntelliJ 本機啟動。
 * <p>【技巧】聽 {@link ApplicationReadyEvent}；開關全來自 {@code startup.info.*}；以 UTF-8 {@link PrintStream} 寫出；需 JVM {@code -Dstdout.encoding=UTF-8} 與 IDE Console=UTF-8（見 EOS knowledge）。
 * <p>【概念】開發便利輸出，不是業務邏輯；對照 mini-ioc 的主控台 {@code [LOG]/[TIMING]}——兩邊都在「啟動後告訴你怎麼觀察」，Spring 版多印 HTTP 入口。
 * <p>【邊界】不負責啟動 mini-ioc、不驗證 URL 是否可連。
 */
@Component
public class StartupInfoLogger implements ApplicationListener<ApplicationReadyEvent> {

    private static final Logger log = LoggerFactory.getLogger(StartupInfoLogger.class);

    @Override
    public void onApplicationEvent(ApplicationReadyEvent event) {
        Environment env = event.getApplicationContext().getEnvironment();
        if (!env.getProperty("startup.info.enabled", Boolean.class, true)) {
            return;
        }

        String project = env.getProperty("startup.info.project-name", "TradingIocAOP");
        String port = env.getProperty("server.port", "8080");
        String base = "http://localhost:" + port;
        String frontend = env.getProperty("startup.info.frontend", "none");
        boolean auth = env.getProperty("startup.info.auth", Boolean.class, false);
        boolean h2 = env.getProperty("startup.info.h2", Boolean.class, true);
        boolean apiDocs = env.getProperty("startup.info.api-docs", Boolean.class, true);
        boolean probe = Boolean.TRUE.equals(env.getProperty("startup.info.probe", Boolean.class, true));

        PrintStream out = utf8Out();
        out.println();
        out.println("╔════════════════════════════════════════════════════════════════════════╗");
        out.printf("║  %-70s║%n", project + " 後端已啟動 — 使用連結");
        out.println("╠════════════════════════════════════════════════════════════════════════╣");
        out.println("║ 【後端 API / 工具】                                                      ║");
        out.printf("║   健康檢查     %s%s%n", base + "/actuator/health", mark(probe, base + "/actuator/health"));
        out.printf("║   應用資訊     %s%n", base + "/actuator/info");
        if (apiDocs) {
            out.printf("║   Swagger UI   %s%n", base + "/swagger-ui.html");
            out.printf("║   OpenAPI JSON %s%n", base + "/v3/api-docs");
        }
        if (h2) {
            out.printf("║   H2 Console   %s%n", base + "/h2-console");
            String jdbc = env.getProperty("spring.datasource.url", "jdbc:h2:mem:tradingdb");
            String user = env.getProperty("spring.datasource.username", "sa");
            String pass = env.getProperty("spring.datasource.password", "");
            String passHint = (pass == null || pass.isBlank()) ? "(空白)" : "(見 .env)";
            out.printf("║   H2 JDBC URL  %s  帳號 %s  密碼 %s%n", jdbc, user, passHint);
        }

        out.println("╠════════════════════════════════════════════════════════════════════════╣");
        out.println("║ 【IoC / AOP 觀測】                                                        ║");
        out.printf("║   切面報告     %s%n", base + "/api/v1/aspects/report");
        out.println("║   圖解入口     docs/codeGraphic.html                                     ║");
        out.println("║   啟動說明     docs/啟動與StartupInfoLogger.md                            ║");
        for (String path : extraPaths(env)) {
            out.printf("║   API 範例     %s%n", base + path);
        }

        if (!"none".equalsIgnoreCase(frontend)) {
            out.println("╠════════════════════════════════════════════════════════════════════════╣");
            if ("static".equalsIgnoreCase(frontend)) {
                out.println("║ 【前台】同埠靜態 Vue Demo                                                  ║");
                out.printf("║   首頁         %s%n", base + env.getProperty("startup.info.home-path", "/"));
            } else if ("vite".equalsIgnoreCase(frontend)) {
                String feBase = "http://localhost:" + env.getProperty("startup.info.frontend-port", "5173");
                out.println("║ 【前台 Vue】需另執行 Frontend (Vite)                                      ║");
                if (auth) {
                    out.printf("║   登入頁       %s%n", feBase + env.getProperty("startup.info.login-path", "/login"));
                }
                out.printf("║   主頁         %s%n", feBase + env.getProperty("startup.info.home-path", "/"));
            }
            if (auth) {
                out.printf("║   預設帳號     %s / %s%n",
                        env.getProperty("startup.info.default-user", "admin"),
                        env.getProperty("startup.info.default-pass", "(見 .env)"));
            }
        }

        out.println("╠════════════════════════════════════════════════════════════════════════╣");
        out.println("║ 【對照：手刻 mini-ioc】另開終端執行                                        ║");
        out.println("║   .\\gradlew.bat :mini-ioc:run                                            ║");
        out.println("╚════════════════════════════════════════════════════════════════════════╝");
        out.println();
        log.info("{} ready — frontend={} | {}", project, frontend, base + "/actuator/health");
    }


    /**
     * 【職責】以 UTF-8 寫出 banner（與 JVM stdout.encoding=UTF-8、IDE Console UTF-8 對齊）。
     * <p>【技巧】勿依賴系統預設 MS950；端到端 UTF-8 才能 run-anywhere。
     */

    private static String mark(boolean probe, String url) {
        if (!probe || url == null || !url.startsWith("http")) {
            return "";
        }
        return "  [" + (isUp(url) ? "UP" : "DOWN") + "]";
    }

    private static boolean isUp(String url) {
        HttpURLConnection conn = null;
        try {
            conn = (HttpURLConnection) URI.create(url).toURL().openConnection();
            conn.setConnectTimeout(800);
            conn.setReadTimeout(800);
            conn.setRequestMethod("GET");
            conn.setInstanceFollowRedirects(true);
            int code = conn.getResponseCode();
            return code >= 200 && code < 500;
        } catch (Exception ex) {
            return false;
        } finally {
            if (conn != null) {
                conn.disconnect();
            }
        }
    }

    private static PrintStream utf8Out() {
        return new PrintStream(System.out, true, StandardCharsets.UTF_8);
    }

    private static List<String> extraPaths(Environment env) {
        String first = env.getProperty("startup.info.extra-paths[0]");
        if (first != null && !first.isBlank()) {
            List<String> paths = new ArrayList<>();
            for (int i = 0; ; i++) {
                String p = env.getProperty("startup.info.extra-paths[" + i + "]");
                if (p == null || p.isBlank()) {
                    break;
                }
                paths.add(p.startsWith("/") ? p : "/" + p);
            }
            return paths;
        }
        String raw = env.getProperty("startup.info.extra-paths");
        if (raw == null || raw.isBlank()) {
            return List.of();
        }
        return Arrays.stream(raw.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .map(s -> s.startsWith("/") ? s : "/" + s)
                .toList();
    }
}
