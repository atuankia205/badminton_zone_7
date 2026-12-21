package com.example.badmintonbooking.ui.owner;

import android.os.Bundle;
import android.widget.Button;
import android.widget.EditText;
import android.widget.Switch;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;

import com.example.badmintonbooking.R;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.ValueEventListener;

public class ManageTimeSlotsActivity extends AppCompatActivity {

    private static final String DATABASE_URL =
            "https://badminton-booking-9e3a2-default-rtdb.asia-southeast1.firebasedatabase.app/";

    private EditText etSubCourtId, etTimeSlot;
    private Switch switchLockStatus;
    private Button btnUpdateStatus;
    private String ownerCourtId = null;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_manage_time_slots);

        etSubCourtId = findViewById(R.id.etSubCourtId);
        etTimeSlot = findViewById(R.id.etTimeSlot);
        switchLockStatus = findViewById(R.id.switchLockStatus);
        btnUpdateStatus = findViewById(R.id.btnUpdateStatus);

        btnUpdateStatus.setEnabled(false);
        loadOwnerCourtId();

        btnUpdateStatus.setOnClickListener(v -> {
            if (ownerCourtId == null || ownerCourtId.isEmpty()) {
                Toast.makeText(this,
                        "Bạn chưa chọn sân quản lý! Vui lòng vào Quản lý sân để chọn sân có sẵn trước.",
                        Toast.LENGTH_LONG).show();
                return;
            }

            String subCourtId = etSubCourtId.getText().toString().trim();
            String timeSlot = etTimeSlot.getText().toString().trim();
            boolean isLocked = switchLockStatus.isChecked();

            if (subCourtId.isEmpty() || timeSlot.isEmpty()) {
                Toast.makeText(this, "Vui lòng nhập mã sân và khung giờ!", Toast.LENGTH_SHORT).show();
                return;
            }
            toggleTimeSlotStatus(subCourtId, timeSlot, isLocked);
        });
    }

    private void loadOwnerCourtId() {
        FirebaseUser currentUser = FirebaseAuth.getInstance().getCurrentUser();
        if (currentUser == null) {
            Toast.makeText(this, "Vui lòng đăng nhập tài khoản Chủ sân!", Toast.LENGTH_SHORT).show();
            return;
        }

        FirebaseDatabase.getInstance(DATABASE_URL)
                .getReference("users")
                .child(currentUser.getUid())
                .addListenerForSingleValueEvent(new ValueEventListener() {
                    @Override
                    public void onDataChange(@NonNull DataSnapshot snapshot) {
                        String cId = snapshot.child("courtId").getValue(String.class);
                        if (cId == null || cId.trim().isEmpty()) {
                            cId = snapshot.child("managedCourtId").getValue(String.class);
                        }
                        if (cId != null && !cId.trim().isEmpty()) {
                            ownerCourtId = cId.trim();
                            btnUpdateStatus.setEnabled(true);
                        } else {
                            ownerCourtId = null;
                            btnUpdateStatus.setEnabled(false);
                            Toast.makeText(ManageTimeSlotsActivity.this,
                                    "Bạn chưa chọn sân quản lý! Vui lòng vào Quản lý sân để chọn sân có sẵn trước.",
                                    Toast.LENGTH_LONG).show();
                        }
                    }

                    @Override
                    public void onCancelled(@NonNull DatabaseError error) {
                        Toast.makeText(ManageTimeSlotsActivity.this,
                                "Lỗi kiểm tra thông tin sân: " + error.getMessage(),
                                Toast.LENGTH_SHORT).show();
                    }
                });
    }

    // Logic khóa/mở khung giờ linh hoạt trên Firebase
    private void toggleTimeSlotStatus(String subCourtId, String timeSlot, boolean isLocked) {
        DatabaseReference slotRef = FirebaseDatabase.getInstance(DATABASE_URL)
                .getReference("TimeSlots")
                .child(ownerCourtId)
                .child(subCourtId)
                .child(timeSlot);

        slotRef.child("isLocked").setValue(isLocked)
                .addOnSuccessListener(aVoid -> {
                    String msg = isLocked ? "Đã khóa khung giờ: " + timeSlot : "Đã mở khung giờ: " + timeSlot;
                    Toast.makeText(this, msg, Toast.LENGTH_SHORT).show();
                })
                .addOnFailureListener(e -> Toast.makeText(this, "Lỗi cập nhật: " + e.getMessage(), Toast.LENGTH_SHORT).show());
    }
}