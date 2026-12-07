package com.lery.common01;

import android.app.Activity;
import android.content.Intent;
import android.os.AsyncTask;
import android.os.Bundle;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

import org.json.JSONObject;

public class LoginActivity extends AppCompatActivity {
    private EditText usernameInput;
    private EditText passwordInput;
    private Button loginButton;
    private TextView message;

    static void restart(Activity activity) {
        AppPrefs.clear(activity);
        Intent intent = new Intent(activity, LoginActivity.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        activity.startActivity(intent);
        activity.finish();
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (AppPrefs.token(this) != null) {
            openMain();
            return;
        }

        setContentView(R.layout.activity_login);
        usernameInput = findViewById(R.id.usernameInput);
        passwordInput = findViewById(R.id.passwordInput);
        loginButton = findViewById(R.id.loginButton);
        message = findViewById(R.id.loginMessage);

        loginButton.setOnClickListener(v -> {
            String username = usernameInput.getText().toString().trim();
            String password = passwordInput.getText().toString();
            if (username.isEmpty() || password.isEmpty()) {
                message.setText("아이디와 비밀번호를 입력하세요.");
                return;
            }
            loginButton.setEnabled(false);
            message.setText("로그인 중...");
            new LoginTask(username, password).execute();
        });
    }

    private void openMain() {
        startActivity(new Intent(this, MainActivity.class));
        finish();
    }

    private class LoginTask extends AsyncTask<Void, Void, String> {
        private final String username;
        private final String password;
        private String error;

        LoginTask(String username, String password) {
            this.username = username;
            this.password = password;
        }

        @Override
        protected String doInBackground(Void... ignored) {
            try {
                JSONObject body = new JSONObject().put("username", username).put("password", password);
                return ApiClient.request("POST", "/api-token-auth/", null, body).getString("token");
            } catch (ApiClient.ApiException e) {
                error = e.status == 400 ? "아이디 또는 비밀번호가 맞지 않습니다." : "로그인 실패: " + e.getMessage();
            } catch (Exception e) {
                error = "서버에 연결할 수 없습니다: " + e.getMessage();
            }
            return null;
        }

        @Override
        protected void onPostExecute(String token) {
            if (isFinishing() || isDestroyed()) return;
            if (token == null) {
                loginButton.setEnabled(true);
                message.setText(error);
                return;
            }
            AppPrefs.saveToken(LoginActivity.this, token);
            openMain();
        }
    }
}
