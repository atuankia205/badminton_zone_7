package com.example.badmintonbooking.ui.owner;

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

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class OwnerReviewsActivity extends AppCompatActivity {

    private static class ReviewEntry {
        String courtId;
        String courtName;
        String reviewId;
        String userEmail;
        double rating;
        String comment;
        long createdAt;
        String ownerReply;
    }

    private TextView tvReviewsCourtSubtitle, tvAvgRating, tvAvgStars, tvTotalReviewsCount, tvReviewsEmpty;
    private LinearLayout layoutReviewsContainer;

    private DatabaseReference rootRef, reviewsRef;
    private ValueEventListener reviewsListener;

    // courtId -> courtName
    private final Map<String, String> ownedCourts = new LinkedHashMap<>();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_owner_reviews);

        View headerLayout = findViewById(R.id.headerLayout);
        if (headerLayout != null) {
            final int basePaddingTop = headerLayout.getPaddingTop();
            ViewCompat.setOnApplyWindowInsetsListener(headerLayout, (v, insets) -> {
                Insets statusBars = insets.getInsets(WindowInsetsCompat.Type.statusBars());
                v.setPadding(
                        v.getPaddingLeft(),
                        basePaddingTop + statusBars.top,
                        v.getPaddingRight(),
                        v.getPaddingBottom()
                );
                return insets;
            });
        }

        ImageView btnBack = findViewById(R.id.btnBack);
        if (btnBack != null) btnBack.setOnClickListener(v -> finish());

        tvReviewsCourtSubtitle = findViewById(R.id.tvReviewsCourtSubtitle);
        tvAvgRating = findViewById(R.id.tvAvgRating);
        tvAvgStars = findViewById(R.id.tvAvgStars);
        tvTotalReviewsCount = findViewById(R.id.tvTotalReviewsCount);
        tvReviewsEmpty = findViewById(R.id.tvReviewsEmpty);
        layoutReviewsContainer = findViewById(R.id.layoutReviewsContainer);

        rootRef = FirebaseDatabase.getInstance(BookingViewModel.DATABASE_URL).getReference();
        reviewsRef = rootRef.child("reviews");

        loadOwnerCourtsThenReviews();
    }

    private void loadOwnerCourtsThenReviews() {
        FirebaseUser currentUser = FirebaseAuth.getInstance().getCurrentUser();
        if (currentUser == null) {
            Toast.makeText(this, "Vui lòng đăng nhập tài khoản Chủ sân!", Toast.LENGTH_SHORT).show();
            finish();
            return;
        }

        final String uid = currentUser.getUid();
        final String email = currentUser.getEmail();

        rootRef.child("users").child(uid).addListenerForSingleValueEvent(new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot userSnap) {
                ownedCourts.clear();

                String cId = userSnap.child("courtId").getValue(String.class);
                if (cId == null || cId.trim().isEmpty()) {
                    cId = userSnap.child("managedCourtId").getValue(String.class);
                }
                String cName = userSnap.child("courtName").getValue(String.class);
                if (cName == null || cName.trim().isEmpty()) {
                    cName = userSnap.child("managedCourtName").getValue(String.class);
                }

                if (cId != null && !cId.trim().isEmpty()) {
                    ownedCourts.put(cId.trim(), (cName != null && !cName.trim().isEmpty()) ? cName.trim() : cId.trim());
                }

                rootRef.child("courts").addListenerForSingleValueEvent(new ValueEventListener() {
                    @Override
                    public void onDataChange(@NonNull DataSnapshot courtsSnap) {
                        for (DataSnapshot cSnap : courtsSnap.getChildren()) {
                            String key = cSnap.getKey();
                            if (key == null) continue;
                            String cOwnerId = cSnap.child("ownerId").getValue(String.class);
                            String cOwnerEmail = cSnap.child("ownerEmail").getValue(String.class);
                            boolean isMine = ownedCourts.containsKey(key)
                                    || (cOwnerId != null && cOwnerId.equals(uid))
                                    || (email != null && cOwnerEmail != null && cOwnerEmail.equalsIgnoreCase(email));
                            if (isMine) {
                                String dbName = cSnap.child("courtName").getValue(String.class);
                                ownedCourts.put(key, (dbName != null && !dbName.trim().isEmpty()) ? dbName.trim() : key);
                            }
                        }

                        if (ownedCourts.isEmpty()) {
                            tvReviewsCourtSubtitle.setText("Chưa thiết lập cụm sân");
                            tvReviewsEmpty.setText("Bạn chưa gắn cụm sân nào để xem đánh giá.");
                            tvReviewsEmpty.setVisibility(View.VISIBLE);
                            return;
                        }

                        String firstName = ownedCourts.values().iterator().next();
                        tvReviewsCourtSubtitle.setText(firstName
                                + (ownedCourts.size() > 1 ? " (+" + (ownedCourts.size() - 1) + " sân)" : ""));
                        listenReviewsRealtime();
                    }

                    @Override
                    public void onCancelled(@NonNull DatabaseError error) {
                        listenReviewsRealtime();
                    }
                });
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                Toast.makeText(OwnerReviewsActivity.this, "Lỗi tải thông tin chủ sân!", Toast.LENGTH_SHORT).show();
            }
        });
    }

    private void listenReviewsRealtime() {
        if (reviewsListener != null) {
            reviewsRef.removeEventListener(reviewsListener);
        }

        reviewsListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                List<ReviewEntry> entries = new ArrayList<>();
                double totalStars = 0.0;

                for (Map.Entry<String, String> courtEntry : ownedCourts.entrySet()) {
                    String courtId = courtEntry.getKey();
                    String courtName = courtEntry.getValue();

                    DataSnapshot courtRevSnap = snapshot.child(courtId);
                    if (!courtRevSnap.exists()) continue;

                    for (DataSnapshot rev : courtRevSnap.getChildren()) {
                        ReviewEntry e = new ReviewEntry();
                        e.courtId = courtId;
                        e.courtName = courtName;
                        e.reviewId = rev.getKey();
                        e.userEmail = rev.child("userEmail").getValue(String.class);
                        if (e.userEmail == null || e.userEmail.trim().isEmpty()) {
                            e.userEmail = "Người chơi ẩn danh";
                        }

                        Object rObj = rev.child("rating").getValue();
                        e.rating = (rObj instanceof Number) ? ((Number) rObj).doubleValue() : 5.0;
                        totalStars += e.rating;

                        e.comment = rev.child("comment").getValue(String.class);
                        if (e.comment == null || e.comment.trim().isEmpty()) {
                            e.comment = "(Không có nhận xét chi tiết)";
                        }

                        Object tsObj = rev.child("createdAt").getValue();
                        e.createdAt = (tsObj instanceof Number) ? ((Number) tsObj).longValue() : 0L;

                        e.ownerReply = rev.child("ownerReply").getValue(String.class);
                        entries.add(e);
                    }
                }

                // Mới nhất lên đầu
                Collections.sort(entries, (a, b) -> Long.compare(b.createdAt, a.createdAt));

                int count = entries.size();
                double avg = count > 0 ? Math.round((totalStars / count) * 10.0) / 10.0 : 0.0;
                tvAvgRating.setText(String.format(Locale.US, "%.1f", avg));
                tvAvgStars.setText(buildStarsString(avg));
                tvTotalReviewsCount.setText(count + " lượt đánh giá");

                renderReviews(entries);
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                Toast.makeText(OwnerReviewsActivity.this,
                        "Lỗi tải đánh giá: " + error.getMessage(),
                        Toast.LENGTH_SHORT).show();
            }
        };

        reviewsRef.addValueEventListener(reviewsListener);
    }

    private String buildStarsString(double rating) {
        int full = (int) Math.round(rating);
        StringBuilder sb = new StringBuilder();
        for (int i = 1; i <= 5; i++) {
            sb.append(i <= full ? "★" : "☆");
        }
        return sb.toString();
    }

    private void renderReviews(List<ReviewEntry> entries) {
        layoutReviewsContainer.removeAllViews();

        if (entries.isEmpty()) {
            tvReviewsEmpty.setVisibility(View.VISIBLE);
            return;
        }
        tvReviewsEmpty.setVisibility(View.GONE);

        float d = getResources().getDisplayMetrics().density;
        SimpleDateFormat sdf = new SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault());

        for (ReviewEntry entry : entries) {
            MaterialCardView card = new MaterialCardView(this);
            LinearLayout.LayoutParams cardParams = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
            );
            cardParams.bottomMargin = (int) (10 * d);
            card.setLayoutParams(cardParams);
            card.setCardBackgroundColor(Color.WHITE);
            card.setRadius(12 * d);
            card.setCardElevation(2 * d);
            card.setStrokeColor(Color.parseColor("#E2E8F0"));
            card.setStrokeWidth((int) (1 * d));

            LinearLayout body = new LinearLayout(this);
            body.setOrientation(LinearLayout.VERTICAL);
            int pad = (int) (14 * d);
            body.setPadding(pad, pad, pad, pad);

            // Header row: user email + star badge
            LinearLayout topRow = new LinearLayout(this);
            topRow.setOrientation(LinearLayout.HORIZONTAL);
            topRow.setGravity(Gravity.CENTER_VERTICAL);

            TextView tvUser = new TextView(this);
            tvUser.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
            tvUser.setText(entry.userEmail);
            tvUser.setTextColor(Color.parseColor("#0F172A"));
            tvUser.setTextSize(14);
            tvUser.setTypeface(null, Typeface.BOLD);

            TextView tvStarBadge = new TextView(this);
            tvStarBadge.setText(String.format(Locale.US, "★ %.1f", entry.rating));
            tvStarBadge.setTextColor(Color.parseColor("#B45309"));
            tvStarBadge.setBackgroundColor(Color.parseColor("#FEF3C7"));
            tvStarBadge.setTextSize(12);
            tvStarBadge.setTypeface(null, Typeface.BOLD);
            tvStarBadge.setPadding((int) (8 * d), (int) (3 * d), (int) (8 * d), (int) (3 * d));

            topRow.addView(tvUser);
            topRow.addView(tvStarBadge);
            body.addView(topRow);

            // Meta: court name + date
            TextView tvMeta = new TextView(this);
            String dateLabel = entry.createdAt > 0 ? sdf.format(new Date(entry.createdAt)) : "Mới đây";
            tvMeta.setText(entry.courtName + " • " + dateLabel);
            tvMeta.setTextColor(Color.parseColor("#64748B"));
            tvMeta.setTextSize(12);
            LinearLayout.LayoutParams metaParams = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
            );
            metaParams.topMargin = (int) (3 * d);
            tvMeta.setLayoutParams(metaParams);
            body.addView(tvMeta);

            // Comment
            TextView tvComment = new TextView(this);
            tvComment.setText(entry.comment);
            tvComment.setTextColor(Color.parseColor("#1E293B"));
            tvComment.setTextSize(14);
            LinearLayout.LayoutParams cmtParams = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
            );
            cmtParams.topMargin = (int) (8 * d);
            tvComment.setLayoutParams(cmtParams);
            body.addView(tvComment);

            // Existing owner reply
            if (entry.ownerReply != null && !entry.ownerReply.trim().isEmpty()) {
                TextView tvReply = new TextView(this);
                tvReply.setText("Phản hồi của Chủ sân:\n" + entry.ownerReply.trim());
                tvReply.setTextColor(Color.parseColor("#166534"));
                tvReply.setBackgroundColor(Color.parseColor("#F0FDF4"));
                tvReply.setTextSize(13);
                int rPad = (int) (10 * d);
                tvReply.setPadding(rPad, rPad, rPad, rPad);
                LinearLayout.LayoutParams repParams = new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                );
                repParams.topMargin = (int) (10 * d);
                tvReply.setLayoutParams(repParams);
                body.addView(tvReply);
            }

            // Reply button
            MaterialButton btnReply = new MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle);
            btnReply.setText((entry.ownerReply != null && !entry.ownerReply.trim().isEmpty())
                    ? "Sửa phản hồi" : "Phản hồi khách hàng");
            btnReply.setAllCaps(false);
            btnReply.setTextSize(12);
            btnReply.setTextColor(Color.parseColor("#15803D"));
            btnReply.setStrokeColorResource(R.color.brand_primary);
            btnReply.setCornerRadius((int) (10 * d));
            LinearLayout.LayoutParams btnParams = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
            );
            btnParams.topMargin = (int) (10 * d);
            btnReply.setLayoutParams(btnParams);
            btnReply.setOnClickListener(v -> showReplyDialog(entry));
            body.addView(btnReply);

            card.addView(body);
            layoutReviewsContainer.addView(card);
        }
    }

    private void showReplyDialog(ReviewEntry entry) {
        if (entry == null || entry.courtId == null || entry.reviewId == null) return;

        final EditText edtReply = new EditText(this);
        edtReply.setHint("Nhập lời cảm ơn hoặc phản hồi cho khách hàng...");
        edtReply.setText(entry.ownerReply != null ? entry.ownerReply : "");
        edtReply.setTextColor(Color.parseColor("#0F172A"));
        edtReply.setHintTextColor(Color.parseColor("#64748B"));
        edtReply.setBackgroundResource(R.drawable.bg_input_field);
        edtReply.setMinLines(3);
        edtReply.setGravity(Gravity.TOP | Gravity.START);
        int pad = (int) (12 * getResources().getDisplayMetrics().density);
        edtReply.setPadding(pad, pad, pad, pad);

        LinearLayout container = new LinearLayout(this);
        container.setOrientation(LinearLayout.VERTICAL);
        int margin = (int) (18 * getResources().getDisplayMetrics().density);
        container.setPadding(margin, pad, margin, 0);
        container.addView(edtReply);

        new AlertDialog.Builder(this)
                .setTitle("Phản hồi đánh giá của " + entry.userEmail)
                .setView(container)
                .setPositiveButton("Gửi phản hồi", (dialog, which) -> {
                    String replyText = edtReply.getText().toString().trim();
                    if (replyText.isEmpty()) {
                        Toast.makeText(this, "Vui lòng nhập nội dung phản hồi!", Toast.LENGTH_SHORT).show();
                        return;
                    }

                    Map<String, Object> updates = new HashMap<>();
                    updates.put("ownerReply", replyText);
                    updates.put("ownerRepliedAt", System.currentTimeMillis());

                    reviewsRef.child(entry.courtId).child(entry.reviewId)
                            .updateChildren(updates)
                            .addOnSuccessListener(aVoid -> Toast.makeText(
                                    OwnerReviewsActivity.this,
                                    "Đã gửi phản hồi đánh giá!",
                                    Toast.LENGTH_SHORT).show())
                            .addOnFailureListener(e -> Toast.makeText(
                                    OwnerReviewsActivity.this,
                                    "Lỗi gửi phản hồi: " + e.getMessage(),
                                    Toast.LENGTH_LONG).show());
                })
                .setNegativeButton("Hủy", null)
                .show();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (reviewsRef != null && reviewsListener != null) {
            reviewsRef.removeEventListener(reviewsListener);
        }
    }
}
