package com.example.badmintonbooking.ui.admin;

import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.CheckBox;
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
import com.example.badmintonbooking.post.AppDatabase;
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

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class AdminReportsActivity extends AppCompatActivity {

    private static class ReportItem {
        String reportId;
        String reporterEmail;
        String targetType;
        String targetId;
        String targetName;
        String reason;
        String description;
        String status;
        String resolutionNote;
        long createdAt;
    }

    private TextView tvSubtitle, tvEmpty;
    private MaterialButton btnPending, btnResolved, btnDismissed, btnAll;
    private LinearLayout layoutContainer;

    private final List<ReportItem> allReports = new ArrayList<>();
    private String currentFilter = "PENDING";

    private DatabaseReference rootRef, reportsRef;
    private ValueEventListener reportsListener;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_admin_reports);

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

        tvSubtitle = findViewById(R.id.tvReportsSubtitle);
        tvEmpty = findViewById(R.id.tvReportsEmpty);
        btnPending = findViewById(R.id.btnReportPending);
        btnResolved = findViewById(R.id.btnReportResolved);
        btnDismissed = findViewById(R.id.btnReportDismissed);
        btnAll = findViewById(R.id.btnReportAll);
        layoutContainer = findViewById(R.id.layoutReportsContainer);

        btnPending.setOnClickListener(v -> setFilter("PENDING"));
        btnResolved.setOnClickListener(v -> setFilter("RESOLVED"));
        btnDismissed.setOnClickListener(v -> setFilter("DISMISSED"));
        btnAll.setOnClickListener(v -> setFilter("ALL"));
        updateFilterButtonsUI();

        rootRef = FirebaseDatabase.getInstance(BookingViewModel.DATABASE_URL).getReference();
        reportsRef = rootRef.child("violationReports");
        listenReportsRealtime();
    }

    private void setFilter(String filter) {
        currentFilter = filter;
        updateFilterButtonsUI();
        renderFilteredReports();
    }

    private void updateFilterButtonsUI() {
        styleFilterButton(btnPending, "PENDING".equals(currentFilter));
        styleFilterButton(btnResolved, "RESOLVED".equals(currentFilter));
        styleFilterButton(btnDismissed, "DISMISSED".equals(currentFilter));
        styleFilterButton(btnAll, "ALL".equals(currentFilter));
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

    private void listenReportsRealtime() {
        reportsListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                allReports.clear();
                for (DataSnapshot item : snapshot.getChildren()) {
                    ReportItem r = new ReportItem();
                    r.reportId = item.getKey();
                    r.reporterEmail = item.child("reporterEmail").getValue(String.class);
                    r.targetType = item.child("targetType").getValue(String.class);
                    r.targetId = item.child("targetId").getValue(String.class);
                    r.targetName = item.child("targetName").getValue(String.class);
                    r.reason = item.child("reason").getValue(String.class);
                    r.description = item.child("description").getValue(String.class);
                    String st = item.child("status").getValue(String.class);
                    r.status = (st != null && !st.trim().isEmpty()) ? st.trim() : "PENDING";
                    r.resolutionNote = item.child("resolutionNote").getValue(String.class);
                    Object tsObj = item.child("createdAt").getValue();
                    r.createdAt = (tsObj instanceof Number) ? ((Number) tsObj).longValue() : 0L;

                    allReports.add(r);
                }
                Collections.sort(allReports, (a, b) -> Long.compare(b.createdAt, a.createdAt));
                renderFilteredReports();
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                Toast.makeText(AdminReportsActivity.this,
                        "Lỗi tải báo cáo vi phạm: " + error.getMessage(),
                        Toast.LENGTH_SHORT).show();
            }
        };
        reportsRef.addValueEventListener(reportsListener);
    }

    private void renderFilteredReports() {
        layoutContainer.removeAllViews();
        List<ReportItem> filtered = new ArrayList<>();
        int pendingCount = 0;

        for (ReportItem r : allReports) {
            if ("PENDING".equalsIgnoreCase(r.status)) pendingCount++;
            if ("ALL".equals(currentFilter) || currentFilter.equalsIgnoreCase(r.status)) {
                filtered.add(r);
            }
        }

        tvSubtitle.setText(pendingCount + " báo cáo chờ xử lý • Tổng " + allReports.size() + " báo cáo");

        if (filtered.isEmpty()) {
            tvEmpty.setVisibility(View.VISIBLE);
            return;
        }
        tvEmpty.setVisibility(View.GONE);

        float d = getResources().getDisplayMetrics().density;
        SimpleDateFormat sdf = new SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault());

        for (ReportItem r : filtered) {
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

            // Top row: Target type + Status badge
            LinearLayout topRow = new LinearLayout(this);
            topRow.setOrientation(LinearLayout.HORIZONTAL);
            topRow.setGravity(Gravity.CENTER_VERTICAL);

            String typeLabel = "COURT".equalsIgnoreCase(r.targetType) ? "Báo cáo Cụm sân" : "Báo cáo Bài ghép sân";
            TextView tvTitle = new TextView(this);
            tvTitle.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
            tvTitle.setText(typeLabel + ": " + (r.targetName != null && !r.targetName.isEmpty() ? r.targetName : r.targetId));
            tvTitle.setTextColor(Color.parseColor("#0F172A"));
            tvTitle.setTextSize(14);
            tvTitle.setTypeface(null, Typeface.BOLD);

            TextView tvBadge = new TextView(this);
            if ("RESOLVED".equalsIgnoreCase(r.status)) {
                tvBadge.setText("ĐÃ XỬ LÝ");
                tvBadge.setTextColor(Color.parseColor("#15803D"));
                tvBadge.setBackgroundColor(Color.parseColor("#DCFCE7"));
            } else if ("DISMISSED".equalsIgnoreCase(r.status)) {
                tvBadge.setText("ĐÃ BÁC BỎ");
                tvBadge.setTextColor(Color.parseColor("#64748B"));
                tvBadge.setBackgroundColor(Color.parseColor("#F1F5F9"));
            } else {
                tvBadge.setText("CHỜ XỬ LÝ");
                tvBadge.setTextColor(Color.parseColor("#DC2626"));
                tvBadge.setBackgroundColor(Color.parseColor("#FEE2E2"));
            }
            tvBadge.setTextSize(11);
            tvBadge.setTypeface(null, Typeface.BOLD);
            tvBadge.setPadding((int) (8 * d), (int) (3 * d), (int) (8 * d), (int) (3 * d));

            topRow.addView(tvTitle);
            topRow.addView(tvBadge);
            body.addView(topRow);

            StringBuilder info = new StringBuilder();
            info.append("Lý do: ").append(r.reason != null ? r.reason : "Chưa nêu rõ");
            if (r.description != null && !r.description.trim().isEmpty()) {
                info.append("\nChi tiết: ").append(r.description.trim());
            }
            info.append("\nNgười báo cáo: ").append(r.reporterEmail != null ? r.reporterEmail : "Ẩn danh");
            if (r.createdAt > 0) {
                info.append("\nThời gian: ").append(sdf.format(new Date(r.createdAt)));
            }
            if (r.resolutionNote != null && !r.resolutionNote.trim().isEmpty()) {
                info.append("\nKết quả xử lý: ").append(r.resolutionNote.trim());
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

            if ("PENDING".equalsIgnoreCase(r.status)) {
                LinearLayout actions = new LinearLayout(this);
                actions.setOrientation(LinearLayout.HORIZONTAL);
                LinearLayout.LayoutParams aParams = new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                );
                aParams.topMargin = (int) (10 * d);
                actions.setLayoutParams(aParams);

                MaterialButton btnResolve = new MaterialButton(this);
                btnResolve.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
                btnResolve.setText("Xử lý vi phạm");
                btnResolve.setAllCaps(false);
                btnResolve.setTextColor(Color.WHITE);
                btnResolve.setBackgroundTintList(ColorStateList.valueOf(ContextCompat.getColor(this, R.color.brand_primary)));
                btnResolve.setCornerRadius((int) (10 * d));
                btnResolve.setOnClickListener(v -> showResolveDialog(r));
                actions.addView(btnResolve);

                MaterialButton btnDismiss = new MaterialButton(
                        this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle);
                LinearLayout.LayoutParams disParams = new LinearLayout.LayoutParams(
                        0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
                disParams.leftMargin = (int) (8 * d);
                btnDismiss.setLayoutParams(disParams);
                btnDismiss.setText("Bác bỏ");
                btnDismiss.setAllCaps(false);
                btnDismiss.setTextColor(Color.parseColor("#64748B"));
                btnDismiss.setStrokeColorResource(R.color.border_default);
                btnDismiss.setCornerRadius((int) (10 * d));
                btnDismiss.setOnClickListener(v -> showDismissDialog(r));
                actions.addView(btnDismiss);

                body.addView(actions);
            }

            card.addView(body);
            layoutContainer.addView(card);
        }
    }

    private void showResolveDialog(ReportItem r) {
        float d = getResources().getDisplayMetrics().density;
        int pad = (int) (12 * d);
        int margin = (int) (18 * d);

        LinearLayout container = new LinearLayout(this);
        container.setOrientation(LinearLayout.VERTICAL);
        container.setPadding(margin, pad, margin, 0);

        final CheckBox cbHidePost = new CheckBox(this);
        boolean isPostReport = "POST".equalsIgnoreCase(r.targetType)
                && r.targetId != null && !r.targetId.trim().isEmpty();
        if (isPostReport) {
            cbHidePost.setText("Đồng thời ẩn bài đăng bị báo cáo");
            cbHidePost.setTextColor(Color.parseColor("#0F172A"));
            cbHidePost.setChecked(true);
            container.addView(cbHidePost);
        }

        final EditText edtNote = new EditText(this);
        edtNote.setHint("Ghi chú xử lý (VD: Đã ẩn bài vi phạm & cảnh cáo người đăng)");
        edtNote.setTextColor(Color.parseColor("#0F172A"));
        edtNote.setHintTextColor(Color.parseColor("#64748B"));
        edtNote.setBackgroundResource(R.drawable.bg_input_field);
        edtNote.setPadding(pad, pad, pad, pad);
        LinearLayout.LayoutParams etParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
        );
        etParams.topMargin = (int) (8 * d);
        edtNote.setLayoutParams(etParams);
        container.addView(edtNote);

        new AlertDialog.Builder(this)
                .setTitle("Xử lý báo cáo vi phạm")
                .setView(container)
                .setPositiveButton("Đánh dấu đã xử lý", (dialog, which) -> {
                    String note = edtNote.getText().toString().trim();
                    if (note.isEmpty()) {
                        note = (isPostReport && cbHidePost.isChecked())
                                ? "Đã xác minh vi phạm và ẩn bài đăng"
                                : "Đã xác minh và cảnh cáo đối tượng vi phạm";
                    }

                    FirebaseUser admin = FirebaseAuth.getInstance().getCurrentUser();
                    Map<String, Object> updates = new HashMap<>();
                    updates.put("status", "RESOLVED");
                    updates.put("resolutionNote", note);
                    updates.put("resolvedAt", System.currentTimeMillis());
                    updates.put("resolvedBy", admin != null && admin.getEmail() != null ? admin.getEmail() : "ADMIN");

                    reportsRef.child(r.reportId).updateChildren(updates)
                            .addOnSuccessListener(aVoid -> {
                                if (isPostReport && cbHidePost.isChecked()) {
                                    rootRef.child("matchPosts").child(r.targetId.trim())
                                            .child("approvalStatus").setValue("HIDDEN");
                                    AppDatabase.getDatabase(AdminReportsActivity.this)
                                            .matchPostDao().deletePostById(r.targetId.trim());
                                }
                                Toast.makeText(AdminReportsActivity.this,
                                        "Đã xử lý báo cáo vi phạm!",
                                        Toast.LENGTH_SHORT).show();
                            })
                            .addOnFailureListener(e -> Toast.makeText(
                                    AdminReportsActivity.this,
                                    "Lỗi xử lý báo cáo: " + e.getMessage(),
                                    Toast.LENGTH_LONG).show());
                })
                .setNegativeButton("Hủy", null)
                .show();
    }

    private void showDismissDialog(ReportItem r) {
        final EditText edtNote = new EditText(this);
        edtNote.setHint("Lý do bác bỏ (VD: Không đủ căn cứ vi phạm)");
        edtNote.setTextColor(Color.parseColor("#0F172A"));
        edtNote.setHintTextColor(Color.parseColor("#64748B"));
        edtNote.setBackgroundResource(R.drawable.bg_input_field);
        int pad = (int) (12 * getResources().getDisplayMetrics().density);
        edtNote.setPadding(pad, pad, pad, pad);

        LinearLayout container = new LinearLayout(this);
        container.setOrientation(LinearLayout.VERTICAL);
        int margin = (int) (18 * getResources().getDisplayMetrics().density);
        container.setPadding(margin, pad, margin, 0);
        container.addView(edtNote);

        new AlertDialog.Builder(this)
                .setTitle("Bác bỏ báo cáo")
                .setView(container)
                .setPositiveButton("Xác nhận bác bỏ", (dialog, which) -> {
                    String note = edtNote.getText().toString().trim();
                    FirebaseUser admin = FirebaseAuth.getInstance().getCurrentUser();
                    Map<String, Object> updates = new HashMap<>();
                    updates.put("status", "DISMISSED");
                    updates.put("resolutionNote", note.isEmpty() ? "Không phát hiện vi phạm" : note);
                    updates.put("resolvedAt", System.currentTimeMillis());
                    updates.put("resolvedBy", admin != null && admin.getEmail() != null ? admin.getEmail() : "ADMIN");

                    reportsRef.child(r.reportId).updateChildren(updates)
                            .addOnSuccessListener(aVoid -> Toast.makeText(
                                    AdminReportsActivity.this,
                                    "Đã bác bỏ báo cáo!",
                                    Toast.LENGTH_SHORT).show())
                            .addOnFailureListener(e -> Toast.makeText(
                                    AdminReportsActivity.this,
                                    "Lỗi bác bỏ: " + e.getMessage(),
                                    Toast.LENGTH_LONG).show());
                })
                .setNegativeButton("Hủy", null)
                .show();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (reportsRef != null && reportsListener != null) {
            reportsRef.removeEventListener(reportsListener);
        }
    }
}
