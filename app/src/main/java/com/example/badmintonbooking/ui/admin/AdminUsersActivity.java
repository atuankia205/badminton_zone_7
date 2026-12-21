package com.example.badmintonbooking.ui.admin;

import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.example.badmintonbooking.R;
import com.example.badmintonbooking.viewmodel.BookingViewModel;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.ValueEventListener;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class AdminUsersActivity extends AppCompatActivity {

    private static class UserItem {
        String uid;
        String fullName;
        String email;
        String phone;
        String role;
        String status;
        String approvalStatus;
        String lockReason;
        double reputationScore;
        int reputationCount;
    }

    private TextView tvUsersCountSubtitle, tvUsersEmpty;
    private EditText etSearchUser;
    private MaterialButton btnRoleAll, btnRolePlayer, btnRoleOwner, btnRoleAdmin;
    private LinearLayout layoutUsersContainer;

    private final List<UserItem> allUsers = new ArrayList<>();
    private String selectedRoleFilter = "ALL";
    private String searchQuery = "";
    private String currentAdminUid = null;

    private DatabaseReference usersRef;
    private ValueEventListener usersListener;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_admin_users);

        View headerLayout = findViewById(R.id.headerLayout);
        if (headerLayout != null) {
            final int basePaddingTop = headerLayout.getPaddingTop();
            ViewCompat.setOnApplyWindowInsetsListener(headerLayout, (v, insets) -> {
                Insets statusBars = insets.getInsets(WindowInsetsCompat.Type.statusBars());
                v.setPadding(v.getPaddingLeft(), basePaddingTop + statusBars.top,
                        v.getPaddingRight(), v.getPaddingBottom());
                return insets;
            });
        }

        ImageView btnBack = findViewById(R.id.btnBack);
        if (btnBack != null) btnBack.setOnClickListener(v -> finish());

        FirebaseUser me = FirebaseAuth.getInstance().getCurrentUser();
        if (me != null) currentAdminUid = me.getUid();

        tvUsersCountSubtitle = findViewById(R.id.tvUsersCountSubtitle);
        tvUsersEmpty = findViewById(R.id.tvUsersEmpty);
        etSearchUser = findViewById(R.id.etSearchUser);
        btnRoleAll = findViewById(R.id.btnRoleAll);
        btnRolePlayer = findViewById(R.id.btnRolePlayer);
        btnRoleOwner = findViewById(R.id.btnRoleOwner);
        btnRoleAdmin = findViewById(R.id.btnRoleAdmin);
        layoutUsersContainer = findViewById(R.id.layoutUsersContainer);

        btnRoleAll.setOnClickListener(v -> setRoleFilter("ALL"));
        btnRolePlayer.setOnClickListener(v -> setRoleFilter("PLAYER"));
        btnRoleOwner.setOnClickListener(v -> setRoleFilter("OWNER"));
        btnRoleAdmin.setOnClickListener(v -> setRoleFilter("ADMIN"));
        updateFilterButtonsUI();

        etSearchUser.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                searchQuery = s != null ? s.toString().trim().toLowerCase(Locale.ROOT) : "";
                renderFilteredUsers();
            }
            @Override public void afterTextChanged(Editable s) {}
        });

        usersRef = FirebaseDatabase.getInstance(BookingViewModel.DATABASE_URL).getReference("users");
        listenUsersRealtime();
    }

    private void setRoleFilter(String role) {
        selectedRoleFilter = role;
        updateFilterButtonsUI();
        renderFilteredUsers();
    }

    private void updateFilterButtonsUI() {
        styleFilterButton(btnRoleAll, "ALL".equals(selectedRoleFilter));
        styleFilterButton(btnRolePlayer, "PLAYER".equals(selectedRoleFilter));
        styleFilterButton(btnRoleOwner, "OWNER".equals(selectedRoleFilter));
        styleFilterButton(btnRoleAdmin, "ADMIN".equals(selectedRoleFilter));
    }

    private void styleFilterButton(MaterialButton btn, boolean active) {
        if (btn == null) return;
        int primary = ContextCompat.getColor(this, R.color.brand_primary);
        int surface = ContextCompat.getColor(this, R.color.bg_surface);
        int textSecondary = ContextCompat.getColor(this, R.color.text_secondary);
        int border = ContextCompat.getColor(this, R.color.border_default);

        if (active) {
            btn.setBackgroundTintList(ColorStateList.valueOf(primary));
            btn.setTextColor(Color.WHITE);
            btn.setStrokeColor(ColorStateList.valueOf(primary));
        } else {
            btn.setBackgroundTintList(ColorStateList.valueOf(surface));
            btn.setTextColor(textSecondary);
            btn.setStrokeColor(ColorStateList.valueOf(border));
        }
    }

    private void listenUsersRealtime() {
        usersListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                allUsers.clear();
                for (DataSnapshot item : snapshot.getChildren()) {
                    UserItem u = new UserItem();
                    u.uid = item.getKey();
                    u.fullName = item.child("fullName").getValue(String.class);
                    u.email = item.child("email").getValue(String.class);
                    u.phone = item.child("phone").getValue(String.class);
                    u.role = item.child("role").getValue(String.class);
                    if (u.role == null || u.role.trim().isEmpty()) u.role = "PLAYER";
                    u.status = item.child("status").getValue(String.class);
                    if (u.status == null || u.status.trim().isEmpty()) u.status = "ACTIVE";
                    u.approvalStatus = item.child("approvalStatus").getValue(String.class);
                    u.lockReason = item.child("lockReason").getValue(String.class);

                    u.reputationScore = 5.0;
                    Object repObj = item.child("reputationScore").getValue();
                    if (repObj instanceof Number) {
                        u.reputationScore = ((Number) repObj).doubleValue();
                    } else {
                        Object trustObj = item.child("trustScore").getValue();
                        if (trustObj instanceof Number) {
                            u.reputationScore = ((Number) trustObj).doubleValue();
                        }
                    }
                    Object cntObj = item.child("reputationCount").getValue();
                    u.reputationCount = (cntObj instanceof Number) ? ((Number) cntObj).intValue() : 0;

                    allUsers.add(u);
                }
                renderFilteredUsers();
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                Toast.makeText(AdminUsersActivity.this,
                        "Lỗi tải danh sách tài khoản: " + error.getMessage(),
                        Toast.LENGTH_SHORT).show();
            }
        };
        usersRef.addValueEventListener(usersListener);
    }

    private void renderFilteredUsers() {
        layoutUsersContainer.removeAllViews();
        List<UserItem> filtered = new ArrayList<>();

        for (UserItem u : allUsers) {
            if (!"ALL".equals(selectedRoleFilter) && !selectedRoleFilter.equalsIgnoreCase(u.role)) {
                continue;
            }
            if (!searchQuery.isEmpty()) {
                String haystack = ((u.fullName != null ? u.fullName : "") + " "
                        + (u.email != null ? u.email : "") + " "
                        + (u.phone != null ? u.phone : "")).toLowerCase(Locale.ROOT);
                if (!haystack.contains(searchQuery)) continue;
            }
            filtered.add(u);
        }

        tvUsersCountSubtitle.setText("Hiển thị " + filtered.size() + " / " + allUsers.size() + " tài khoản");

        if (filtered.isEmpty()) {
            tvUsersEmpty.setVisibility(View.VISIBLE);
            return;
        }
        tvUsersEmpty.setVisibility(View.GONE);

        float d = getResources().getDisplayMetrics().density;
        for (UserItem u : filtered) {
            MaterialCardView card = new MaterialCardView(this);
            LinearLayout.LayoutParams cParams = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
            );
            cParams.bottomMargin = (int) (10 * d);
            card.setLayoutParams(cParams);
            card.setCardBackgroundColor(Color.WHITE);
            card.setRadius(12 * d);
            card.setCardElevation(2 * d);
            card.setStrokeColor(Color.parseColor("#E2E8F0"));
            card.setStrokeWidth((int) (1 * d));

            LinearLayout body = new LinearLayout(this);
            body.setOrientation(LinearLayout.VERTICAL);
            int pad = (int) (14 * d);
            body.setPadding(pad, pad, pad, pad);

            // Top row: Name + status badge
            LinearLayout topRow = new LinearLayout(this);
            topRow.setOrientation(LinearLayout.HORIZONTAL);
            topRow.setGravity(Gravity.CENTER_VERTICAL);

            TextView tvName = new TextView(this);
            tvName.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
            tvName.setText((u.fullName != null && !u.fullName.trim().isEmpty()) ? u.fullName : "(Chưa có tên)");
            tvName.setTextColor(Color.parseColor("#0F172A"));
            tvName.setTextSize(15);
            tvName.setTypeface(null, Typeface.BOLD);

            boolean isLocked = "LOCKED".equalsIgnoreCase(u.status);
            TextView tvStatus = new TextView(this);
            tvStatus.setText(isLocked ? "ĐÃ KHÓA" : "HOẠT ĐỘNG");
            tvStatus.setTextColor(Color.parseColor(isLocked ? "#DC2626" : "#15803D"));
            tvStatus.setBackgroundColor(Color.parseColor(isLocked ? "#FEE2E2" : "#DCFCE7"));
            tvStatus.setTextSize(11);
            tvStatus.setTypeface(null, Typeface.BOLD);
            tvStatus.setPadding((int) (8 * d), (int) (3 * d), (int) (8 * d), (int) (3 * d));

            topRow.addView(tvName);
            topRow.addView(tvStatus);
            body.addView(topRow);

            // Details
            StringBuilder info = new StringBuilder();
            info.append("Email: ").append(u.email != null ? u.email : "Chưa có");
            if (u.phone != null && !u.phone.trim().isEmpty()) {
                info.append("\nSĐT: ").append(u.phone.trim());
            }
            info.append("\nVai trò: ").append(u.role.toUpperCase(Locale.ROOT));
            if ("OWNER".equalsIgnoreCase(u.role) && u.approvalStatus != null) {
                info.append(" (").append(u.approvalStatus).append(")");
            }
            info.append(String.format(Locale.US, " • Uy tín: %.1f ★", u.reputationScore));
            if (u.reputationCount > 0) {
                info.append(" (").append(u.reputationCount).append(" lượt)");
            }
            if (isLocked && u.lockReason != null && !u.lockReason.trim().isEmpty()) {
                info.append("\nLý do khóa: ").append(u.lockReason.trim());
            }

            TextView tvInfo = new TextView(this);
            tvInfo.setText(info.toString());
            tvInfo.setTextColor(Color.parseColor("#475569"));
            tvInfo.setTextSize(13);
            LinearLayout.LayoutParams infoParams = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
            );
            infoParams.topMargin = (int) (6 * d);
            tvInfo.setLayoutParams(infoParams);
            body.addView(tvInfo);

            // Action button (không cho tự khóa chính tài khoản Admin đang đăng nhập)
            boolean isSelf = currentAdminUid != null && currentAdminUid.equals(u.uid);
            if (!isSelf) {
                MaterialButton btnToggleLock = new MaterialButton(
                        this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle);
                btnToggleLock.setText(isLocked ? "Mở khóa tài khoản" : "Khóa tài khoản");
                btnToggleLock.setAllCaps(false);
                btnToggleLock.setTextSize(13);
                btnToggleLock.setCornerRadius((int) (10 * d));
                if (isLocked) {
                    btnToggleLock.setTextColor(Color.parseColor("#15803D"));
                    btnToggleLock.setStrokeColorResource(R.color.brand_primary);
                } else {
                    btnToggleLock.setTextColor(Color.parseColor("#DC2626"));
                    btnToggleLock.setStrokeColorResource(R.color.status_error);
                }
                LinearLayout.LayoutParams btnParams = new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                );
                btnParams.topMargin = (int) (10 * d);
                btnToggleLock.setLayoutParams(btnParams);

                btnToggleLock.setOnClickListener(v -> {
                    if (isLocked) {
                        unlockUser(u);
                    } else {
                        showLockUserDialog(u);
                    }
                });
                body.addView(btnToggleLock);
            }

            card.addView(body);
            layoutUsersContainer.addView(card);
        }
    }

    private void showLockUserDialog(UserItem u) {
        final EditText edtReason = new EditText(this);
        edtReason.setHint("Nhập lý do khóa tài khoản (VD: Spam, vi phạm quy định...)");
        edtReason.setTextColor(Color.parseColor("#0F172A"));
        edtReason.setHintTextColor(Color.parseColor("#64748B"));
        edtReason.setBackgroundResource(R.drawable.bg_input_field);
        int pad = (int) (12 * getResources().getDisplayMetrics().density);
        edtReason.setPadding(pad, pad, pad, pad);

        LinearLayout container = new LinearLayout(this);
        container.setOrientation(LinearLayout.VERTICAL);
        int margin = (int) (18 * getResources().getDisplayMetrics().density);
        container.setPadding(margin, pad, margin, 0);
        container.addView(edtReason);

        new AlertDialog.Builder(this)
                .setTitle("Khóa tài khoản " + (u.email != null ? u.email : ""))
                .setMessage("Tài khoản bị khóa sẽ không thể đăng nhập vào ứng dụng cho đến khi được mở khóa.")
                .setView(container)
                .setPositiveButton("Xác nhận khóa", (dialog, which) -> {
                    String reason = edtReason.getText().toString().trim();
                    Map<String, Object> updates = new HashMap<>();
                    updates.put("status", "LOCKED");
                    updates.put("lockReason", reason.isEmpty() ? "Vi phạm chính sách sử dụng" : reason);
                    updates.put("lockedAt", System.currentTimeMillis());

                    usersRef.child(u.uid).updateChildren(updates)
                            .addOnSuccessListener(aVoid -> Toast.makeText(
                                    AdminUsersActivity.this,
                                    "Đã khóa tài khoản " + u.email,
                                    Toast.LENGTH_SHORT).show())
                            .addOnFailureListener(e -> Toast.makeText(
                                    AdminUsersActivity.this,
                                    "Lỗi khóa tài khoản: " + e.getMessage(),
                                    Toast.LENGTH_LONG).show());
                })
                .setNegativeButton("Hủy", null)
                .show();
    }

    private void unlockUser(UserItem u) {
        Map<String, Object> updates = new HashMap<>();
        updates.put("status", "ACTIVE");
        updates.put("lockReason", null);
        updates.put("lockedAt", null);

        usersRef.child(u.uid).updateChildren(updates)
                .addOnSuccessListener(aVoid -> Toast.makeText(
                        AdminUsersActivity.this,
                        "Đã mở khóa tài khoản " + u.email,
                        Toast.LENGTH_SHORT).show())
                .addOnFailureListener(e -> Toast.makeText(
                        AdminUsersActivity.this,
                        "Lỗi mở khóa: " + e.getMessage(),
                        Toast.LENGTH_LONG).show());
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (usersRef != null && usersListener != null) {
            usersRef.removeEventListener(usersListener);
        }
    }
}
