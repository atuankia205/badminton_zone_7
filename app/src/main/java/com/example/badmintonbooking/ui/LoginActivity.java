package com.example.badmintonbooking.ui;

import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.text.TextUtils;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;

import com.example.badmintonbooking.R;
import com.example.badmintonbooking.service.MyFirebaseMessagingService;
import com.example.badmintonbooking.ui.admin.AdminDashboardActivity;
import com.example.badmintonbooking.ui.owner.OwnerDashboardActivity;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.database.*;

public class LoginActivity extends AppCompatActivity {

    private EditText etEmail, etPassword;
    private Button btnLogin;
    private TextView tvGoToRegister;
    private FirebaseAuth mAuth;
    private DatabaseReference mDatabase;
    private static final String PREF_NAME = "LOGIN_PREFS";
    private static final String KEY_LOGIN_TIME = "LAST_LOGIN_TIMESTAMP";
    private static final long SEVEN_DAYS_MS = 7L * 24 * 60 * 60 * 1000; // 7 ngày tính bằng mili-giây

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        mAuth = FirebaseAuth.getInstance();
        mDatabase = FirebaseDatabase.getInstance("https://badminton-booking-9e3a2-default-rtdb.asia-southeast1.firebasedatabase.app/").getReference();

        // 1. KIỂM TRA ĐĂNG NHẬP TRONG VÒNG 7 NGÀY
        FirebaseUser currentUser = mAuth.getCurrentUser();
        SharedPreferences prefs = getSharedPreferences(PREF_NAME, MODE_PRIVATE);
        long lastLoginTime = prefs.getLong(KEY_LOGIN_TIME, 0);
        long now = System.currentTimeMillis();

        if (currentUser != null && (now - lastLoginTime <= SEVEN_DAYS_MS)) {
            // Chưa quá 7 ngày -> Vào trực tiếp theo Role
            checkUserRoleAndRedirect(currentUser.getUid());
            return;
        } else if (currentUser != null) {
            // Quá 7 ngày -> Đăng xuất để yêu cầu đăng nhập lại
            mAuth.signOut();
        }

        setContentView(R.layout.activity_login);

        etEmail = findViewById(R.id.etEmail);
        etPassword = findViewById(R.id.etPassword);
        btnLogin = findViewById(R.id.btnLogin);
        tvGoToRegister = findViewById(R.id.tvGoToRegister);

        Button btnQuickPlayer = findViewById(R.id.btnQuickPlayer);
        Button btnQuickOwner = findViewById(R.id.btnQuickOwner);
        Button btnQuickAdmin = findViewById(R.id.btnQuickAdmin);

        if (btnQuickPlayer != null) {
            btnQuickPlayer.setOnClickListener(v ->
                    fillQuickAccount("atuankia205@gmail.com", "Tuan2005", "Người chơi"));
        }
        if (btnQuickOwner != null) {
            btnQuickOwner.setOnClickListener(v ->
                    fillQuickAccount("chusan1@gmail.com", "123456", "Chủ sân"));
        }
        if (btnQuickAdmin != null) {
            btnQuickAdmin.setOnClickListener(v ->
                    fillQuickAccount("admin2@gmail.com", "123456", "Admin"));
        }

