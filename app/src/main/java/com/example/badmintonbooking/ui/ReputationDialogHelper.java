package com.example.badmintonbooking.ui;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.text.InputType;
import android.view.Gravity;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.RatingBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;

import com.example.badmintonbooking.R;
import com.example.badmintonbooking.model.MatchPost;
import com.example.badmintonbooking.viewmodel.BookingViewModel;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.ValueEventListener;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Hộp thoại chấm điểm uy tín bạn chơi cùng nhóm ghép sân.
 * Lưu vào Firebase: reputationRatings/{targetUserId}/{ratingId}
 * và cập nhật reputationScore, reputationCount, trustScore lên users/{targetUserId}.
 */
public final class ReputationDialogHelper {

    public interface OnRatedCallback {
        void onRated(String targetUserId, double newAverageScore, int newCount);
    }

    private ReputationDialogHelper() {}

    public static void showForPost(Context context, MatchPost post, OnRatedCallback callback) {
        FirebaseUser currentUser = FirebaseAuth.getInstance().getCurrentUser();
        if (currentUser == null) {
            Toast.makeText(context, "Vui lòng đăng nhập để chấm điểm uy tín bạn chơi!", Toast.LENGTH_SHORT).show();
            return;
        }

        final String myUid = currentUser.getUid();
        Map<String, String> candidates = new LinkedHashMap<>();

        if (post != null) {
            if (post.getAuthorId() != null && !post.getAuthorId().trim().isEmpty()
                    && !myUid.equals(post.getAuthorId().trim())) {
                candidates.put(post.getAuthorId().trim(),
                        post.getAuthorName() != null ? post.getAuthorName() + " (Chủ kèo)" : "Chủ kèo");
            }
            if (post.getParticipants() != null) {
                for (Map.Entry<String, String> entry : post.getParticipants().entrySet()) {
                    String uid = entry.getKey();
                    String name = entry.getValue();
                    if (uid != null && !uid.trim().isEmpty() && !myUid.equals(uid.trim())) {
                        candidates.putIfAbsent(uid.trim(), name != null && !name.isEmpty() ? name : uid);
                    }
                }
            }
        }

        String postId = post != null ? post.getPostId() : "";

        if (candidates.size() == 1) {
            Map.Entry<String, String> only = candidates.entrySet().iterator().next();
            openRatingDialog(context, currentUser, postId, only.getKey(), only.getValue(), callback);
        } else if (candidates.size() > 1) {
            showPlayerPicker(context, currentUser, postId, candidates, callback);
        } else {
            // Nếu bài đăng mẫu chưa có UID thực hoặc chỉ có 1 mình chủ kèo -> tải danh sách bạn chơi trên hệ thống
            loadOtherUsersAndPick(context, currentUser, postId, callback);
        }
    }

