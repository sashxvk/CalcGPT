package com.calcgpt.app;

import android.app.*;
import android.os.*;
import android.widget.*;
import android.view.*;
import org.json.*;
import java.net.*;
import java.io.*;

public class MainActivity extends Activity {
    LinearLayout root;
    TextView screen;
    String number = "0", op = "", key = "";
    double first = 0;
    boolean fresh = true;

    public void onCreate(Bundle b) {
        super.onCreate(b);
        calculator();
    }

    void layout() {
        root = new LinearLayout(this);
        root.setOrientation(1);
        root.setPadding(16, 48, 16, 24);
        root.setBackgroundColor(0xff111111);
        setContentView(root);
    }

    Button button(String text, Runnable action, int color) {
        Button b = new Button(this);
        b.setText(text);
        b.setTextColor(-1);
        b.setTextSize(20);
        b.setBackgroundTintList(
            android.content.res.ColorStateList.valueOf(color));
        b.setOnClickListener(v -> action.run());
        return b;
    }

    void calculator() {
        layout();
        screen = new TextView(this);
        screen.setText(number);
        screen.setTextColor(-1);
        screen.setTextSize(42);
        screen.setGravity(Gravity.RIGHT | Gravity.CENTER_VERTICAL);
        root.addView(screen, new LinearLayout.LayoutParams(-1, 0, 2));

        String[][] rows = {
            {"C", "±", "%", "÷"},
            {"7", "8", "9", "×"},
            {"4", "5", "6", "−"},
            {"1", "2", "3", "+"},
            {"0", ".", "⌫", "="}
        };

        for (String[] row : rows) {
            LinearLayout line = new LinearLayout(this);
            root.addView(line, new LinearLayout.LayoutParams(-1, 0, 1));
            for (String s : row) {
                line.addView(button(s, () -> press(s), 0xff444444),
                    new LinearLayout.LayoutParams(0, -1, 1));
            }
        }

        root.addView(button("Чат DeepSeek", () -> chat(), 0xff168750));
        root.addView(button("Настройки API", () -> settings(), 0xff444444));
    }

    void press(String s) {
        try {
            if (s.equals("C")) {
                number = "0";
                op = "";
                fresh = true;
            } else if (s.equals("±")) {
                number = String.valueOf(-Double.parseDouble(number));
            } else if (s.equals("%")) {
                number = String.valueOf(Double.parseDouble(number) / 100);
            } else if (s.equals("⌫")) {
                number = number.length() > 1
                    ? number.substring(0, number.length()-1) : "0";
                if (number.equals("-")) number = "0";
            } else if ("÷×−+=".contains(s)) {
                double n = Double.parseDouble(number);
                if (!op.isEmpty() && !fresh) {
                    switch (op) {
                        case "+": n = first + n; break;
                        case "−": n = first - n; break;
                        case "×": n = first * n; break;
                        case "÷":
                            if (n == 0) throw new ArithmeticException();
                            n = first / n;
                            break;
                    }
                }
                first = n;
                number = String.valueOf(n);
                op = s.equals("=") ? "" : s;
                fresh = true;
            } else {
                if (fresh || number.equals("0")) {
                    number = s.equals(".") ? "0." : s;
                    fresh = false;
                } else if (!s.equals(".") || !number.contains(".")) {
                    number += s;
                }
            }
            screen.setText(number);
        } catch (Exception e) {
            number = "0";
            op = "";
            fresh = true;
            screen.setText("Ошибка");
        }
    }

    void settings() {
        EditText field = new EditText(this);
        field.setHint("API-ключ DeepSeek");
        field.setInputType(129);

        new AlertDialog.Builder(this)
            .setTitle("Настройки API")
            .setView(field)
            .setPositiveButton("Сохранить", (d, w) ->
                key = field.getText().toString().trim())
            .setNegativeButton("Отмена", null)
            .show();
    }

    void chat() {
        layout();
        root.addView(button("← Калькулятор", () -> calculator(), 0xff444444));
        root.addView(button("Настройки API", () -> settings(), 0xff444444));

        ScrollView scroll = new ScrollView(this);
        TextView log = new TextView(this);
        log.setTextColor(-1);
        log.setTextSize(18);
        scroll.addView(log);
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));

        EditText input = new EditText(this);
        input.setHint("Напиши вопрос...");
        root.addView(input);

        Button send = new Button(this);
        send.setText("Отправить");
        root.addView(send);

        JSONArray history = new JSONArray();

        send.setOnClickListener(v -> {
            String q = input.getText().toString().trim();
            if (q.isEmpty()) return;
            if (key.isEmpty()) {
                settings();
                return;
            }

            String token = key;
            input.setText("");
            send.setEnabled(false);
            log.append("Вы: " + q + "\n\n");

            new Thread(() -> {
                try {
                    JSONArray messages = new JSONArray(history.toString());
                    messages.put(new JSONObject()
                        .put("role", "user")
                        .put("content", q));

                    JSONObject body = new JSONObject()
                        .put("model", "deepseek-chat")
                        .put("messages", messages)
                        .put("stream", false);

                    HttpURLConnection c = (HttpURLConnection)
                        new URL("https://api.deepseek.com/chat/completions")
                        .openConnection();

                    c.setRequestMethod("POST");
                    c.setConnectTimeout(20000);
                    c.setReadTimeout(90000);
                    c.setDoOutput(true);
                    c.setRequestProperty("Authorization", "Bearer " + token);
                    c.setRequestProperty("Content-Type", "application/json");

                    try (OutputStream out = c.getOutputStream()) {
                        out.write(body.toString().getBytes("UTF-8"));
                    }

                    int status = c.getResponseCode();
                    if (status != 200) {
                        c.disconnect();
                        throw new IOException("HTTP " + status);
                    }

                    ByteArrayOutputStream bytes = new ByteArrayOutputStream();

                    try (InputStream in = c.getInputStream()) {
                        byte[] buffer = new byte[4096];
                        int n;
                        while ((n = in.read(buffer)) != -1) {
                            bytes.write(buffer, 0, n);
                        }
                    }

                    c.disconnect();

                    String answer = new JSONObject(bytes.toString("UTF-8"))
                        .getJSONArray("choices")
                        .getJSONObject(0)
                        .getJSONObject("message")
                        .getString("content");

                    history.put(new JSONObject()
                        .put("role", "user").put("content", q));
                    history.put(new JSONObject()
                        .put("role", "assistant").put("content", answer));

                    runOnUiThread(() -> {
                        log.append("DeepSeek: " + answer + "\n\n");
                        send.setEnabled(true);
                        scroll.post(() -> scroll.fullScroll(View.FOCUS_DOWN));
                    });

                } catch (Exception e) {
                    runOnUiThread(() -> {
                        log.append("Ошибка: " + e.getMessage() + "\n");
                        send.setEnabled(true);
                    });
                }
            }).start();
        });
    }
}