        tvGoToRegister.setOnClickListener(v -> startActivity(new Intent(LoginActivity.this, RegisterActivity.class)));
        btnLogin.setOnClickListener(v -> loginUser());
    }

    private void fillQuickAccount(String email, String password, String roleLabel) {
        etEmail.setError(null);
        etPassword.setError(null);
        etEmail.setText(email);
        etPassword.setText(password);
        etEmail.setSelection(email.length());
        Toast.makeText(this, "Đã điền tài khoản " + roleLabel, Toast.LENGTH_SHORT).show();
    }

    private void loginUser() {
        String email = etEmail.getText().toString().trim();
        String password = etPassword.getText().toString().trim();

        if (TextUtils.isEmpty(email) || TextUtils.isEmpty(password)) {
            Toast.makeText(this, "Vui lòng nhập đủ thông tin", Toast.LENGTH_SHORT).show();
            return;
        }

        btnLogin.setEnabled(false);
        btnLogin.setText("Đang xác thực...");

        mAuth.signInWithEmailAndPassword(email, password).addOnCompleteListener(this, task -> {
            btnLogin.setEnabled(true);
            btnLogin.setText("ĐĂNG NHẬP");

            if (task.isSuccessful() && mAuth.getCurrentUser() != null) {
                // Lưu mốc thời gian đăng nhập hiện tại vào máy
                getSharedPreferences(PREF_NAME, MODE_PRIVATE).edit()
                        .putLong(KEY_LOGIN_TIME, System.currentTimeMillis())
                        .apply();

                String uid = mAuth.getCurrentUser().getUid();
                MyFirebaseMessagingService.syncCurrentUserFcmToken();
                checkUserRoleAndRedirect(uid);
            } else {
                Toast.makeText(LoginActivity.this, "Đăng nhập thất bại: " + (task.getException() != null ? task.getException().getMessage() : ""), Toast.LENGTH_LONG).show();
            }
        });
    }

    private void checkUserRoleAndRedirect(String uid) {
        mDatabase.child("users").child(uid).addListenerForSingleValueEvent(new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                String status = snapshot.exists() ? snapshot.child("status").getValue(String.class) : null;
                if ("LOCKED".equalsIgnoreCase(status)) {
                    String lockReason = snapshot.child("lockReason").getValue(String.class);
                    mAuth.signOut();
                    getSharedPreferences(PREF_NAME, MODE_PRIVATE).edit().clear().apply();
                    String msg = (lockReason != null && !lockReason.trim().isEmpty())
                            ? "Tài khoản đang bị tạm khóa! Lý do: " + lockReason.trim()
                            : "Tài khoản đang bị tạm khóa, vui lòng liên hệ Quản trị viên!";
                    Toast.makeText(LoginActivity.this, msg, Toast.LENGTH_LONG).show();
                    if (etEmail == null) {
                        recreate();
                    }
                    return;
                }

                String role = snapshot.exists() ? snapshot.child("role").getValue(String.class) : null;
                String approvalStatus = snapshot.exists() ? snapshot.child("approvalStatus").getValue(String.class) : null;

                // Tài khoản Chủ sân mới đăng ký đang PENDING / REJECTED -> chặn đăng nhập cho đến khi Admin duyệt
                // (Tài khoản Owner cũ / tài khoản test chusan1@gmail.com chưa có approvalStatus hoặc APPROVED vẫn vào bình thường)
                if ("OWNER".equalsIgnoreCase(role) && "PENDING".equalsIgnoreCase(approvalStatus)) {
                    mAuth.signOut();
                    getSharedPreferences(PREF_NAME, MODE_PRIVATE).edit().clear().apply();
                    Toast.makeText(LoginActivity.this,
                            "Tài khoản Chủ sân đang chờ Quản trị viên phê duyệt!",
                            Toast.LENGTH_LONG).show();
                    if (etEmail == null) recreate();
                    return;
                }
                if ("OWNER".equalsIgnoreCase(role) && "REJECTED".equalsIgnoreCase(approvalStatus)) {
                    mAuth.signOut();
                    getSharedPreferences(PREF_NAME, MODE_PRIVATE).edit().clear().apply();
                    Toast.makeText(LoginActivity.this,
                            "Yêu cầu đăng ký tài khoản Chủ sân đã bị từ chối!",
                            Toast.LENGTH_LONG).show();
                    if (etEmail == null) recreate();
                    return;
                }

                Intent intent;
                if ("ADMIN".equalsIgnoreCase(role)) {
                    intent = new Intent(LoginActivity.this, AdminDashboardActivity.class);
                } else if ("OWNER".equalsIgnoreCase(role)) {
                    intent = new Intent(LoginActivity.this, OwnerDashboardActivity.class);
                } else {
                    // PLAYER hoặc chưa có role -> mặc định vào MainActivity
                    intent = new Intent(LoginActivity.this, MainActivity.class);
                }
                intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
                startActivity(intent);
                finish();
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                Intent intent = new Intent(LoginActivity.this, MainActivity.class);
                intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
                startActivity(intent);
                finish();
            }
        });
    }
}