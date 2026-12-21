package com.example.badmintonbooking.ui;

import android.app.DatePickerDialog;
import android.os.Bundle;
import android.view.View;
import android.widget.ImageView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.example.badmintonbooking.R;
import com.example.badmintonbooking.model.MatchPost;
import com.example.badmintonbooking.post.AppDatabase;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.textfield.TextInputEditText;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;

public class CreatePostActivity extends AppCompatActivity {

    private TextInputEditText edtCourtName, edtDate, edtTimeSlot, edtLevel, edtPrice;
    private MaterialButton btnSubmit;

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

        // Gợi ý sẵn ngày hôm nay và hỗ trợ chọn nhanh bằng DatePicker
        if (edtDate != null) {
            String today = new SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()).format(new Date());
            edtDate.setText(today);
            edtDate.setOnClickListener(v -> showDatePicker());
        }

        btnSubmit.setOnClickListener(v -> createPost());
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

        MatchPost newPost = new MatchPost(
                "POST_" + System.currentTimeMillis(),
                "Tôi (Chủ kèo)",
                court,
                date,
                time,
                level,
                price,
                4,
                1,
                true
        );

        AppDatabase.getDatabase(this).matchPostDao().insertPost(newPost);

        Toast.makeText(this, "Đăng bài ghép kèo thành công!", Toast.LENGTH_SHORT).show();
        finish();
    }
}