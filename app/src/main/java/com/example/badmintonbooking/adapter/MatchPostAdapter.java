package com.example.badmintonbooking.adapter;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.recyclerview.widget.RecyclerView;

import com.example.badmintonbooking.R;
import com.example.badmintonbooking.model.MatchPost;
import com.example.badmintonbooking.post.AppDatabase;
import com.example.badmintonbooking.ui.MatchListActivity;
import com.example.badmintonbooking.ui.ReputationDialogHelper;
import com.example.badmintonbooking.ui.ViolationReportDialogHelper;
import com.example.badmintonbooking.viewmodel.BookingViewModel;
import com.google.android.material.button.MaterialButton;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.MutableData;
import com.google.firebase.database.Transaction;

import java.util.List;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicReference;

public class MatchPostAdapter extends RecyclerView.Adapter<MatchPostAdapter.ViewHolder> {

    private final Context context;
    private final List<MatchPost> postList;
    private final List<MatchPost> allPostsList;
    private final String CURRENT_USER = "Tôi";
    private boolean isAdmin = false;
    private static final String PREF_APPROVED_POSTS = "APPROVED_POSTS_PREF";
    private final DatabaseReference matchPostsRef;

    public MatchPostAdapter(Context context, List<MatchPost> postList, List<MatchPost> allPostsList) {
        this(context, postList, allPostsList, false);
    }

    public MatchPostAdapter(Context context, List<MatchPost> postList, List<MatchPost> allPostsList, boolean isAdmin) {
        this.context = context;
        this.postList = postList;
        this.allPostsList = allPostsList;
        this.isAdmin = isAdmin;
        this.matchPostsRef = FirebaseDatabase.getInstance(BookingViewModel.DATABASE_URL).getReference("matchPosts");
    }

