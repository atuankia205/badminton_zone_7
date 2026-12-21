package com.example.badmintonbooking.ui;

import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.os.Bundle;
import android.text.InputType;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;

import com.example.badmintonbooking.R;
import com.example.badmintonbooking.ui.admin.AdminDashboardActivity;
import com.example.badmintonbooking.ui.owner.ManageCourtsActivity;
import com.example.badmintonbooking.ui.owner.ManageTimeSlotsActivity;
import com.example.badmintonbooking.ui.owner.OwnerDashboardActivity;
import com.google.android.material.bottomnavigation.BottomNavigationView;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.firebase.auth.AuthCredential;
import com.google.firebase.auth.EmailAuthProvider;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.database.*;

import java.util.Locale;

public class ProfileActivity extends AppCompatActivity {

    private static final String DATABASE_URL =
            "https://badminton-booking-9e3a2-default-rtdb.asia-southeast1.firebasedatabase.app/";

    private TextView tvProfileName, tvProfileEmail, tvProfileTrustScore;
    private MaterialCardView cardLichSu, cardEditProfile, cardChangePassword;
    private MaterialButton btnSignOut;
    private DatabaseReference userRef;
    private ValueEventListener userListener;
    private FirebaseUser currentUser;
    private LinearLayout layoutOwnerSection, layoutAdminSection;
    private MaterialCardView cardDuyetDon, cardQuanLySan, cardKiemDuyetBai;

