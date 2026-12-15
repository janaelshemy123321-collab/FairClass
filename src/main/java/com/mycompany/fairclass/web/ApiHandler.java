
package com.mycompany.fairclass.web;
import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import com.mycompany.fairclass.exception.AuthenticationException;
import com.mycompany.fairclass.exception.DuplicateResponseException;
import com.mycompany.fairclass.exception.InvalidGradeException;
import com.mycompany.fairclass.exception.QuizClosedException;
import com.mycompany.fairclass.model.User;
import com.mycompany.fairclass.persistence.DataStore;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;


class ApiHandler implements HttpHandler {

  
    @FunctionalInterface
    interface Action {
        Object run(Request request) throws Exception;
    }

    private record Route(String method, Pattern pattern, boolean loginRequired, Action action) {
    }

    private final DataStore store;
    private final Gson gson = new Gson();
    private final List<Route> routes = new ArrayList<>();
    private final Map<String, Integer> tokens = new ConcurrentHashMap<>(); // token -> user id
    private final SecureRandom random = new SecureRandom();

    ApiHandler(DataStore store) {
        this.store = store;
    }

    void get(String path, Action action) {
        add("GET", path, true, action);
    }

    void post(String path, Action action) {
        add("POST", path, true, action);
    }

    void publicPost(String path, Action action) {
        add("POST", path, false, action);
    }

    
    private void add(String method, String path, boolean loginRequired, Action action) {
        String regex = "^" + path.replace("{id}", "(\\d+)") + "$";
        routes.add(new Route(method, Pattern.compile(regex), loginRequired, action));
    }

    
    String createToken(User user) {
        byte[] bytes = new byte[24];
        random.nextBytes(bytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        tokens.put(token, user.getId());
        return token;
    }

    void removeToken(String token) {
        if (token != null) {
            tokens.remove(token);
        }
    }

    private static String tokenOf(HttpExchange exchange) {
        String header = exchange.getRequestHeaders().getFirst("Authorization");
        if (header != null && header.startsWith("Bearer ")) {
            return header.substring(7);
        }
        
        String query = exchange.getRequestURI().getQuery();
        if (query != null && query.startsWith("token=")) {
            return query.substring(6);
        }
        return null;
    }

    private User currentUser(HttpExchange exchange) {
        String token = tokenOf(exchange);
        Integer userId = (token == null) ? null : tokens.get(token);
        return (userId == null) ? null : store.findUserById(userId);
    }


    @Override
    public void handle(HttpExchange exchange) throws IOException {
        String method = exchange.getRequestMethod();
        String path = exchange.getRequestURI().getPath();
        try {
            for (Route route : routes) {
                Matcher matcher = route.pattern().matcher(path);
                if (!route.method().equals(method) || !matcher.matches()) {
                    continue;
                }
                User user = currentUser(exchange);
                if (route.loginRequired() && user == null) {
                    throw new ApiException(401, "Please log in again");
                }
                Request request = new Request(user, matcher, readBody(exchange), tokenOf(exchange));
                Object result;
                
                synchronized (store) {
                    result = route.action().run(request);
                    if (method.equals("POST")) {
                        store.save();
                    }
                }
                sendResult(exchange, result);
                return;
            }
            throw new ApiException(404, "Unknown API address: " + method + " " + path);
        } catch (ApiException e) {
            sendError(exchange, e.getStatus(), e.getMessage());
        } catch (AuthenticationException e) {
            sendError(exchange, 401, e.getMessage());
        } catch (DuplicateResponseException | QuizClosedException e) {
            sendError(exchange, 409, e.getMessage());
        } catch (InvalidGradeException | IllegalArgumentException | IllegalStateException e) {
            sendError(exchange, 400, e.getMessage());
        } catch (Exception e) {
            e.printStackTrace();
            sendError(exchange, 500, "Server error: " + e.getMessage());
        }
    }

    private JsonObject readBody(HttpExchange exchange) throws IOException {
        byte[] bytes = exchange.getRequestBody().readAllBytes();
        if (bytes.length == 0) {
            return new JsonObject();
        }
        try {
            return JsonParser.parseString(new String(bytes, StandardCharsets.UTF_8)).getAsJsonObject();
        } catch (JsonParseException | IllegalStateException e) {
            throw new ApiException(400, "The request is not valid JSON");
        }
    }

    private void sendResult(HttpExchange exchange, Object result) throws IOException {
        if (result instanceof CsvFile csv) {
            exchange.getResponseHeaders().set("Content-Disposition",
                    "attachment; filename=\"" + csv.fileName() + "\"");
            send(exchange, 200, "text/csv; charset=utf-8", "﻿" + csv.content()); // BOM so Excel reads UTF-8
            return;
        }
        Object body = (result == null) ? Map.of("ok", true) : result;
        send(exchange, 200, "application/json; charset=utf-8", gson.toJson(body));
    }

    private void sendError(HttpExchange exchange, int status, String message) throws IOException {
        send(exchange, status, "application/json; charset=utf-8",
                gson.toJson(Map.of("error", message == null ? "Error" : message)));
    }

    private static void send(HttpExchange exchange, int status, String type, String text) throws IOException {
        byte[] bytes = text.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", type);
        exchange.getResponseHeaders().set("Cache-Control", "no-store");
        exchange.sendResponseHeaders(status, bytes.length);
        try (OutputStream out = exchange.getResponseBody()) {
            out.write(bytes);
        }
    }
}