    public void setAdmin(boolean admin) {
        this.isAdmin = admin;
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(context).inflate(R.layout.item_match_post, parent, false);
        return new ViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        MatchPost post = postList.get(position);

        holder.tvCourtName.setText(post.getCourtName());
        holder.tvPrice.setText(post.getPricePerPerson());
        holder.tvTimeDate.setText(post.getTimeSlot() + " | " + post.getDate());
        holder.tvLevel.setText("Trình độ: " + post.getLevelRequired());

        String repFormatted = String.format(Locale.getDefault(), "%.1f", post.getAuthorReputation());
        holder.tvAuthor.setText("Người đăng: " + post.getAuthorName() + " • ⭐ " + repFormatted);
        holder.tvPlayers.setText("Số người: " + post.getCurrentPlayers() + "/" + post.getMaxPlayers());

        FirebaseUser currentUser = FirebaseAuth.getInstance().getCurrentUser();
        String myUid = currentUser != null ? currentUser.getUid() : null;

        // PHÂN QUYỀN HÀNH ĐỘNG CHO QUẢN TRỊ VIÊN
        if (isAdmin) {
            if (holder.btnAction != null) holder.btnAction.setVisibility(View.GONE);
            if (holder.layoutPlayerExtraActions != null) holder.layoutPlayerExtraActions.setVisibility(View.GONE);
            if (holder.layoutAdminActions != null) holder.layoutAdminActions.setVisibility(View.VISIBLE);

            SharedPreferences prefs = context.getSharedPreferences(PREF_APPROVED_POSTS, Context.MODE_PRIVATE);
            boolean isApproved = "APPROVED".equalsIgnoreCase(post.getApprovalStatus())
                    || prefs.getBoolean(post.getPostId(), false);

            if (isApproved) {
                holder.btnAdminApprove.setEnabled(false);
                holder.btnAdminApprove.setText("ĐÃ DUYỆT ✓");
                holder.btnAdminApprove.setBackgroundTintList(ColorStateList.valueOf(Color.parseColor("#64748B")));
            } else {
                holder.btnAdminApprove.setEnabled(true);
                holder.btnAdminApprove.setText("Duyệt bài");
                holder.btnAdminApprove.setBackgroundTintList(ColorStateList.valueOf(Color.parseColor("#15803D")));
            }

            // 1. Thao tác DUYỆT BÀI (lưu cả Firebase & SharedPreferences)
            holder.btnAdminApprove.setOnClickListener(v -> {
                prefs.edit().putBoolean(post.getPostId(), true).apply();
                post.setApprovalStatus("APPROVED");
                matchPostsRef.child(post.getPostId()).child("approvalStatus").setValue("APPROVED");

                holder.btnAdminApprove.setEnabled(false);
                holder.btnAdminApprove.setText("ĐÃ DUYỆT ✓");
                holder.btnAdminApprove.setBackgroundTintList(ColorStateList.valueOf(Color.parseColor("#64748B")));
                Toast.makeText(context, "🎉 Đã duyệt bài đăng của " + post.getAuthorName() + "!", Toast.LENGTH_SHORT).show();
            });

            // 2. Thao tác XÓA BÀI (Xóa đồng thời trên Firebase & Room Database)
            holder.btnAdminDelete.setOnClickListener(v -> new AlertDialog.Builder(context)
                    .setTitle("Xác nhận xóa bài đăng")
                    .setMessage("Bạn có chắc chắn muốn xóa bài đăng ghép sân của \"" + post.getAuthorName() + "\" tại " + post.getCourtName() + " không?")
                    .setPositiveButton("Xóa bài", (dialog, which) -> {
                        matchPostsRef.child(post.getPostId()).removeValue();
                        AppDatabase.getDatabase(context).matchPostDao().deletePostById(post.getPostId());

                        int pos = holder.getAdapterPosition();
                        if (pos != RecyclerView.NO_POSITION && pos < postList.size()) {
                            postList.remove(pos);
                            notifyItemRemoved(pos);
                            notifyItemRangeChanged(pos, postList.size());
                        }

                        Toast.makeText(context, "🗑️ Đã xóa bài đăng thành công!", Toast.LENGTH_SHORT).show();
                    })
                    .setNegativeButton("Hủy", null)
                    .show());
            return;
        }

        // NGƯỜI CHƠI THÔNG THƯỜNG
        if (holder.layoutAdminActions != null) holder.layoutAdminActions.setVisibility(View.GONE);
        if (holder.layoutPlayerExtraActions != null) holder.layoutPlayerExtraActions.setVisibility(View.VISIBLE);

        boolean isOwnPost = isPostOwnedByCurrentUser(post, myUid);
        boolean hasJoined = (myUid != null && post.hasParticipant(myUid)) || (!isOwnPost && post.isJoined());

        if (holder.btnAction != null) {
            holder.btnAction.setVisibility(View.VISIBLE);
            updateNormalUserUI(holder, post, isOwnPost, hasJoined);

            holder.btnAction.setOnClickListener(v -> {
                if (currentUser == null) {
                    Toast.makeText(context, "Vui lòng đăng nhập để tham gia kèo!", Toast.LENGTH_SHORT).show();
                    return;
                }

                if (isOwnPost) {
                    Toast.makeText(context, "Bạn là chủ kèo, không thể tự tham gia bài của chính mình!", Toast.LENGTH_SHORT).show();
                    return;
                }

                if (hasJoined) {
                    new AlertDialog.Builder(context)
                            .setTitle("Xác nhận hủy kèo")
                            .setMessage("Bạn có muốn rút khỏi kèo đấu này không?")
                            .setPositiveButton("Đồng ý", (dialog, which) -> leaveMatchPost(post, currentUser))
                            .setNegativeButton("Hủy", null)
                            .show();
                } else {
                    if (post.getCurrentPlayers() >= post.getMaxPlayers()) {
                        Toast.makeText(context, "Kèo đã đủ người!", Toast.LENGTH_SHORT).show();
                        return;
                    }

                    new AlertDialog.Builder(context)
                            .setTitle("Xác nhận tham gia")
                            .setMessage("Bạn có muốn tham gia kèo tại " + post.getCourtName() + " không?")
                            .setPositiveButton("Đồng ý", (dialog, which) -> joinMatchPost(post, currentUser))
                            .setNegativeButton("Hủy", null)
                            .show();
                }
            });
        }

        // Chấm điểm uy tín bạn chơi cùng nhóm
        if (holder.btnRateTeammate != null) {
            holder.btnRateTeammate.setOnClickListener(v ->
                    ReputationDialogHelper.showForPost(context, post, (targetUid, newAvg, newCount) -> {
                        if (targetUid != null && targetUid.equals(post.getAuthorId())) {
                            post.setAuthorReputation(newAvg);
                            notifyItemChanged(holder.getAdapterPosition());
                        }
                    }));
        }

        // Báo cáo vi phạm bài đăng
        if (holder.btnReportPost != null) {
            holder.btnReportPost.setOnClickListener(v ->
                    ViolationReportDialogHelper.show(
                            context,
                            ViolationReportDialogHelper.TARGET_TYPE_POST,
                            post.getPostId(),
                            post.getCourtName() + " (" + post.getAuthorName() + ")"
                    ));
        }
    }

