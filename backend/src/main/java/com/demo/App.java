package com.demo;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class App {
    static class Hero {
        int id;
        String alias;
        String realName;
        String specialty;
        String status;

        Hero(int id, String alias, String realName, String specialty, String status) {
            this.id = id;
            this.alias = alias;
            this.realName = realName;
            this.specialty = specialty;
            this.status = status;
        }

        String toJson() {
            return String.format(
                "{\"id\":%d,\"alias\":\"%s\",\"real_name\":\"%s\",\"specialty\":\"%s\",\"status\":\"%s\"}",
                id, esc(alias), esc(realName), esc(specialty), esc(status)
            );
        }

        static String esc(String s) {
            return s == null ? "" : s.replace("\\", "\\\\").replace("\"", "\\\"");
        }
    }

    private static final List<Hero> ROSTER = new ArrayList<>();
    private static final AtomicInteger NEXT_ID = new AtomicInteger(5);

    public static void main(String[] args) throws IOException {
        ROSTER.add(new Hero(1, "Iron Man", "Tony Stark", "Mark LXXXV Armor", "STANDBY"));
        ROSTER.add(new Hero(2, "Captain America", "Steve Rogers", "Vibranium Shield", "DEPLOYED"));
        ROSTER.add(new Hero(3, "Thor", "Thor Odinson", "Stormbreaker", "STANDBY"));
        ROSTER.add(new Hero(4, "Black Widow", "Natasha Romanoff", "Espionage & Combat", "DEPLOYED"));

        int port = Integer.parseInt(System.getenv().getOrDefault("PORT", "8080"));
        HttpServer server = HttpServer.create(new InetSocketAddress("0.0.0.0", port), 0);

        server.createContext("/api/health", ex -> {
            cors(ex);
            if ("OPTIONS".equalsIgnoreCase(ex.getRequestMethod())) {
                ex.sendResponseHeaders(204, -1);
                return;
            }
            String dbHost = System.getenv().getOrDefault("DB_HOST", "mysql-service");
            json(ex, 200, "{\"status\":\"ok\",\"dbHost\":\"" + Hero.esc(dbHost) + "\"}");
        });

        server.createContext("/api/avengers", ex -> {
            cors(ex);
            String method = ex.getRequestMethod();
            if ("OPTIONS".equalsIgnoreCase(method)) {
                ex.sendResponseHeaders(204, -1);
                return;
            }
            String path = ex.getRequestURI().getPath();

            if ("GET".equalsIgnoreCase(method) && "/api/avengers".equals(path)) {
                synchronized (ROSTER) {
                    StringBuilder sb = new StringBuilder("[");
                    for (int i = 0; i < ROSTER.size(); i++) {
                        if (i > 0) sb.append(",");
                        sb.append(ROSTER.get(i).toJson());
                    }
                    sb.append("]");
                    json(ex, 200, sb.toString());
                }
                return;
            }

            if ("POST".equalsIgnoreCase(method) && "/api/avengers".equals(path)) {
                String body = readBody(ex.getRequestBody());
                Hero h;
                synchronized (ROSTER) {
                    h = new Hero(
                        NEXT_ID.getAndIncrement(),
                        field(body, "alias", "New Avenger"),
                        field(body, "real_name", "Classified"),
                        field(body, "specialty", "Tactical"),
                        field(body, "status", "STANDBY")
                    );
                    ROSTER.add(0, h);
                }
                json(ex, 201, h.toJson());
                return;
            }

            Matcher m = Pattern.compile("^/api/avengers/(\\d+)$").matcher(path);
            if (m.matches()) {
                int id = Integer.parseInt(m.group(1));
                if ("PUT".equalsIgnoreCase(method)) {
                    String body = readBody(ex.getRequestBody());
                    String status = field(body, "status", "STANDBY");
                    synchronized (ROSTER) {
                        for (Hero h : ROSTER) {
                            if (h.id == id) {
                                h.status = status;
                                json(ex, 200, h.toJson());
                                return;
                            }
                        }
                    }
                    json(ex, 404, "{\"error\":\"Not found\"}");
                    return;
                }
                if ("DELETE".equalsIgnoreCase(method)) {
                    synchronized (ROSTER) {
                        Iterator<Hero> it = ROSTER.iterator();
                        while (it.hasNext()) {
                            if (it.next().id == id) {
                                it.remove();
                                json(ex, 200, "{\"deleted\":true}");
                                return;
                            }
                        }
                    }
                    json(ex, 404, "{\"error\":\"Not found\"}");
                    return;
                }
            }

            json(ex, 404, "{\"error\":\"Not found\"}");
        });

        server.setExecutor(null);
        server.start();
        System.out.println("Avengers Java backend listening on port " + port);
    }

    private static void cors(HttpExchange ex) {
        ex.getResponseHeaders().set("Access-Control-Allow-Origin", "*");
        ex.getResponseHeaders().set("Access-Control-Allow-Methods", "GET, POST, PUT, DELETE, OPTIONS");
        ex.getResponseHeaders().set("Access-Control-Allow-Headers", "Content-Type");
    }

    private static String readBody(InputStream in) throws IOException {
        return new String(in.readAllBytes(), StandardCharsets.UTF_8);
    }

    private static String field(String json, String key, String def) {
        Matcher m = Pattern.compile("\"" + key + "\"\\s*:\\s*\"([^\"]*)\"").matcher(json);
        return m.find() ? m.group(1) : def;
    }

    private static void json(HttpExchange ex, int code, String body) throws IOException {
        byte[] out = body.getBytes(StandardCharsets.UTF_8);
        ex.getResponseHeaders().set("Content-Type", "application/json");
        ex.sendResponseHeaders(code, out.length);
        try (OutputStream os = ex.getResponseBody()) {
            os.write(out);
        }
    }
}
