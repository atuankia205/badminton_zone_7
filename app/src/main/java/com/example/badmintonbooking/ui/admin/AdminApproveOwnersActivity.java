package com.example.badmintonbooking.ui.admin;

import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Bundle;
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
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.ValueEventListener;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class AdminApproveOwnersActivity extends AppCompatActivity {

    private static class OwnerApplication {
        String uid;
        String fullName;
        String email;
        String phone;
        String requestedCourtName;
        String requestedCourtAddress;
        String approvalStatus;
        String rejectReason;
        long requestedAt;
    }

    private TextView tvSubtitle, tvEmpty;
    private MaterialButton btnPending, btnApproved, btnRejected;
    private LinearLayout layoutContainer;

    private final List<OwnerApplication> allOwners = new ArrayList<>();
    private String currentFilter = "PENDING";

    private DatabaseReference usersRef;
    private ValueEventListener usersListener;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_admin_approve_owners);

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

        tvSubtitle = findViewById(R.id.tvApproveOwnersSubtitle);
        tvEmpty = findViewById(R.id.tvApproveOwnersEmpty);
        btnPending = findViewById(R.id.btnOwnerPending);
        btnApproved = findViewById(R.id.btnOwnerApproved);
        btnRejected = findViewById(R.id.btnOwnerRejected);
        layoutContainer = findViewById(R.id.layoutApproveOwnersContainer);

        btnPending.setOnClickListener(v -> setFilter("PENDING"));
        btnApproved.setOnClickListener(v -> setFilter("APPROVED"));
        btnRejected.setOnClickListener(v -> setFilter("REJECTED"));
        updateFilterButtonsUI();

        usersRef = FirebaseDatabase.getInstance(BookingViewModel.DATABASE_URL).getReference("users");
        listenOwnersRealtime();
    }

    private void setFilter(String filter) {
        currentFilter = filter;
        updateFilterButtonsUI();
        renderFilteredOwners();
    }

    private void updateFilterButtonsUI() {
        styleFilterButton(btnPending, "PENDING".equals(currentFilter));
        styleFilterButton(btnApproved, "APPROVED".equals(currentFilter));
        styleFilterButton(btnRejected, "REJECTED".equals(currentFilter));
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

    private void listenOwnersRealtime() {
        usersListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                allOwners.clear();
                for (DataSnapshot item : snapshot.getChildren()) {
                    String role = item.child("role").getValue(String.class);
                    if (!"OWNER".equalsIgnoreCase(role)) continue;

                    OwnerApplication app = new OwnerApplication();
                    app.uid = item.getKey();
                    app.fullName = item.child("fullName").getValue(String.class);
                    app.email = item.child("email").getValue(String.class);
                    app.phone = item.child("phone").getValue(String.class);
                    app.requestedCourtName = item.child("requestedCourtName").getValue(String.class);
                    if (app.requestedCourtName == null || app.requestedCourtName.trim().isEmpty()) {
                        app.requestedCourtName = item.child("courtName").getValue(String.class);
                    }
                    app.requestedCourtAddress = item.child("requestedCourtAddress").getValue(String.class);
                    if (app.requestedCourtAddress == null || app.requestedCourtAddress.trim().isEmpty()) {
                        app.requestedCourtAddress = item.child("courtAddress").getValue(String.class);
                    }
                    String apSt = item.child("approvalStatus").getValue(String.class);
                    // Tài khoản owner cũ chưa có trường approvalStatus mặc định là APPROVED
                    app.approvalStatus = (apSt != null && !apSt.trim().isEmpty()) ? apSt.trim() : "APPROVED";
                    app.rejectReason = item.child("rejectReason").getValue(String.class);
                    Object tsObj = item.child("ownerRequestedAt").getValue();
                    app.requestedAt = (tsObj instanceof Number) ? ((Number) tsObj).longValue() : 0L;

                    allOwners.add(app);
                }
                renderFilteredOwners();
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                Toast.makeText(AdminApproveOwnersActivity.this,
                        "Lỗi tải danh sách Chủ sân: " + error.getMessage(),
                        Toast.LENGTH_SHORT).show();
            }
        };
        usersRef.addValueEventListener(usersListener);
    }

    private void renderFilteredOwners() {
        layoutContainer.removeAllViews();
        List<OwnerApplication> filtered = new ArrayList<>();
        int pendingCount = 0;

        for (OwnerApplication app : allOwners) {
            if ("PENDING".equalsIgnoreCase(app.approvalStatus)) pendingCount++;
            if (currentFilter.equalsIgnoreCase(app.approvalStatus)) {
                filtered.add(app);
            }
        }

        tvSubtitle.setText(pendingCount + " hồ sơ chờ duyệt • Tổng " + allOwners.size() + " Chủ sân");

        if (filtered.isEmpty()) {
            tvEmpty.setVisibility(View.VISIBLE);
            return;
        }
        tvEmpty.setVisibility(View.GONE);

        float d = getResources().getDisplayMetrics().density;
        SimpleDateFormat sdf = new SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault());

        for (OwnerApplication app : filtered) {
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

            LinearLayout topRow = new LinearLayout(this);
            topRow.setOrientation(LinearLayout.HORIZONTAL);
            topRow.setGravity(Gravity.CENTER_VERTICAL);

            TextView tvName = new TextView(this);
            tvName.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
            tvName.setText((app.fullName != null && !app.fullName.trim().isEmpty()) ? app.fullName : "Chủ sân mới");
            tvName.setTextColor(Color.parseColor("#0F172A"));
            tvName.setTextSize(15);
            tvName.setTypeface(null, Typeface.BOLD);

            TextView tvBadge = new TextView(this);
            if ("APPROVED".equalsIgnoreCase(app.approvalStatus)) {
                tvBadge.setText("ĐÃ DUYỆT");
                tvBadge.setTextColor(Color.parseColor("#15803D"));
                tvBadge.setBackgroundColor(Color.parseColor("#DCFCE7"));
            } else if ("REJECTED".equalsIgnoreCase(app.approvalStatus)) {
                tvBadge.setText("ĐÃ TỪ CHỐI");
                tvBadge.setTextColor(Color.parseColor("#DC2626"));
                tvBadge.setBackgroundColor(Color.parseColor("#FEE2E2"));
            } else {
                tvBadge.setText("CHỜ DUYỆT");
                tvBadge.setTextColor(Color.parseColor("#B45309"));
                tvBadge.setBackgroundColor(Color.parseColor("#FEF3C7"));
            }
            tvBadge.setTextSize(11);
            tvBadge.setTypeface(null, Typeface.BOLD);
            tvBadge.setPadding((int) (8 * d), (int) (3 * d), (int) (8 * d), (int) (3 * d));

            topRow.addView(tvName);
            topRow.addView(tvBadge);
            body.addView(topRow);

            StringBuilder info = new StringBuilder();
            info.append("Email: ").append(app.email != null ? app.email : "Chưa có");
            if (app.phone != null && !app.phone.trim().isEmpty()) {
                info.append("\nSĐT: ").append(app.phone.trim());
            }
            if (app.requestedCourtName != null && !app.requestedCourtName.trim().isEmpty()) {
                info.append("\nCụm sân dự kiến: ").append(app.requestedCourtName.trim());
            }
            if (app.requestedCourtAddress != null && !app.requestedCourtAddress.trim().isEmpty()) {
                info.append("\nĐịa chỉ: ").append(app.requestedCourtAddress.trim());
            }
            if (app.requestedAt > 0) {
                info.append("\nNgày đăng ký: ").append(sdf.format(new Date(app.requestedAt)));
            }
            if ("REJECTED".equalsIgnoreCase(app.approvalStatus)
                    && app.rejectReason != null && !app.rejectReason.trim().isEmpty()) {
                info.append("\nLý do từ chối: ").append(app.rejectReason.trim());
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

            if (!"APPROVED".equalsIgnoreCase(app.approvalStatus)) {
                LinearLayout actions = new LinearLayout(this);
                actions.setOrientation(LinearLayout.HORIZONTAL);
                LinearLayout.LayoutParams aParams = new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                );
                aParams.topMargin = (int) (10 * d);
                actions.setLayoutParams(aParams);

                MaterialButton btnApprove = new MaterialButton(this);
                btnApprove.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
                btnApprove.setText("Phê duyệt");
                btnApprove.setAllCaps(false);
                btnApprove.setTextColor(Color.WHITE);
                btnApprove.setBackgroundTintList(ColorStateList.valueOf(ContextCompat.getColor(this, R.color.brand_primary)));
                btnApprove.setCornerRadius((int) (10 * d));
                btnApprove.setOnClickListener(v -> approveOwner(app));
                actions.addView(btnApprove);

                if ("PENDING".equalsIgnoreCase(app.approvalStatus)) {
                    MaterialButton btnReject = new MaterialButton(
                            this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle);
                    LinearLayout.LayoutParams rParams = new LinearLayout.LayoutParams(
                            0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
                    rParams.leftMargin = (int) (8 * d);
                    btnReject.setLayoutParams(rParams);
                    btnReject.setText("Từ chối");
                    btnReject.setAllCaps(false);
                    btnReject.setTextColor(Color.parseColor("#DC2626"));
                    btnReject.setStrokeColorResource(R.color.status_error);
                    btnReject.setCornerRadius((int) (10 * d));
                    btnReject.setOnClickListener(v -> showRejectDialog(app));
                    actions.addView(btnReject);
                }

                body.addView(actions);
            }

            card.addView(body);
            layoutContainer.addView(card);
        }
    }

    private void approveOwner(OwnerApplication app) {
        Map<String, Object> updates = new HashMap<>();
        updates.put("approvalStatus", "APPROVED");
        updates.put("status", "ACTIVE");
        updates.put("approvedAt", System.currentTimeMillis());
        updates.put("rejectReason", null);

        usersRef.child(app.uid).updateChildren(updates)
                .addOnSuccessListener(aVoid -> Toast.makeText(
                        AdminApproveOwnersActivity.this,
                        "Đã phê duyệt tài khoản Chủ sân " + app.email,
                        Toast.LENGTH_SHORT).show())
                .addOnFailureListener(e -> Toast.makeText(
                        AdminApproveOwnersActivity.this,
                        "Lỗi phê duyệt: " + e.getMessage(),
                        Toast.LENGTH_LONG).show());
    }

    private void showRejectDialog(OwnerApplication app) {
        final EditText edtReason = new EditText(this);
        edtReason.setHint("Nhập lý do từ chối hồ sơ...");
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
                .setTitle("Từ chối Chủ sân " + (app.email != null ? app.email : ""))
                .setView(container)
                .setPositiveButton("Xác nhận từ chối", (dialog, which) -> {
                    String reason = edtReason.getText().toString().trim();
                    Map<String, Object> updates = new HashMap<>();
                    updates.put("approvalStatus", "REJECTED");
                    updates.put("rejectReason", reason.isEmpty() ? "Hồ sơ chưa đạt yêu cầu" : reason);
                    updates.put("rejectedAt", System.currentTimeMillis());

                    usersRef.child(app.uid).updateChildren(updates)
                            .addOnSuccessListener(aVoid -> Toast.makeText(
                                    AdminApproveOwnersActivity.this,
                                    "Đã từ chối hồ sơ Chủ sân!",
                                    Toast.LENGTH_SHORT).show())
                            .addOnFailureListener(e -> Toast.makeText(
                                    AdminApproveOwnersActivity.this,
                                    "Lỗi từ chối: " + e.getMessage(),
                                    Toast.LENGTH_LONG).show());
                })
                .setNegativeButton("Hủy", null)
                .show();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (usersRef != null && usersListener != null) {
            usersRef.removeEventListener(usersListener);
        }
    }
}