    private boolean isPostOwnedByCurrentUser(MatchPost post, String myUid) {
        if (myUid != null && post.getAuthorId() != null && !post.getAuthorId().isEmpty()) {
            return myUid.equals(post.getAuthorId());
        }
        return post.getAuthorName() != null
                && (post.getAuthorName().equalsIgnoreCase(CURRENT_USER)
                || post.getAuthorName().equalsIgnoreCase("Tôi (Chủ kèo)"));
    }

    private void joinMatchPost(MatchPost post, FirebaseUser user) {
        String uid = user.getUid();
        String fallbackName = user.getEmail() != null && user.getEmail().contains("@")
                ? user.getEmail().split("@")[0]
                : "Người chơi";

        // Nếu bài tồn tại trên Firebase -> cập nhật nguyên tử bằng Transaction để chống tham gia trùng / quá số lượng
        DatabaseReference postRef = matchPostsRef.child(post.getPostId());
        AtomicReference<String> errorMsg = new AtomicReference<>(null);

        postRef.runTransaction(new Transaction.Handler() {
            @NonNull
            @Override
            public Transaction.Result doTransaction(@NonNull MutableData currentData) {
                if (currentData.getValue() == null) {
                    // Bài mẫu offline chưa có trên Firebase -> xử lý cục bộ qua Room
                    return Transaction.success(currentData);
                }

                String authorId = currentData.child("authorId").getValue(String.class);
                if (uid.equals(authorId)) {
                    errorMsg.set("Bạn là chủ kèo, không thể tự tham gia bài của chính mình!");
                    return Transaction.abort();
                }

                MutableData partNode = currentData.child("participants");
                if (partNode.hasChild(uid)) {
                    errorMsg.set("Bạn đã tham gia kèo đấu này rồi!");
                    return Transaction.abort();
                }

                int maxP = post.getMaxPlayers();
                Object maxObj = currentData.child("maxPlayers").getValue();
                if (maxObj instanceof Number) maxP = ((Number) maxObj).intValue();

                int curP = post.getCurrentPlayers();
                Object curObj = currentData.child("currentPlayers").getValue();
                if (curObj instanceof Number) curP = ((Number) curObj).intValue();

                if (curP >= maxP) {
                    errorMsg.set("Kèo đã đủ người!");
                    return Transaction.abort();
                }

                partNode.child(uid).setValue(fallbackName);
                currentData.child("currentPlayers").setValue(curP + 1);
                return Transaction.success(currentData);
            }

            @Override
            public void onComplete(@Nullable DatabaseError error, boolean committed, @Nullable DataSnapshot currentData) {
                if (error != null) {
                    Toast.makeText(context, "Lỗi tham gia kèo: " + error.getMessage(), Toast.LENGTH_LONG).show();
                    return;
                }
                if (!committed) {
                    String msg = errorMsg.get() != null ? errorMsg.get() : "Không thể tham gia kèo này!";
                    Toast.makeText(context, msg, Toast.LENGTH_SHORT).show();
                    return;
                }

                // Cập nhật đồng bộ Room & UI
                int updatedPlayers = Math.min(post.getMaxPlayers(), post.getCurrentPlayers() + 1);
                post.setJoined(true);
                post.setCurrentPlayers(updatedPlayers);
                post.getParticipants().put(uid, fallbackName);
                AppDatabase.getDatabase(context).matchPostDao().updatePost(post);
                notifyDataSetChanged();
                Toast.makeText(context, "Đã tham gia kèo thành công!", Toast.LENGTH_SHORT).show();
            }
        });
    }

