
package com.mycompany.fairclass.web;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mycompany.fairclass.model.User;
import java.util.regex.Matcher;

/** What an API action receives: the logged-in user, the values in the URL and the JSON body. */
class Request {

    private final User user;
    private final Matcher path;
    private final JsonObject body;
    private final String token;

    Request(User user, Matcher path, JsonObject body, String token) {
        this.user = user;
        this.path = path;
        this.body = body;
        this.token = token;
    }

    String token() {
        return token;
    }

    User user() {
        return user;
    }

    /** The n-th number in the URL, e.g. /api/courses/{1}/sessions. */
    int id(int n) {
        return Integer.parseInt(path.group(n));
    }

    int id() {
        return id(1);
    }

    String text(String field) {
        JsonElement value = body.get(field);
        return (value == null || value.isJsonNull()) ? null : value.getAsString();
    }

    double number(String field) {
        String value = text(field);
        try {
            return Double.parseDouble(value);
        } catch (NullPointerException | NumberFormatException e) {
            throw new ApiException(400, field + " must be a number");
        }
    }

    JsonObject body() {
        return body;
    }
}