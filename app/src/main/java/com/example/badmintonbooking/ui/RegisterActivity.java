package com.example.badmintonbooking.ui;

import android.os.Bundle;
import android.text.TextUtils;
import android.util.Log;
import android.util.Patterns;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.RadioGroup;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.example.badmintonbooking.R;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;

import java.util.HashMap;

public class RegisterActivity extends AppCompatActivity {

    private static final String TAG = "REGISTER_ERROR";
    private static final String DATABASE_URL =
            "https://badminton-booking-9e3a2-default-rtdb.asia-southeast1.firebasedatabase.app/";

    private EditText etFullName, etPhone, etEmail, etPassword;
    private EditText etOwnerCourtName, etOwnerCourtAddress;
    private LinearLayout layoutOwnerRegExtra;
    private RadioGroup rgRegisterRole;
    private Button btnRegister;
    private TextView tvGoToLogin;
    private FirebaseAuth mAuth;
    private DatabaseReference mDatabase;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_register);

        mAuth = FirebaseAuth.getInstance();
        mDatabase = FirebaseDatabase.getInstance(DATABASE_URL).getReference();

        etFullName = findViewById(R.id.etFullName);
        etPhone = findViewById(R.id.etPhone);
        etEmail = findViewById(R.id.etRegEmail);
        etPassword = findViewById(R.id.etRegPassword);
        etOwnerCourtName = findViewById(R.id.etOwnerCourtName);
        etOwnerCourtAddress = findViewById(R.id.etOwnerCourtAddress);
        layoutOwnerRegExtra = findViewById(R.id.layoutOwnerRegExtra);
        rgRegisterRole = findViewById(R.id.rgRegisterRole);
        btnRegister = findViewById(R.id.btnRegister);
        tvGoToLogin = findViewById(R.id.tvGoToLogin);

        if (rgRegisterRole != null) {
            rgRegisterRole.setOnCheckedChangeListener((group, checkedId) -> {
                boolean isOwner = (checkedId == R.id.rbRoleOwner);
                if (layoutOwnerRegExtra != null) {
                    layoutOwnerRegExtra.setVisibility(isOwner ? View.VISIBLE : View.GONE);
                }
            });
        }

        tvGoToLogin.setOnClickListener(v -> finish());
        btnRegister.setOnClickListener(v -> registerUser());
    }

    private void registerUser() {
        String fullName = etFullName.getText().toString().trim();
        String phone = etPhone.getText().toString().trim();
        String email = etEmail.getText().toString().trim();
        String password = etPassword.getText().toString().trim();

        boolean isOwnerReg = rgRegisterRole != null && rgRegisterRole.getCheckedRadioButtonId() == R.id.rbRoleOwner;
        String requestedCourtName = etOwnerCourtName != null ? etOwnerCourtName.getText().toString().trim() : "";
        String requestedCourtAddress = etOwnerCourtAddress != null ? etOwnerCourtAddress.getText().toString().trim() : "";

        if (TextUtils.isEmpty(fullName) || TextUtils.isEmpty(phone)
                || TextUtils.isEmpty(email) || TextUtils.isEmpty(password)) {
            Toast.makeText(this, "Vui lòng nhập đầy đủ các trường!", Toast.LENGTH_SHORT).show();
            return;
        }

        if (!Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
            Toast.makeText(this, "Email không đúng định dạng!", Toast.LENGTH_SHORT).show();
            return;
        }

        if (password.length() < 6) {
            Toast.makeText(this, "Mật khẩu phải từ 6 ký tự trở lên!", Toast.LENGTH_SHORT).show();
            return;
        }

        if (isOwnerReg && requestedCourtName.isEmpty()) {
            Toast.makeText(this, "Vui lòng nhập tên cụm sân dự kiến quản lý!", Toast.LENGTH_SHORT).show();
            return;
        }

        setLoadingState(true);

        mAuth.createUserWithEmailAndPassword(email, password)
                .addOnSuccessListener(this, authResult -> {
                    if (authResult.getUser() == null) {
                        setLoadingState(false);
                        Log.e(TAG, "createUserWithEmailAndPassword succeeded but FirebaseUser is null");
                        Toast.makeText(RegisterActivity.this,
                                "Không lấy được thông tin tài khoản vừa tạo. Vui lòng thử lại!",
                                Toast.LENGTH_LONG).show();
                        return;
                    }
                    String userId = authResult.getUser().getUid();
                    saveUserToDatabase(userId, fullName, email, phone, isOwnerReg, requestedCourtName, requestedCourtAddress);
                })
                .addOnFailureListener(this, e -> {
                    setLoadingState(false);
                    Log.e(TAG, "Lỗi tạo tài khoản Firebase Auth", e);
                    String errorMsg = e.getMessage() != null ? e.getMessage() : "Không rõ nguyên nhân";
                    if (errorMsg.contains("already in use")) {
                        Toast.makeText(RegisterActivity.this,
                                "Email này đã được đăng ký! Vui lòng đăng nhập.",
                                Toast.LENGTH_LONG).show();
                    } else {
                        Toast.makeText(RegisterActivity.this,
                                "Đăng ký thất bại: " + errorMsg,
                                Toast.LENGTH_LONG).show();
                    }
                });
    }

    private void saveUserToDatabase(
            String userId,
            String fullName,
            String email,
            String phone,
            boolean isOwnerReg,
            String requestedCourtName,
            String requestedCourtAddress
    ) {
        HashMap<String, Object> userMap = new HashMap<>();
        userMap.put("_id", userId);
        userMap.put("fullName", fullName);
        userMap.put("email", email);
        userMap.put("phone", phone);
        userMap.put("role", isOwnerReg ? "OWNER" : "PLAYER");
        userMap.put("status", "ACTIVE");
        userMap.put("approvalStatus", isOwnerReg ? "PENDING" : "APPROVED");
        userMap.put("trustScore", 5.0);
        userMap.put("reputationScore", 5.0);
        userMap.put("reputationCount", 0);
        userMap.put("createdAt", System.currentTimeMillis());

        if (isOwnerReg) {
            userMap.put("requestedCourtName", requestedCourtName);
            if (!requestedCourtAddress.isEmpty()) {
                userMap.put("requestedCourtAddress", requestedCourtAddress);
            }
            userMap.put("ownerRequestedAt", System.currentTimeMillis());
        }

        mDatabase.child("users").child(userId).setValue(userMap)
                .addOnSuccessListener(aVoid -> {
                    setLoadingState(false);
                    mAuth.signOut();
                    String msg = isOwnerReg
                            ? "Đăng ký tài khoản Chủ sân thành công! Vui lòng chờ Admin phê duyệt."
                            : "Đăng ký tài khoản thành công!";
                    Toast.makeText(RegisterActivity.this, msg, Toast.LENGTH_LONG).show();
                    finish();
                })
                .addOnFailureListener(e -> {
                    setLoadingState(false);
                    Log.e(TAG, "Lỗi ghi dữ liệu users/" + userId + " lên Realtime Database", e);
                    String errorMsg = e.getMessage() != null ? e.getMessage() : "Không rõ nguyên nhân";
                    Toast.makeText(RegisterActivity.this,
                            "Lỗi lưu dữ liệu: " + errorMsg,
                            Toast.LENGTH_LONG).show();
                });
    }

    private void setLoadingState(boolean isLoading) {
        btnRegister.setEnabled(!isLoading);
        btnRegister.setText(isLoading ? "Đang tạo tài khoản..." : "ĐĂNG KÝ");
    }
}