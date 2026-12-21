package com.example.badmintonbooking.ui;

import android.content.Intent;
import android.os.Bundle;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.badmintonbooking.R;
import com.example.badmintonbooking.adapter.MatchPostAdapter;
import com.example.badmintonbooking.model.MatchPost;
import com.example.badmintonbooking.post.AppDatabase;
import com.example.badmintonbooking.viewmodel.BookingViewModel;
import com.google.android.material.bottomnavigation.BottomNavigationView;
import com.google.android.material.button.MaterialButton;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.ValueEventListener;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class MatchListActivity extends AppCompatActivity {

    private RecyclerView rvMatchPosts;
    private MatchPostAdapter adapter;
    private final List<MatchPost> allPostsList = new ArrayList<>();
    private final Map<String, Double> userReputationMap = new HashMap<>();
    private boolean isAdmin = false;
    private TextView tvListTitle;

    private DatabaseReference matchPostsRef, usersRef;
    private ValueEventListener matchPostsListener, usersListener;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_match_list);

        tvListTitle = findViewById(R.id.tv_list_title);
        rvMatchPosts = findViewById(R.id.rv_match_posts);
        rvMatchPosts.setLayoutManager(new LinearLayoutManager(this));

        // 1. Kiểm tra quyền Admin từ Intent (khi bấm từ mục Kiểm duyệt trong Hồ sơ)
        isAdmin = getIntent().getBooleanExtra("IS_ADMIN", false);
        if (isAdmin && tvListTitle != null) {
            tvListTitle.setText("KIỂM DUYỆT BÀI ĐĂNG 🛡️");
        }

        // 2. Khởi tạo adapter truyền cờ isAdmin
        adapter = new MatchPostAdapter(this, allPostsList, allPostsList, isAdmin);
        rvMatchPosts.setAdapter(adapter);

        FirebaseDatabase db = FirebaseDatabase.getInstance(BookingViewModel.DATABASE_URL);
        matchPostsRef = db.getReference("matchPosts");
        usersRef = db.getReference("users");

        // 3. Kiểm tra lại role ADMIN trực tiếp từ Firebase & đồng bộ bài đăng realtime
        checkAdminFromFirebase();
        observeUserReputations();
        observeFirebaseMatchPosts();

        // Nút "+ Tạo bài" -> mở CreatePostActivity để lưu bài đăng vào Room Database + Firebase
        MaterialButton btnGoCreate = findViewById(R.id.btn_go_create_match);
        if (btnGoCreate != null) {
            btnGoCreate.setOnClickListener(v ->
                    startActivity(new Intent(MatchListActivity.this, CreatePostActivity.class)));
        }

        // Thanh Bottom Navigation điều hướng chống lag RAM
        BottomNavigationView bottomNav = findViewById(R.id.bottomNavigationView);
        if (bottomNav != null) {
            bottomNav.setSelectedItemId(R.id.nav_match);
            bottomNav.setOnItemSelectedListener(item -> {
                int id = item.getItemId();
                if (id == R.id.nav_match) return true;

                Intent intent = null;
                if (id == R.id.nav_home) {
                    intent = new Intent(this, MainActivity.class);
                } else if (id == R.id.nav_booking) {
                    intent = new Intent(this, MapActivity.class);
                } else if (id == R.id.nav_profile) {
                    intent = new Intent(this, ProfileActivity.class);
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
    }

    @Override
    protected void onResume() {
        super.onResume();
        // Nạp cache Room ngay lập tức để chạy mượt cả khi offline
        loadPostsFromRoom();
    }

    public void loadPostsFromRoom() {
        List<MatchPost> localPosts = AppDatabase.getDatabase(this).matchPostDao().getAllPosts();
        if (localPosts != null && allPostsList.isEmpty()) {
            allPostsList.clear();
            allPostsList.addAll(localPosts);
            applyReputationsToPosts();
            if (adapter != null) adapter.notifyDataSetChanged();
        }
    }

    private void observeUserReputations() {
        usersListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                userReputationMap.clear();
                for (DataSnapshot u : snapshot.getChildren()) {
                    String uid = u.getKey();
                    if (uid == null) continue;
                    double score = 5.0;
                    Object repObj = u.child("reputationScore").getValue();
                    if (repObj instanceof Number) {
                        score = ((Number) repObj).doubleValue();
                    } else {
                        Object trustObj = u.child("trustScore").getValue();
                        if (trustObj instanceof Number) {
                            score = ((Number) trustObj).doubleValue();
                        }
                    }
                    userReputationMap.put(uid, score);
                }
                applyReputationsToPosts();
                if (adapter != null) adapter.notifyDataSetChanged();
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {}
        };
        usersRef.addValueEventListener(usersListener);
    }

    private void applyReputationsToPosts() {
        for (MatchPost p : allPostsList) {
            if (p.getAuthorId() != null && userReputationMap.containsKey(p.getAuthorId())) {
                Double score = userReputationMap.get(p.getAuthorId());
                if (score != null) p.setAuthorReputation(score);
            }
        }
    }

    private void observeFirebaseMatchPosts() {
        matchPostsListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                FirebaseUser currentUser = FirebaseAuth.getInstance().getCurrentUser();
                String myUid = currentUser != null ? currentUser.getUid() : null;

                List<MatchPost> firebasePosts = new ArrayList<>();
                Set<String> allFirebaseIds = new HashSet<>();
                Set<String> hiddenOrRejectedIds = new HashSet<>();

                for (DataSnapshot item : snapshot.getChildren()) {
                    String postId = item.child("postId").getValue(String.class);
                    if (postId == null || postId.isEmpty()) postId = item.getKey();
                    if (postId == null) continue;
                    allFirebaseIds.add(postId);

                    String approvalStatus = item.child("approvalStatus").getValue(String.class);
                    if ("HIDDEN".equalsIgnoreCase(approvalStatus) || "REJECTED".equalsIgnoreCase(approvalStatus)) {
                        hiddenOrRejectedIds.add(postId);
                        if (!isAdmin) {
                            continue;
                        }
                    }

                    String authorId = item.child("authorId").getValue(String.class);
                    String authorName = item.child("authorName").getValue(String.class);
                    String authorEmail = item.child("authorEmail").getValue(String.class);
                    String courtName = item.child("courtName").getValue(String.class);
                    String date = item.child("date").getValue(String.class);
                    String timeSlot = item.child("timeSlot").getValue(String.class);
                    String level = item.child("levelRequired").getValue(String.class);
                    String price = item.child("pricePerPerson").getValue(String.class);

                    int maxPlayers = 4;
                    Object maxObj = item.child("maxPlayers").getValue();
                    if (maxObj instanceof Number) maxPlayers = ((Number) maxObj).intValue();

                    int currentPlayers = 1;
                    Object curObj = item.child("currentPlayers").getValue();
                    if (curObj instanceof Number) currentPlayers = ((Number) curObj).intValue();

                    Map<String, String> participants = new LinkedHashMap<>();
                    DataSnapshot partSnap = item.child("participants");
                    if (partSnap.exists()) {
                        for (DataSnapshot p : partSnap.getChildren()) {
                            String pUid = p.getKey();
                            String pName = p.getValue(String.class);
                            if (pUid != null) {
                                participants.put(pUid, pName != null ? pName : pUid);
                            }
                        }
                        if (!participants.isEmpty()) {
                            currentPlayers = Math.max(currentPlayers, participants.size());
                        }
                    }

                    boolean isJoined = myUid != null && participants.containsKey(myUid);

                    MatchPost post = new MatchPost(
                            postId,
                            authorName != null ? authorName : "Người chơi",
                            courtName != null ? courtName : "Sân cầu lông",
                            date != null ? date : "",
                            timeSlot != null ? timeSlot : "",
                            level != null ? level : "Giao lưu",
                            price != null ? price : "",
                            maxPlayers,
                            currentPlayers,
                            isJoined
                    );
                    post.setAuthorId(authorId);
                    post.setAuthorEmail(authorEmail);
                    post.setApprovalStatus(approvalStatus != null ? approvalStatus : "APPROVED");
                    post.setParticipants(participants);

                    firebasePosts.add(post);
                }

                // Dọn bài đã bị Admin ẩn hoặc xóa khỏi cache Room để đồng bộ tức thì
                com.example.badmintonbooking.post.MatchPostDao dao = AppDatabase.getDatabase(MatchListActivity.this).matchPostDao();
                for (String hiddenId : hiddenOrRejectedIds) {
                    if (!isAdmin) {
                        dao.deletePostById(hiddenId);
                    }
                }

                // Kết hợp bài đăng Firebase (ưu tiên mới nhất lên trên) + bài mẫu trong Room nếu chưa trùng postId
                Map<String, MatchPost> merged = new LinkedHashMap<>();
                Collections.sort(firebasePosts, (a, b) -> b.getPostId().compareTo(a.getPostId()));
                for (MatchPost fp : firebasePosts) {
                    merged.put(fp.getPostId(), fp);
                }

                // Cập nhật cache Room từ Firebase để hỗ trợ xem offline
                if (!firebasePosts.isEmpty()) {
                    dao.insertAll(firebasePosts);
                }

                List<MatchPost> localPosts = dao.getAllPosts();
                if (localPosts != null) {
                    for (MatchPost lp : localPosts) {
                        String lpId = lp.getPostId();
                        if (lpId == null) continue;
                        if (hiddenOrRejectedIds.contains(lpId) && !isAdmin) continue;
                        // Nếu bài tạo từ Firebase đã bị Admin xóa hoàn toàn trên server thì xóa khỏi Room
                        boolean isFirebaseGeneratedId = lpId.startsWith("post_") || lpId.startsWith("-");
                        if (snapshot.exists() && isFirebaseGeneratedId && !allFirebaseIds.contains(lpId)) {
                            dao.deletePostById(lpId);
                            continue;
                        }
                        merged.putIfAbsent(lpId, lp);
                    }
                }

                allPostsList.clear();
                allPostsList.addAll(merged.values());
                applyReputationsToPosts();
                if (adapter != null) adapter.notifyDataSetChanged();
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                loadPostsFromRoom();
            }
        };
        matchPostsRef.addValueEventListener(matchPostsListener);
    }

    private void checkAdminFromFirebase() {
        FirebaseUser currentUser = FirebaseAuth.getInstance().getCurrentUser();
        if (currentUser != null) {
            DatabaseReference userRef = usersRef.child(currentUser.getUid());

            userRef.addListenerForSingleValueEvent(new ValueEventListener() {
                @Override
                public void onDataChange(@NonNull DataSnapshot snapshot) {
                    if (snapshot.exists()) {
                        String role = snapshot.child("role").getValue(String.class);
                        if ("ADMIN".equalsIgnoreCase(role)) {
                            isAdmin = true;
                            if (tvListTitle != null) {
                                tvListTitle.setText("KIỂM DUYỆT BÀI ĐĂNG 🛡️");
                            }
                            if (adapter != null) {
                                adapter.setAdmin(true);
                                adapter.notifyDataSetChanged();
                            }
                        }
                    }
                }

                @Override
                public void onCancelled(@NonNull DatabaseError error) {}
            });
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (matchPostsRef != null && matchPostsListener != null) {
            matchPostsRef.removeEventListener(matchPostsListener);
        }
        if (usersRef != null && usersListener != null) {
            usersRef.removeEventListener(usersListener);
        }
    }
}