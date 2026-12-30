package com.astroptis.bilitv.net;

import com.google.gson.Gson;
import com.google.gson.JsonObject;

public final class ApiResponse<T> {
    public int code;
    public String message;
    public T data;

    private static final Gson GSON = new Gson();

    public static <T> ApiResponse<T> parse(String json, Class<T> dataType) {
        JsonObject obj = GSON.fromJson(json, JsonObject.class);
        ApiResponse<T> out = new ApiResponse<>();
        out.code = obj.has("code") ? obj.get("code").getAsInt() : -1;
        out.message = obj.has("message") ? obj.get("message").getAsString() : "";
        out.data = obj.has("data") && obj.get("data").isJsonObject()
                ? GSON.fromJson(obj.get("data"), dataType) : null;
        return out;
    }

    public boolean isOk() { return code == 0; }
    public ErrorClassifier.Kind kind() { return ErrorClassifier.classify(code); }
}
