package com.example.badmintonbooking.ui;

import android.app.DatePickerDialog;
import android.os.Bundle;
import android.view.View;
import android.widget.ImageView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.example.badmintonbooking.R;
import com.example.badmintonbooking.model.MatchPost;
import com.example.badmintonbooking.post.AppDatabase;
import com.example.badmintonbooking.viewmodel.BookingViewModel;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.textfield.TextInputEditText;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.ValueEventListener;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

public class CreatePostActivity extends AppCompatActivity {

    private TextInputEditText edtCourtName, edtDate, edtTimeSlot, edtLevel, edtPrice;
    private MaterialButton btnSubmit;
    private String currentUserName = "Tôi (Chủ kèo)";
    private DatabaseReference rootRef;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_create_post);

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

        edtCourtName = findViewById(R.id.edt_court_name);
        edtDate = findViewById(R.id.edt_date);
        edtTimeSlot = findViewById(R.id.edt_time_slot);
        edtLevel = findViewById(R.id.edt_level);
        edtPrice = findViewById(R.id.edt_price);
        btnSubmit = findViewById(R.id.btn_submit_post);

        rootRef = FirebaseDatabase.getInstance(BookingViewModel.DATABASE_URL).getReference();
        loadCurrentUserDisplayName();

        // Gợi ý sẵn ngày hôm nay và hỗ trợ chọn nhanh bằng DatePicker
        if (edtDate != null) {
            String today = new SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()).format(new Date());
            edtDate.setText(today);
            edtDate.setOnClickListener(v -> showDatePicker());
        }

        btnSubmit.setOnClickListener(v -> createPost());
    }

    private void loadCurrentUserDisplayName() {
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null) return;
        if (user.getEmail() != null && user.getEmail().contains("@")) {
            currentUserName = user.getEmail().split("@")[0];
        }
        rootRef.child("users").child(user.getUid()).child("fullName")
                .addListenerForSingleValueEvent(new ValueEventListener() {
                    @Override
                    public void onDataChange(@NonNull DataSnapshot snapshot) {
                        String fullName = snapshot.getValue(String.class);
                        if (fullName != null && !fullName.trim().isEmpty()) {
                            currentUserName = fullName.trim();
                        }
                    }

                    @Override
                    public void onCancelled(@NonNull DatabaseError error) {}
                });
    }

    private void showDatePicker() {
        Calendar cal = Calendar.getInstance();
        new DatePickerDialog(
                this,
                (view, year, month, dayOfMonth) -> {
                    String formatted = String.format(Locale.getDefault(), "%02d/%02d/%04d", dayOfMonth, month + 1, year);
                    if (edtDate != null) edtDate.setText(formatted);
                },
                cal.get(Calendar.YEAR),
                cal.get(Calendar.MONTH),
                cal.get(Calendar.DAY_OF_MONTH)
        ).show();
    }

    private void createPost() {
        String court = edtCourtName.getText() != null ? edtCourtName.getText().toString().trim() : "";
        String date = edtDate.getText() != null ? edtDate.getText().toString().trim() : "";
        String time = edtTimeSlot.getText() != null ? edtTimeSlot.getText().toString().trim() : "";
        String level = edtLevel.getText() != null ? edtLevel.getText().toString().trim() : "";
        String price = edtPrice.getText() != null ? edtPrice.getText().toString().trim() : "";

        if (court.isEmpty() || date.isEmpty() || time.isEmpty() || level.isEmpty() || price.isEmpty()) {
            Toast.makeText(this, "Vui lòng nhập đầy đủ thông tin!", Toast.LENGTH_SHORT).show();
            return;
        }

        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        String postId = "POST_" + System.currentTimeMillis();
        String authorId = user != null ? user.getUid() : "";
        String authorEmail = user != null && user.getEmail() != null ? user.getEmail() : "";

        MatchPost newPost = new MatchPost(
                postId,
                currentUserName,
                court,
                date,
                time,
                level,
                price,
                4,
                1,
                true
        );
        newPost.setAuthorId(authorId);
        newPost.setAuthorEmail(authorEmail);

        // 1. Lưu ngay vào Room Database để hoạt động offline mượt mà
        AppDatabase.getDatabase(this).matchPostDao().insertPost(newPost);

        // 2. Đồng bộ lên Firebase matchPosts/{postId} để người chơi khác & Admin thấy và kiểm duyệt
        Map<String, Object> participants = new HashMap<>();
        if (!authorId.isEmpty()) {
            participants.put(authorId, currentUserName);
        }

        Map<String, Object> postMap = new HashMap<>();
        postMap.put("postId", postId);
        postMap.put("authorId", authorId);
        postMap.put("authorName", currentUserName);
        postMap.put("authorEmail", authorEmail);
        postMap.put("courtName", court);
        postMap.put("date", date);
        postMap.put("timeSlot", time);
        postMap.put("levelRequired", level);
        postMap.put("pricePerPerson", price);
        postMap.put("maxPlayers", 4);
        postMap.put("currentPlayers", 1);
        postMap.put("approvalStatus", "PENDING");
        postMap.put("createdAt", System.currentTimeMillis());
        postMap.put("participants", participants);

        rootRef.child("matchPosts").child(postId).setValue(postMap);

        Toast.makeText(this, "Đăng bài ghép kèo thành công!", Toast.LENGTH_SHORT).show();
        finish();
    }
}