    private static void loadOtherUsersAndPick(
            Context context,
            FirebaseUser currentUser,
            String postId,
            OnRatedCallback callback
    ) {
        DatabaseReference usersRef = FirebaseDatabase.getInstance(BookingViewModel.DATABASE_URL)
                .getReference("users");

        usersRef.addListenerForSingleValueEvent(new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                Map<String, String> otherPlayers = new LinkedHashMap<>();
                for (DataSnapshot u : snapshot.getChildren()) {
                    String uid = u.getKey();
                    if (uid == null || uid.equals(currentUser.getUid())) continue;

                    String fullName = u.child("fullName").getValue(String.class);
                    String email = u.child("email").getValue(String.class);
                    String display = (fullName != null && !fullName.trim().isEmpty())
                            ? fullName.trim()
                            : (email != null ? email : uid);
                    otherPlayers.put(uid, display);
                }

                if (otherPlayers.isEmpty()) {
                    Toast.makeText(context, "Chưa có bạn chơi nào khác để chấm điểm uy tín!", Toast.LENGTH_SHORT).show();
                    return;
                }

                showPlayerPicker(context, currentUser, postId, otherPlayers, callback);
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                Toast.makeText(context, "Lỗi tải danh sách bạn chơi: " + error.getMessage(), Toast.LENGTH_SHORT).show();
            }
        });
    }

    private static void showPlayerPicker(
            Context context,
            FirebaseUser currentUser,
            String postId,
            Map<String, String> candidates,
            OnRatedCallback callback
    ) {
        List<String> uids = new ArrayList<>(candidates.keySet());
        String[] names = new String[uids.size()];
        for (int i = 0; i < uids.size(); i++) {
            names[i] = candidates.get(uids.get(i));
        }

        new AlertDialog.Builder(context)
                .setTitle("Chọn bạn chơi để chấm uy tín")
                .setItems(names, (dialog, which) ->
                        openRatingDialog(context, currentUser, postId, uids.get(which), names[which], callback))
                .setNegativeButton("Đóng", null)
                .show();
    }

    private static void openRatingDialog(
            Context context,
            FirebaseUser currentUser,
            String postId,
            String targetUserId,
            String targetUserName,
            OnRatedCallback callback
    ) {
        float density = context.getResources().getDisplayMetrics().density;
        int padH = (int) (20 * density);
        int padV = (int) (12 * density);
        int fieldPad = (int) (12 * density);

        LinearLayout container = new LinearLayout(context);
        container.setOrientation(LinearLayout.VERTICAL);
        container.setGravity(Gravity.CENTER_HORIZONTAL);
        container.setPadding(padH, padV, padH, padV);

        TextView tvPlayer = new TextView(context);
        tvPlayer.setText("Bạn chơi: " + targetUserName);
        tvPlayer.setTextColor(Color.parseColor("#0F172A"));
        tvPlayer.setTextSize(15);
        tvPlayer.setTypeface(null, android.graphics.Typeface.BOLD);
        container.addView(tvPlayer);

        RatingBar ratingBar = new RatingBar(context);
        ratingBar.setNumStars(5);
        ratingBar.setStepSize(1.0f);
        ratingBar.setRating(5.0f);
        ratingBar.setProgressTintList(ColorStateList.valueOf(Color.parseColor("#F59E0B")));
        LinearLayout.LayoutParams rbParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        rbParams.topMargin = (int) (12 * density);
        rbParams.bottomMargin = (int) (12 * density);
        ratingBar.setLayoutParams(rbParams);
        container.addView(ratingBar);

        EditText etComment = new EditText(context);
        etComment.setHint("Nhận xét ngắn (VD: Đúng giờ, chơi nhiệt tình, vui vẻ...)");
        etComment.setTextColor(Color.parseColor("#0F172A"));
        etComment.setHintTextColor(Color.parseColor("#64748B"));
        etComment.setTextSize(14);
        etComment.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        etComment.setMinLines(2);
        etComment.setGravity(Gravity.TOP | Gravity.START);
        etComment.setBackgroundResource(R.drawable.bg_input_field);
        etComment.setPadding(fieldPad, fieldPad, fieldPad, fieldPad);
        etComment.setLayoutParams(new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        container.addView(etComment);

        AlertDialog dialog = new AlertDialog.Builder(context)
                .setTitle("Chấm điểm uy tín bạn chơi")
                .setView(container)
                .setPositiveButton("Gửi điểm uy tín", null)
                .setNegativeButton("Hủy", null)
                .create();

        dialog.setOnShowListener(d -> {
            Button btnSubmit = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
            btnSubmit.setOnClickListener(v -> {
                float score = ratingBar.getRating();
                if (score < 1.0f) {
                    Toast.makeText(context, "Vui lòng chọn từ 1 đến 5 sao!", Toast.LENGTH_SHORT).show();
                    return;
                }
                String comment = etComment.getText().toString().trim();

                btnSubmit.setEnabled(false);
                btnSubmit.setText("Đang lưu...");

                DatabaseReference rootRef = FirebaseDatabase.getInstance(BookingViewModel.DATABASE_URL).getReference();
                DatabaseReference targetRatingsRef = rootRef.child("reputationRatings").child(targetUserId);
                String ratingId = targetRatingsRef.push().getKey();

                if (ratingId == null) {
                    btnSubmit.setEnabled(true);
                    btnSubmit.setText("Gửi điểm uy tín");
                    return;
                }

                Map<String, Object> ratingMap = new HashMap<>();
                ratingMap.put("ratingId", ratingId);
                ratingMap.put("fromUserId", currentUser.getUid());
                ratingMap.put("fromUserEmail", currentUser.getEmail() != null ? currentUser.getEmail() : "");
                ratingMap.put("targetUserId", targetUserId);
                ratingMap.put("targetUserName", targetUserName);
                ratingMap.put("postId", postId);
                ratingMap.put("score", score);
                ratingMap.put("comment", comment);
                ratingMap.put("createdAt", System.currentTimeMillis());

                targetRatingsRef.child(ratingId).setValue(ratingMap)
                        .addOnSuccessListener(aVoid -> {
                            recalculateUserReputation(rootRef, targetUserId, (avg, count) -> {
                                Toast.makeText(context,
                                        "Đã chấm " + (int) score + "⭐ cho " + targetUserName + "!",
                                        Toast.LENGTH_SHORT).show();
                                if (callback != null) {
                                    callback.onRated(targetUserId, avg, count);
                                }
                                dialog.dismiss();
                            });
                        })
                        .addOnFailureListener(e -> {
                            btnSubmit.setEnabled(true);
                            btnSubmit.setText("Gửi điểm uy tín");
                            Toast.makeText(context,
                                    "Lỗi lưu điểm uy tín: " + e.getMessage(),
                                    Toast.LENGTH_LONG).show();
                        });
            });
        });

        dialog.show();
    }

    private interface OnRecalculated {
        void onDone(double avg, int count);
    }

    private static void recalculateUserReputation(
            DatabaseReference rootRef,
            String targetUserId,
            OnRecalculated onDone
    ) {
        rootRef.child("reputationRatings").child(targetUserId)
                .addListenerForSingleValueEvent(new ValueEventListener() {
                    @Override
                    public void onDataChange(@NonNull DataSnapshot snapshot) {
                        int count = 0;
                        double sum = 0.0;
                        for (DataSnapshot item : snapshot.getChildren()) {
                            Object sObj = item.child("score").getValue();
                            if (sObj instanceof Number) {
                                sum += ((Number) sObj).doubleValue();
                                count++;
                            }
                        }
                        double avg = count > 0 ? Math.round((sum / count) * 10.0) / 10.0 : 5.0;
                        Map<String, Object> userUpdate = new HashMap<>();
                        userUpdate.put("reputationScore", avg);
                        userUpdate.put("reputationCount", count);
                        userUpdate.put("trustScore", avg);
                        rootRef.child("users").child(targetUserId).updateChildren(userUpdate);
                        onDone.onDone(avg, count);
                    }

                    @Override
                    public void onCancelled(@NonNull DatabaseError error) {
                        onDone.onDone(5.0, 0);
                    }
                });
    }
}