    private void leaveMatchPost(MatchPost post, FirebaseUser user) {
        String uid = user.getUid();
        DatabaseReference postRef = matchPostsRef.child(post.getPostId());

        postRef.runTransaction(new Transaction.Handler() {
            @NonNull
            @Override
            public Transaction.Result doTransaction(@NonNull MutableData currentData) {
                if (currentData.getValue() == null) {
                    return Transaction.success(currentData);
                }

                MutableData partNode = currentData.child("participants");
                if (partNode.hasChild(uid)) {
                    partNode.child(uid).setValue(null);
                    int curP = post.getCurrentPlayers();
                    Object curObj = currentData.child("currentPlayers").getValue();
                    if (curObj instanceof Number) curP = ((Number) curObj).intValue();
                    currentData.child("currentPlayers").setValue(Math.max(1, curP - 1));
                }
                return Transaction.success(currentData);
            }

            @Override
            public void onComplete(@Nullable DatabaseError error, boolean committed, @Nullable DataSnapshot currentData) {
                int updatedPlayers = Math.max(1, post.getCurrentPlayers() - 1);
                post.setJoined(false);
                post.setCurrentPlayers(updatedPlayers);
                post.getParticipants().remove(uid);
                AppDatabase.getDatabase(context).matchPostDao().updatePost(post);
                notifyDataSetChanged();
                Toast.makeText(context, "Đã hủy tham gia kèo!", Toast.LENGTH_SHORT).show();
            }
        });
    }

    private void updateNormalUserUI(ViewHolder holder, MatchPost post, boolean isOwnPost, boolean hasJoined) {
        if (isOwnPost) {
            holder.btnAction.setText("CHỦ KÈO");
            holder.btnAction.setBackgroundTintList(ColorStateList.valueOf(Color.parseColor("#64748B")));
        } else if (hasJoined) {
            holder.btnAction.setText("HỦY KÈO");
            holder.btnAction.setBackgroundTintList(ColorStateList.valueOf(Color.parseColor("#DC2626")));
        } else if (post.getCurrentPlayers() >= post.getMaxPlayers()) {
            holder.btnAction.setText("ĐỦ NGƯỜI");
            holder.btnAction.setBackgroundTintList(ColorStateList.valueOf(Color.parseColor("#94A3B8")));
        } else {
            holder.btnAction.setText("THAM GIA");
            holder.btnAction.setBackgroundTintList(ColorStateList.valueOf(Color.parseColor("#15803D")));
        }
    }

    @Override
    public int getItemCount() {
        return postList.size();
    }

    public static class ViewHolder extends RecyclerView.ViewHolder {
        TextView tvCourtName, tvPrice, tvTimeDate, tvLevel, tvPlayers, tvAuthor;
        MaterialButton btnAction;
        LinearLayout layoutAdminActions, layoutPlayerExtraActions;
        MaterialButton btnAdminApprove, btnAdminDelete;
        MaterialButton btnRateTeammate, btnReportPost;

        public ViewHolder(@NonNull View itemView) {
            super(itemView);
            tvCourtName = itemView.findViewById(R.id.tv_item_court_name);
            tvPrice = itemView.findViewById(R.id.tv_item_price);
            tvTimeDate = itemView.findViewById(R.id.tv_item_time_date);
            tvLevel = itemView.findViewById(R.id.tv_item_level);
            tvPlayers = itemView.findViewById(R.id.tv_item_players);
            tvAuthor = itemView.findViewById(R.id.tv_item_author);
            btnAction = itemView.findViewById(R.id.btn_item_action);

            layoutAdminActions = itemView.findViewById(R.id.layout_admin_actions);
            btnAdminApprove = itemView.findViewById(R.id.btn_admin_approve);
            btnAdminDelete = itemView.findViewById(R.id.btn_admin_delete);

            layoutPlayerExtraActions = itemView.findViewById(R.id.layout_player_extra_actions);
            btnRateTeammate = itemView.findViewById(R.id.btn_rate_teammate);
            btnReportPost = itemView.findViewById(R.id.btn_report_post);
        }
    }
}