    private String currentCourtId = null;
    private String currentCourtName = null;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_profile);

        tvProfileName = findViewById(R.id.tvProfileName);
        tvProfileEmail = findViewById(R.id.tvProfileEmail);
        tvProfileTrustScore = findViewById(R.id.tvProfileTrustScore);
        cardLichSu = findViewById(R.id.cardLichSu);
        cardEditProfile = findViewById(R.id.cardEditProfile);
        cardChangePassword = findViewById(R.id.cardChangePassword);
        layoutOwnerSection = findViewById(R.id.layoutOwnerSection);
        layoutAdminSection = findViewById(R.id.layoutAdminSection);
        cardDuyetDon = findViewById(R.id.cardDuyetDon);
        cardQuanLySan = findViewById(R.id.cardQuanLySan);
        cardKiemDuyetBai = findViewById(R.id.cardKiemDuyetBai);
        btnSignOut = findViewById(R.id.btnSignOut);

        if (cardDuyetDon != null) {
            cardDuyetDon.setOnClickListener(v -> startActivity(new Intent(this, QuanLyDonActivity.class)));
        }

        if (cardQuanLySan != null) {
            cardQuanLySan.setOnClickListener(v -> {
                Intent intent = new Intent(ProfileActivity.this, ManageCourtsActivity.class);
                if (currentCourtId != null && !currentCourtId.isEmpty()) {
                    intent.putExtra("COURT_ID", currentCourtId);
                }
                if (currentCourtName != null && !currentCourtName.isEmpty()) {
                    intent.putExtra("COURT_NAME", currentCourtName);
                }
                startActivity(intent);
            });
        }

        MaterialCardView cardQuanLyKhungGio = findViewById(R.id.cardQuanLyKhungGio);
        MaterialCardView cardOwnerDashboard = findViewById(R.id.cardOwnerDashboard);

        if (cardQuanLyKhungGio != null) {
            cardQuanLyKhungGio.setOnClickListener(v ->
                    startActivity(new Intent(ProfileActivity.this, ManageTimeSlotsActivity.class)));
        }

        if (cardOwnerDashboard != null) {
            cardOwnerDashboard.setOnClickListener(v ->
                    startActivity(new Intent(ProfileActivity.this, OwnerDashboardActivity.class)));
        }

        if (cardKiemDuyetBai != null) {
            cardKiemDuyetBai.setOnClickListener(v ->
                    startActivity(new Intent(ProfileActivity.this, AdminDashboardActivity.class)));
        }

        cardLichSu.setOnClickListener(v -> startActivity(new Intent(ProfileActivity.this, HistoryActivity.class)));
        cardEditProfile.setOnClickListener(v -> showEditNameDialog());
        if (cardChangePassword != null) {
            cardChangePassword.setOnClickListener(v -> showChangePasswordDialog());
        }

        setupBottomNavigation();
    }

    @Override
    protected void onResume() {
        super.onResume();
        updateUIByAuthState();
    }

    private void updateUIByAuthState() {
        detachUserListener();
        currentUser = FirebaseAuth.getInstance().getCurrentUser();

        if (currentUser == null) {
            currentCourtId = null;
            currentCourtName = null;
            userRef = null;

            tvProfileName.setText("Khách");
            tvProfileEmail.setText("Đăng nhập để đặt sân và quản lý đơn");
            tvProfileTrustScore.setVisibility(View.GONE);
            cardLichSu.setVisibility(View.GONE);
            cardEditProfile.setVisibility(View.GONE);
            if (cardChangePassword != null) cardChangePassword.setVisibility(View.GONE);
            if (layoutOwnerSection != null) layoutOwnerSection.setVisibility(View.GONE);
            if (layoutAdminSection != null) layoutAdminSection.setVisibility(View.GONE);

            if (btnSignOut != null) {
                btnSignOut.setText("Đăng nhập / Đăng ký");
                btnSignOut.setTextColor(ContextCompat.getColor(this, R.color.text_on_primary));
                btnSignOut.setBackgroundTintList(
                        ColorStateList.valueOf(ContextCompat.getColor(this, R.color.brand_primary)));
                btnSignOut.setOnClickListener(v ->
                        startActivity(new Intent(ProfileActivity.this, LoginActivity.class)));
            }
            return;
        }

        // Trạng thái đã đăng nhập
        tvProfileEmail.setText(currentUser.getEmail());
        tvProfileTrustScore.setVisibility(View.VISIBLE);
        cardLichSu.setVisibility(View.VISIBLE);
        cardEditProfile.setVisibility(View.VISIBLE);
        if (cardChangePassword != null) cardChangePassword.setVisibility(View.VISIBLE);
        if (layoutOwnerSection != null) layoutOwnerSection.setVisibility(View.GONE);
        if (layoutAdminSection != null) layoutAdminSection.setVisibility(View.GONE);

        if (btnSignOut != null) {
            btnSignOut.setText("Đăng xuất");
            btnSignOut.setTextColor(ContextCompat.getColor(this, R.color.text_on_primary));
            btnSignOut.setBackgroundTintList(
                    ColorStateList.valueOf(ContextCompat.getColor(this, R.color.status_error)));
            btnSignOut.setOnClickListener(v -> {
                detachUserListener();
                currentCourtId = null;
                currentCourtName = null;
                FirebaseAuth.getInstance().signOut();
                Intent intent = new Intent(ProfileActivity.this, LoginActivity.class);
                intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
                startActivity(intent);
                finish();
            });
        }

        userRef = FirebaseDatabase.getInstance(DATABASE_URL)
                .getReference("users")
                .child(currentUser.getUid());
        loadCurrentUserData();
    }

    private void detachUserListener() {
        if (userRef != null && userListener != null) {
            userRef.removeEventListener(userListener);
            userListener = null;
        }
    }

    private void setupBottomNavigation() {
        BottomNavigationView bottomNav = findViewById(R.id.bottomNavigationView);
        if (bottomNav == null) return;

        bottomNav.setSelectedItemId(R.id.nav_profile);

        bottomNav.setOnItemSelectedListener(item -> {
            int itemId = item.getItemId();

            if (itemId == R.id.nav_profile) {
                return true;
            }

            Intent intent = null;
            if (itemId == R.id.nav_home) {
                intent = new Intent(ProfileActivity.this, MainActivity.class);
            } else if (itemId == R.id.nav_booking) {
                intent = new Intent(ProfileActivity.this, MapActivity.class);
            } else if (itemId == R.id.nav_match) {
                intent = new Intent(ProfileActivity.this, MatchListActivity.class);
            }

            if (intent != null) {
                intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
                startActivity(intent);
                overridePendingTransition(0, 0);
                finish();
                return true;
            }
            return false;
        });
    }

    private void loadCurrentUserData() {
        if (userRef == null) return;

        userListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                if (!snapshot.exists()) return;

                String role = snapshot.child("role").getValue(String.class);

                if ("OWNER".equalsIgnoreCase(role)) {
                    String cName = snapshot.child("courtName").getValue(String.class);
                    if (cName == null || cName.isEmpty()) {
                        cName = snapshot.child("managedCourtName").getValue(String.class);
                    }
                    currentCourtName = (cName != null && !cName.isEmpty()) ? cName : null;

                    String cId = snapshot.child("courtId").getValue(String.class);
                    if (cId == null || cId.isEmpty()) {
                        cId = snapshot.child("managedCourtId").getValue(String.class);
                    }
                    currentCourtId = (cId != null && !cId.isEmpty()) ? cId : null;

                    if (currentCourtId != null) {
                        String displayCourt = currentCourtName != null ? currentCourtName : currentCourtId;
                        tvProfileTrustScore.setText("CHỦ SÂN: " + displayCourt + " 🏆");
                    } else {
                        tvProfileTrustScore.setText("CHỦ SÂN: Chưa thiết lập sân");
                    }
                    if (layoutOwnerSection != null) layoutOwnerSection.setVisibility(View.VISIBLE);
                    if (layoutAdminSection != null) layoutAdminSection.setVisibility(View.GONE);

                } else if ("ADMIN".equalsIgnoreCase(role)) {
                    tvProfileTrustScore.setText("Vai trò: QUẢN TRỊ VIÊN 🛡️");
                    if (layoutAdminSection != null) layoutAdminSection.setVisibility(View.VISIBLE);
                    if (layoutOwnerSection != null) layoutOwnerSection.setVisibility(View.GONE);
                } else {
                    double repScore = 5.0;
                    Object repObj = snapshot.child("reputationScore").getValue();
                    if (repObj instanceof Number) {
                        repScore = ((Number) repObj).doubleValue();
                    } else {
                        Object trustObj = snapshot.child("trustScore").getValue();
                        if (trustObj instanceof Number) {
                            repScore = ((Number) trustObj).doubleValue();
                        }
                    }
                    int repCount = 0;
                    Object cntObj = snapshot.child("reputationCount").getValue();
                    if (cntObj instanceof Number) {
                        repCount = ((Number) cntObj).intValue();
                    }
                    String scoreLabel = String.format(Locale.getDefault(), "%.1f", repScore);
                    if (repCount > 0) {
                        tvProfileTrustScore.setText("Uy tín: " + scoreLabel + " ⭐ (" + repCount + " lượt)");
                    } else {
                        tvProfileTrustScore.setText("Uy tín: " + scoreLabel + " ⭐ • NGƯỜI CHƠI 🏸");
                    }
                    if (layoutOwnerSection != null) layoutOwnerSection.setVisibility(View.GONE);
                    if (layoutAdminSection != null) layoutAdminSection.setVisibility(View.GONE);
                }

                // 2. Lấy họ tên
                String fullName = snapshot.child("fullName").getValue(String.class);
                if (fullName != null && !fullName.isEmpty()) {
                    tvProfileName.setText(fullName);
                } else {
                    String email = currentUser != null ? currentUser.getEmail() : null;
                    tvProfileName.setText(email != null ? email.split("@")[0] : "Người chơi");
                }
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                Toast.makeText(ProfileActivity.this, "Lỗi tải dữ liệu: " + error.getMessage(), Toast.LENGTH_SHORT).show();
            }
        };

        userRef.addValueEventListener(userListener);
    }

    private void showEditNameDialog() {
        EditText edtNewName = new EditText(this);
        edtNewName.setHint("Nhập họ và tên mới");
        edtNewName.setText(tvProfileName.getText());

        new AlertDialog.Builder(this)
                .setTitle("Sửa thông tin cá nhân")
                .setView(edtNewName)
                .setPositiveButton("Lưu", (dialog, which) -> {
                    String newName = edtNewName.getText().toString().trim();
                    if (!newName.isEmpty() && userRef != null) {
                        userRef.child("fullName").setValue(newName);
                        Toast.makeText(this, "Đã cập nhật họ tên!", Toast.LENGTH_SHORT).show();
                    }
                })
                .setNegativeButton("Hủy", null)
                .show();
    }

    private void showChangePasswordDialog() {
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null || user.getEmail() == null) {
            Toast.makeText(this, "Vui lòng đăng nhập để đổi mật khẩu!", Toast.LENGTH_SHORT).show();
            return;
        }

        float density = getResources().getDisplayMetrics().density;
        int padH = (int) (20 * density);
        int padV = (int) (12 * density);
        int fieldPad = (int) (14 * density);
        int marginBottom = (int) (12 * density);

        LinearLayout container = new LinearLayout(this);
        container.setOrientation(LinearLayout.VERTICAL);
        container.setPadding(padH, padV, padH, 0);

        EditText etOldPass = createPasswordField("Mật khẩu hiện tại", fieldPad, marginBottom);
        EditText etNewPass = createPasswordField("Mật khẩu mới (ít nhất 6 ký tự)", fieldPad, marginBottom);
        EditText etConfirmPass = createPasswordField("Xác nhận mật khẩu mới", fieldPad, 0);

        container.addView(etOldPass);
        container.addView(etNewPass);
        container.addView(etConfirmPass);

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("Đổi mật khẩu")
                .setView(container)
                .setPositiveButton("Cập nhật", null)
                .setNegativeButton("Hủy", null)
                .create();

        dialog.setOnShowListener(d -> {
            android.widget.Button btnOk = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
            btnOk.setOnClickListener(v -> {
                String oldPass = etOldPass.getText().toString().trim();
                String newPass = etNewPass.getText().toString().trim();
                String confirmPass = etConfirmPass.getText().toString().trim();

                if (oldPass.isEmpty() || newPass.isEmpty() || confirmPass.isEmpty()) {
                    Toast.makeText(ProfileActivity.this, "Vui lòng nhập đầy đủ các trường mật khẩu!", Toast.LENGTH_SHORT).show();
                    return;
                }
                if (newPass.length() < 6) {
                    Toast.makeText(ProfileActivity.this, "Mật khẩu mới phải từ 6 ký tự trở lên!", Toast.LENGTH_SHORT).show();
                    return;
                }
                if (!newPass.equals(confirmPass)) {
                    Toast.makeText(ProfileActivity.this, "Xác nhận mật khẩu mới không khớp!", Toast.LENGTH_SHORT).show();
                    return;
                }
                if (oldPass.equals(newPass)) {
                    Toast.makeText(ProfileActivity.this, "Mật khẩu mới phải khác mật khẩu hiện tại!", Toast.LENGTH_SHORT).show();
                    return;
                }

                btnOk.setEnabled(false);
                btnOk.setText("Đang xử lý...");

                AuthCredential credential = EmailAuthProvider.getCredential(user.getEmail(), oldPass);
                user.reauthenticate(credential)
                        .addOnSuccessListener(aVoid -> user.updatePassword(newPass)
                                .addOnSuccessListener(uVoid -> {
                                    if (userRef != null) {
                                        userRef.child("passwordUpdatedAt").setValue(System.currentTimeMillis());
                                    }
                                    Toast.makeText(ProfileActivity.this, "Đổi mật khẩu thành công!", Toast.LENGTH_SHORT).show();
                                    dialog.dismiss();
                                })
                                .addOnFailureListener(e -> {
                                    btnOk.setEnabled(true);
                                    btnOk.setText("Cập nhật");
                                    Toast.makeText(ProfileActivity.this,
                                            "Lỗi cập nhật mật khẩu: " + e.getMessage(),
                                            Toast.LENGTH_LONG).show();
                                }))
                        .addOnFailureListener(e -> {
                            btnOk.setEnabled(true);
                            btnOk.setText("Cập nhật");
                            Toast.makeText(ProfileActivity.this,
                                    "Mật khẩu hiện tại không đúng!",
                                    Toast.LENGTH_LONG).show();
                        });
            });
        });

        dialog.show();
    }

    private EditText createPasswordField(String hint, int padding, int marginBottom) {
        EditText et = new EditText(this);
        et.setHint(hint);
        et.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        et.setTextColor(Color.parseColor("#0F172A"));
        et.setHintTextColor(Color.parseColor("#64748B"));
        et.setTextSize(14);
        et.setBackgroundResource(R.drawable.bg_input_field);
        et.setPadding(padding, padding, padding, padding);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
        );
        params.bottomMargin = marginBottom;
        et.setLayoutParams(params);
        return et;
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        detachUserListener();
    }
}