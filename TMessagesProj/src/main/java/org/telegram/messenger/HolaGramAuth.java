package org.telegram.messenger;

import android.content.Context;
import android.content.SharedPreferences;
import android.text.TextUtils;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Client for the self-hosted HolaGram auth server (see holagram/ in this repository).
 *
 * The number is an identifier inside HolaGram: the bot only delivers codes generated
 * by our own server, nothing here talks to Telegram's MTProto login.
 */
public class HolaGramAuth {

    /** Address of your HolaGram server. 10.0.2.2 is the host machine as seen from the emulator. */
    public static final String API_BASE = "http://10.0.2.2:3000";

    private static final String PREFS = "holagram";
    private static final ExecutorService executor = Executors.newSingleThreadExecutor();

    public static class Result {
        public boolean ok;
        public int status;
        public String error = "";
        public String message = "";
        public int retryAfter;
        public int resendAfter;
        public String token = "";
        public String number = "";
        public String numberPretty = "";
    }

    public interface Callback {
        void onResult(Result result);
    }

    private static SharedPreferences prefs() {
        return ApplicationLoader.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public static String getToken() {
        return prefs().getString("token", "");
    }

    public static boolean isLoggedIn() {
        return !TextUtils.isEmpty(getToken());
    }

    public static String getNumber() {
        return prefs().getString("number", "");
    }

    public static String getNumberPretty() {
        return prefs().getString("numberPretty", "");
    }

    public static void logout() {
        final String token = getToken();
        prefs().edit().clear().apply();
        if (!TextUtils.isEmpty(token)) {
            post("/api/auth/logout", new JSONObject(), token, null);
        }
    }

    public static void requestCode(String number, Callback callback) {
        post("/api/auth/request", body("number", number), null, callback);
    }

    public static void verifyCode(String number, String code, Callback callback) {
        post("/api/auth/verify", body("number", number, "code", code), null, result -> {
            if (result.ok && !TextUtils.isEmpty(result.token)) {
                prefs().edit()
                        .putString("token", result.token)
                        .putString("number", result.number)
                        .putString("numberPretty", result.numberPretty)
                        .apply();
            }
            if (callback != null) {
                callback.onResult(result);
            }
        });
    }

    private static JSONObject body(String... keysAndValues) {
        JSONObject json = new JSONObject();
        try {
            for (int i = 0; i + 1 < keysAndValues.length; i += 2) {
                json.put(keysAndValues[i], keysAndValues[i + 1]);
            }
        } catch (Exception ignore) {
        }
        return json;
    }

    private static void post(String path, JSONObject payload, String token, Callback callback) {
        executor.execute(() -> {
            Result result = new Result();
            HttpURLConnection connection = null;
            try {
                connection = (HttpURLConnection) new URL(API_BASE + path).openConnection();
                connection.setRequestMethod("POST");
                connection.setConnectTimeout(15000);
                connection.setReadTimeout(20000);
                connection.setDoOutput(true);
                connection.setRequestProperty("Content-Type", "application/json; charset=utf-8");
                if (!TextUtils.isEmpty(token)) {
                    connection.setRequestProperty("Authorization", "Bearer " + token);
                }
                byte[] bytes = payload.toString().getBytes(StandardCharsets.UTF_8);
                connection.setFixedLengthStreamingMode(bytes.length);
                try (OutputStream out = connection.getOutputStream()) {
                    out.write(bytes);
                }
                result.status = connection.getResponseCode();
                InputStream stream = result.status >= 400 ? connection.getErrorStream() : connection.getInputStream();
                JSONObject json = new JSONObject(readAll(stream));
                result.ok = json.optBoolean("ok", false);
                result.error = json.optString("error", "");
                result.message = json.optString("message", "");
                result.retryAfter = json.optInt("retryAfter", 0);
                result.resendAfter = json.optInt("resendAfter", 0);
                result.token = json.optString("token", "");
                result.numberPretty = json.optString("numberPretty", "");
                JSONObject account = json.optJSONObject("account");
                if (account != null) {
                    result.number = account.optString("number", "");
                    result.numberPretty = account.optString("numberPretty", result.numberPretty);
                }
            } catch (Exception e) {
                FileLog.e(e);
                result.ok = false;
                result.error = "NETWORK";
                result.message = "Нет связи с сервером " + API_BASE;
            } finally {
                if (connection != null) {
                    connection.disconnect();
                }
            }
            final Result finalResult = result;
            AndroidUtilities.runOnUIThread(() -> {
                if (callback != null) {
                    callback.onResult(finalResult);
                }
            });
        });
    }

    private static String readAll(InputStream stream) throws Exception {
        if (stream == null) {
            return "";
        }
        try (InputStream in = stream) {
            ByteArrayOutputStream buffer = new ByteArrayOutputStream();
            byte[] chunk = new byte[4096];
            int read;
            while ((read = in.read(chunk)) != -1) {
                buffer.write(chunk, 0, read);
            }
            return buffer.toString("UTF-8");
        }
    }
}
