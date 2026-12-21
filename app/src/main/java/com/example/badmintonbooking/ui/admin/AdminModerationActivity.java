package com.example.badmintonbooking.ui.admin;

import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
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
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.ValueEventListener;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class AdminModerationActivity extends AppCompatActivity {

    private static class PostItem {
        String postId;
        String courtName;
        String authorName;
        String authorEmail;
        String date;
        String timeSlot;
        String levelRequired;
        String pricePerPerson;
        int currentPlayers;
        int maxPlayers;
        String approvalStatus;
    }

    private TextView tvSubtitle, tvEmpty;
    private MaterialButton btnAll, btnApproved, btnHidden;
    private LinearLayout layoutContainer;

    private final List<PostItem> allPosts = new ArrayList<>();
    private String currentFilter = "ALL";

    private DatabaseReference matchPostsRef;
    private ValueEventListener postsListener;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_admin_moderation);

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

        tvSubtitle = findViewById(R.id.tvModerationSubtitle);
        tvEmpty = findViewById(R.id.tvModerationEmpty);
        btnAll = findViewById(R.id.btnPostAll);
        btnApproved = findViewById(R.id.btnPostApproved);
        btnHidden = findViewById(R.id.btnPostHidden);
        layoutContainer = findViewById(R.id.layoutModerationContainer);

        btnAll.setOnClickListener(v -> setFilter("ALL"));
        btnApproved.setOnClickListener(v -> setFilter("APPROVED"));
        btnHidden.setOnClickListener(v -> setFilter("HIDDEN"));
        updateFilterButtonsUI();

        matchPostsRef = FirebaseDatabase.getInstance(BookingViewModel.DATABASE_URL).getReference("matchPosts");
        listenPostsRealtime();
    }

    private void setFilter(String filter) {
        currentFilter = filter;
        updateFilterButtonsUI();
        renderFilteredPosts();
    }

    private void updateFilterButtonsUI() {
        styleFilterButton(btnAll, "ALL".equals(currentFilter));
        styleFilterButton(btnApproved, "APPROVED".equals(currentFilter));
        styleFilterButton(btnHidden, "HIDDEN".equals(currentFilter));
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

    private void listenPostsRealtime() {
        postsListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                allPosts.clear();
                for (DataSnapshot item : snapshot.getChildren()) {
                    PostItem p = new PostItem();
                    p.postId = item.getKey();
                    p.courtName = item.child("courtName").getValue(String.class);
                    p.authorName = item.child("authorName").getValue(String.class);
                    p.authorEmail = item.child("authorEmail").getValue(String.class);
                    p.date = item.child("date").getValue(String.class);
                    p.timeSlot = item.child("timeSlot").getValue(String.class);
                    p.levelRequired = item.child("levelRequired").getValue(String.class);
                    p.pricePerPerson = item.child("pricePerPerson").getValue(String.class);

                    Object curObj = item.child("currentPlayers").getValue();
                    p.currentPlayers = (curObj instanceof Number) ? ((Number) curObj).intValue() : 1;
                    Object maxObj = item.child("maxPlayers").getValue();
                    p.maxPlayers = (maxObj instanceof Number) ? ((Number) maxObj).intValue() : 4;

                    String st = item.child("approvalStatus").getValue(String.class);
                    p.approvalStatus = (st != null && !st.trim().isEmpty()) ? st.trim() : "APPROVED";

                    allPosts.add(p);
                }
                Collections.sort(allPosts, (a, b) -> {
                    String idA = a.postId != null ? a.postId : "";
                    String idB = b.postId != null ? b.postId : "";
                    return idB.compareTo(idA);
                });
                renderFilteredPosts();
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                Toast.makeText(AdminModerationActivity.this,
                        "Lỗi tải bài đăng: " + error.getMessage(),
                        Toast.LENGTH_SHORT).show();
            }
        };
        matchPostsRef.addValueEventListener(postsListener);
    }

    private void renderFilteredPosts() {
        layoutContainer.removeAllViews();
        List<PostItem> filtered = new ArrayList<>();
        int hiddenCount = 0;

        for (PostItem p : allPosts) {
            boolean isHidden = "HIDDEN".equalsIgnoreCase(p.approvalStatus)
                    || "REJECTED".equalsIgnoreCase(p.approvalStatus);
            if (isHidden) hiddenCount++;

            if ("ALL".equals(currentFilter)) {
                filtered.add(p);
            } else if ("HIDDEN".equals(currentFilter) && isHidden) {
                filtered.add(p);
            } else if ("APPROVED".equals(currentFilter) && !isHidden) {
                filtered.add(p);
            }
        }

        tvSubtitle.setText("Tổng " + allPosts.size() + " bài đăng • Đang ẩn: " + hiddenCount);

        if (filtered.isEmpty()) {
            tvEmpty.setVisibility(View.VISIBLE);
            return;
        }
        tvEmpty.setVisibility(View.GONE);

        float d = getResources().getDisplayMetrics().density;

        for (PostItem p : filtered) {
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

            TextView tvTitle = new TextView(this);
            tvTitle.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
            tvTitle.setText(p.courtName != null ? p.courtName : "Bài ghép sân");
            tvTitle.setTextColor(Color.parseColor("#0F172A"));
            tvTitle.setTextSize(15);
            tvTitle.setTypeface(null, Typeface.BOLD);

            boolean isHidden = "HIDDEN".equalsIgnoreCase(p.approvalStatus)
                    || "REJECTED".equalsIgnoreCase(p.approvalStatus);
            TextView tvBadge = new TextView(this);
            tvBadge.setText(isHidden ? "ĐÃ ẨN" : "HIỂN THỊ");
            tvBadge.setTextColor(Color.parseColor(isHidden ? "#B45309" : "#15803D"));
            tvBadge.setBackgroundColor(Color.parseColor(isHidden ? "#FEF3C7" : "#DCFCE7"));
            tvBadge.setTextSize(11);
            tvBadge.setTypeface(null, Typeface.BOLD);
            tvBadge.setPadding((int) (8 * d), (int) (3 * d), (int) (8 * d), (int) (3 * d));

            topRow.addView(tvTitle);
            topRow.addView(tvBadge);
            body.addView(topRow);

            StringBuilder info = new StringBuilder();
            info.append("Người đăng: ").append(p.authorName != null ? p.authorName : "Ẩn danh");
            if (p.authorEmail != null && !p.authorEmail.trim().isEmpty()) {
                info.append(" (").append(p.authorEmail.trim()).append(")");
            }
            info.append("\nThời gian: ")
                    .append(p.date != null ? p.date : "")
                    .append(" • ")
                    .append(p.timeSlot != null ? p.timeSlot : "");
            info.append("\nTrình độ: ").append(p.levelRequired != null ? p.levelRequired : "Giao lưu")
                    .append(" • Slot: ").append(p.currentPlayers).append("/").append(p.maxPlayers);
            if (p.pricePerPerson != null && !p.pricePerPerson.trim().isEmpty()) {
                info.append(" • Phí: ").append(p.pricePerPerson.trim());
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

            LinearLayout actions = new LinearLayout(this);
            actions.setOrientation(LinearLayout.HORIZONTAL);
            LinearLayout.LayoutParams aParams = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
            );
            aParams.topMargin = (int) (10 * d);
            actions.setLayoutParams(aParams);

            MaterialButton btnToggleVisibility = new MaterialButton(
                    this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle);
            btnToggleVisibility.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
            btnToggleVisibility.setText(isHidden ? "Duyệt / Hiện lại" : "Ẩn bài đăng");
            btnToggleVisibility.setAllCaps(false);
            btnToggleVisibility.setTextSize(12);
            btnToggleVisibility.setCornerRadius((int) (10 * d));
            if (isHidden) {
                btnToggleVisibility.setTextColor(Color.parseColor("#15803D"));
                btnToggleVisibility.setStrokeColorResource(R.color.brand_primary);
                btnToggleVisibility.setOnClickListener(v -> updatePostStatus(p, "APPROVED"));
            } else {
                btnToggleVisibility.setTextColor(Color.parseColor("#B45309"));
                btnToggleVisibility.setStrokeColorResource(R.color.status_warning_text);
                btnToggleVisibility.setOnClickListener(v -> updatePostStatus(p, "HIDDEN"));
            }
            actions.addView(btnToggleVisibility);

            MaterialButton btnDelete = new MaterialButton(
                    this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle);
            LinearLayout.LayoutParams delParams = new LinearLayout.LayoutParams(
                    0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
            delParams.leftMargin = (int) (8 * d);
            btnDelete.setLayoutParams(delParams);
            btnDelete.setText("Xóa bài");
            btnDelete.setAllCaps(false);
            btnDelete.setTextSize(12);
            btnDelete.setTextColor(Color.parseColor("#DC2626"));
            btnDelete.setStrokeColorResource(R.color.status_error);
            btnDelete.setCornerRadius((int) (10 * d));
            btnDelete.setOnClickListener(v -> confirmDeletePost(p));
            actions.addView(btnDelete);

            body.addView(actions);
            card.addView(body);
            layoutContainer.addView(card);
        }
    }

    private void updatePostStatus(PostItem p, String newStatus) {
        if (p.postId == null) return;
        Map<String, Object> updates = new HashMap<>();
        updates.put("approvalStatus", newStatus);
        updates.put("moderatedAt", System.currentTimeMillis());

        matchPostsRef.child(p.postId).updateChildren(updates)
                .addOnSuccessListener(aVoid -> {
                    if ("HIDDEN".equals(newStatus)) {
                        AppDatabase.getDatabase(AdminModerationActivity.this).matchPostDao().deletePostById(p.postId);
                    }
                    String msg = "APPROVED".equals(newStatus)
                            ? "Đã duyệt hiển thị bài đăng!"
                            : "Đã ẩn bài đăng khỏi danh sách người chơi!";
                    Toast.makeText(AdminModerationActivity.this, msg, Toast.LENGTH_SHORT).show();
                })
                .addOnFailureListener(e -> Toast.makeText(
                        AdminModerationActivity.this,
                        "Lỗi cập nhật bài đăng: " + e.getMessage(),
                        Toast.LENGTH_LONG).show());
    }

    private void confirmDeletePost(PostItem p) {
        if (p.postId == null) return;
        new AlertDialog.Builder(this)
                .setTitle("Xóa bài đăng ghép sân")
                .setMessage("Bạn có chắc chắn muốn xóa vĩnh viễn bài đăng tại \""
                        + (p.courtName != null ? p.courtName : p.postId) + "\"?")
                .setPositiveButton("Xóa vĩnh viễn", (dialog, which) ->
                        matchPostsRef.child(p.postId).removeValue()
                                .addOnSuccessListener(aVoid -> {
                                    AppDatabase.getDatabase(AdminModerationActivity.this)
                                            .matchPostDao().deletePostById(p.postId);
                                    Toast.makeText(AdminModerationActivity.this,
                                            "Đã xóa bài đăng khỏi hệ thống!",
                                            Toast.LENGTH_SHORT).show();
                                })
                                .addOnFailureListener(e -> Toast.makeText(
                                        AdminModerationActivity.this,
                                        "Lỗi xóa bài đăng: " + e.getMessage(),
                                        Toast.LENGTH_LONG).show()))
                .setNegativeButton("Hủy", null)
                .show();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (matchPostsRef != null && postsListener != null) {
            matchPostsRef.removeEventListener(postsListener);
        }
    }
}
