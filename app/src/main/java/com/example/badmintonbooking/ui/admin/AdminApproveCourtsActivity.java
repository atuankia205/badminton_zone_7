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

import java.text.DecimalFormat;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class AdminApproveCourtsActivity extends AppCompatActivity {

    private static class CourtProposal {
        String courtId;
        String courtName;
        String address;
        int totalCourts;
        double normalPrice;
        double peakPrice;
        String ownerId;
        String ownerEmail;
        String approvalStatus;
        String rejectReason;
    }

    private TextView tvSubtitle, tvEmpty;
    private MaterialButton btnPending, btnApproved, btnRejected;
    private LinearLayout layoutContainer;

    private final List<CourtProposal> allCourts = new ArrayList<>();
    private String currentFilter = "PENDING";

    private DatabaseReference rootRef, courtsRef;
    private ValueEventListener courtsListener;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_admin_approve_courts);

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

        tvSubtitle = findViewById(R.id.tvApproveCourtsSubtitle);
        tvEmpty = findViewById(R.id.tvApproveCourtsEmpty);
        btnPending = findViewById(R.id.btnCourtPending);
        btnApproved = findViewById(R.id.btnCourtApproved);
        btnRejected = findViewById(R.id.btnCourtRejected);
        layoutContainer = findViewById(R.id.layoutApproveCourtsContainer);

        btnPending.setOnClickListener(v -> setFilter("PENDING"));
        btnApproved.setOnClickListener(v -> setFilter("APPROVED"));
        btnRejected.setOnClickListener(v -> setFilter("REJECTED"));
        updateFilterButtonsUI();

        rootRef = FirebaseDatabase.getInstance(BookingViewModel.DATABASE_URL).getReference();
        courtsRef = rootRef.child("courts");
        listenCourtsRealtime();
    }

    private void setFilter(String filter) {
        currentFilter = filter;
        updateFilterButtonsUI();
        renderFilteredCourts();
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

    private void listenCourtsRealtime() {
        courtsListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                allCourts.clear();
                for (DataSnapshot item : snapshot.getChildren()) {
                    CourtProposal cp = new CourtProposal();
                    cp.courtId = item.getKey();
                    cp.courtName = item.child("courtName").getValue(String.class);
                    cp.address = item.child("address").getValue(String.class);
                    cp.ownerId = item.child("ownerId").getValue(String.class);
                    cp.ownerEmail = item.child("ownerEmail").getValue(String.class);
                    cp.rejectReason = item.child("rejectReason").getValue(String.class);

                    Object cntObj = item.child("totalCourts").getValue();
                    cp.totalCourts = (cntObj instanceof Number) ? ((Number) cntObj).intValue() : 4;

                    Object nObj = item.child("normalPrice").getValue();
                    Object pObj = item.child("price").getValue();
                    if (nObj instanceof Number) cp.normalPrice = ((Number) nObj).doubleValue();
                    else if (pObj instanceof Number) cp.normalPrice = ((Number) pObj).doubleValue();

                    Object peakObj = item.child("peakPrice").getValue();
                    cp.peakPrice = (peakObj instanceof Number) ? ((Number) peakObj).doubleValue() : 0;

                    String apSt = item.child("approvalStatus").getValue(String.class);
                    // Các sân cũ chưa có trường approvalStatus mặc định coi là APPROVED
                    cp.approvalStatus = (apSt != null && !apSt.trim().isEmpty()) ? apSt.trim() : "APPROVED";

                    allCourts.add(cp);
                }
                renderFilteredCourts();
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                Toast.makeText(AdminApproveCourtsActivity.this,
                        "Lỗi tải danh sách cụm sân: " + error.getMessage(),
                        Toast.LENGTH_SHORT).show();
            }
        };
        courtsRef.addValueEventListener(courtsListener);
    }

    private void renderFilteredCourts() {
        layoutContainer.removeAllViews();
        List<CourtProposal> filtered = new ArrayList<>();
        int pendingCount = 0;

        for (CourtProposal cp : allCourts) {
            if ("PENDING".equalsIgnoreCase(cp.approvalStatus)) pendingCount++;
            if (currentFilter.equalsIgnoreCase(cp.approvalStatus)) {
                filtered.add(cp);
            }
        }

        tvSubtitle.setText(pendingCount + " cụm sân chờ duyệt • Tổng " + allCourts.size() + " cụm sân");

        if (filtered.isEmpty()) {
            tvEmpty.setVisibility(View.VISIBLE);
            return;
        }
        tvEmpty.setVisibility(View.GONE);

        float d = getResources().getDisplayMetrics().density;
        DecimalFormat df = new DecimalFormat("###,###,###");

        for (CourtProposal cp : filtered) {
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
            tvName.setText((cp.courtName != null && !cp.courtName.trim().isEmpty()) ? cp.courtName : cp.courtId);
            tvName.setTextColor(Color.parseColor("#0F172A"));
            tvName.setTextSize(15);
            tvName.setTypeface(null, Typeface.BOLD);

            TextView tvBadge = new TextView(this);
            if ("APPROVED".equalsIgnoreCase(cp.approvalStatus)) {
                tvBadge.setText("ĐÃ DUYỆT");
                tvBadge.setTextColor(Color.parseColor("#15803D"));
                tvBadge.setBackgroundColor(Color.parseColor("#DCFCE7"));
            } else if ("REJECTED".equalsIgnoreCase(cp.approvalStatus)) {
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
            info.append("Mã sân: ").append(cp.courtId);
            if (cp.address != null && !cp.address.trim().isEmpty()) {
                info.append("\nĐịa chỉ: ").append(cp.address.trim());
            }
            info.append("\nSố sân con: ").append(cp.totalCourts)
                    .append(" • Giá thường: ").append(df.format(cp.normalPrice)).append("đ/h");
            if (cp.peakPrice > 0) {
                info.append(" • Cao điểm: ").append(df.format(cp.peakPrice)).append("đ/h");
            }
            if (cp.ownerEmail != null && !cp.ownerEmail.trim().isEmpty()) {
                info.append("\nChủ sân: ").append(cp.ownerEmail.trim());
            }
            if ("REJECTED".equalsIgnoreCase(cp.approvalStatus)
                    && cp.rejectReason != null && !cp.rejectReason.trim().isEmpty()) {
                info.append("\nLý do từ chối: ").append(cp.rejectReason.trim());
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

            if (!"APPROVED".equalsIgnoreCase(cp.approvalStatus)) {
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
                btnApprove.setOnClickListener(v -> approveCourt(cp));
                actions.addView(btnApprove);

                if ("PENDING".equalsIgnoreCase(cp.approvalStatus)) {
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
                    btnReject.setOnClickListener(v -> showRejectCourtDialog(cp));
                    actions.addView(btnReject);
                }

                body.addView(actions);
            }

            card.addView(body);
            layoutContainer.addView(card);
        }
    }

    private void approveCourt(CourtProposal cp) {
        Map<String, Object> updates = new HashMap<>();
        updates.put("approvalStatus", "APPROVED");
        updates.put("approvedAt", System.currentTimeMillis());
        updates.put("rejectReason", null);

        courtsRef.child(cp.courtId).updateChildren(updates)
                .addOnSuccessListener(aVoid -> {
                    // Nếu Chủ sân đề xuất chưa gắn courtId chính -> tự gắn sân vừa duyệt cho họ
                    if (cp.ownerId != null && !cp.ownerId.trim().isEmpty()) {
                        DatabaseReference ownerRef = rootRef.child("users").child(cp.ownerId.trim());
                        ownerRef.addListenerForSingleValueEvent(new ValueEventListener() {
                            @Override
                            public void onDataChange(@NonNull DataSnapshot snapshot) {
                                if (!snapshot.exists()) return;
                                String existingCourtId = snapshot.child("courtId").getValue(String.class);
                                if (existingCourtId == null || existingCourtId.trim().isEmpty()) {
                                    Map<String, Object> ownerUpdate = new HashMap<>();
                                    ownerUpdate.put("courtId", cp.courtId);
                                    if (cp.courtName != null) ownerUpdate.put("courtName", cp.courtName);
                                    if (cp.address != null) ownerUpdate.put("courtAddress", cp.address);
                                    ownerUpdate.put("totalCourts", cp.totalCourts);
                                    ownerUpdate.put("courtPrice", cp.normalPrice);
                                    ownerRef.updateChildren(ownerUpdate);
                                }
                            }

                            @Override
                            public void onCancelled(@NonNull DatabaseError error) {}
                        });
                    }

                    Toast.makeText(AdminApproveCourtsActivity.this,
                            "Đã phê duyệt cụm sân \"" + cp.courtName + "\"! Sân sẽ hiển thị ngay cho Người chơi.",
                            Toast.LENGTH_LONG).show();
                })
                .addOnFailureListener(e -> Toast.makeText(
                        AdminApproveCourtsActivity.this,
                        "Lỗi phê duyệt sân: " + e.getMessage(),
                        Toast.LENGTH_LONG).show());
    }

    private void showRejectCourtDialog(CourtProposal cp) {
        final EditText edtReason = new EditText(this);
        edtReason.setHint("Nhập lý do từ chối cụm sân...");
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
                .setTitle("Từ chối cụm sân " + (cp.courtName != null ? cp.courtName : cp.courtId))
                .setView(container)
                .setPositiveButton("Xác nhận từ chối", (dialog, which) -> {
                    String reason = edtReason.getText().toString().trim();
                    Map<String, Object> updates = new HashMap<>();
                    updates.put("approvalStatus", "REJECTED");
                    updates.put("rejectReason", reason.isEmpty() ? "Thông tin cụm sân chưa hợp lệ" : reason);
                    updates.put("rejectedAt", System.currentTimeMillis());

                    courtsRef.child(cp.courtId).updateChildren(updates)
                            .addOnSuccessListener(aVoid -> Toast.makeText(
                                    AdminApproveCourtsActivity.this,
                                    "Đã từ chối đề xuất cụm sân!",
                                    Toast.LENGTH_SHORT).show())
                            .addOnFailureListener(e -> Toast.makeText(
                                    AdminApproveCourtsActivity.this,
                                    "Lỗi từ chối: " + e.getMessage(),
                                    Toast.LENGTH_LONG).show());
                })
                .setNegativeButton("Hủy", null)
                .show();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (courtsRef != null && courtsListener != null) {
            courtsRef.removeEventListener(courtsListener);
        }
    }
}
