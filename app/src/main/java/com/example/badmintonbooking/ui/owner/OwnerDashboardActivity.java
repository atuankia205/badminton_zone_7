package com.example.badmintonbooking.ui.owner;

import android.content.Intent;
import android.os.Bundle;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.RecyclerView;

import com.example.badmintonbooking.R;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.ValueEventListener;

public class OwnerDashboardActivity extends AppCompatActivity {

    private static final String DATABASE_URL =
            "https://badminton-booking-9e3a2-default-rtdb.asia-southeast1.firebasedatabase.app/";

    // Khai báo các thành phần giao diện mới
    private LinearLayout btnActionAddCourt, btnActionManageSchedule, btnActionScanQr;
    private TextView tvBusinessName, tvTotalBookings, tvTotalRevenue, tvViewAllBookings;
    private RecyclerView rvUpcomingBookings;

    private String currentCourtId = null;
    private String currentCourtName = null;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_owner_dashboard);

        // 1. Ánh xạ dữ liệu
        tvBusinessName = findViewById(R.id.tv_business_name);
        tvTotalBookings = findViewById(R.id.tv_total_bookings);
        tvTotalRevenue = findViewById(R.id.tv_total_revenue);
        btnActionAddCourt = findViewById(R.id.btn_action_add_court);
        btnActionManageSchedule = findViewById(R.id.btn_action_manage_schedule);
        btnActionScanQr = findViewById(R.id.btn_action_scan_qr);
        tvViewAllBookings = findViewById(R.id.tv_view_all_bookings);
        rvUpcomingBookings = findViewById(R.id.rv_upcoming_bookings);

        if (tvBusinessName != null) {
            tvBusinessName.setText("Chưa thiết lập sân");
        }

        loadOwnerCourtInfo();

        // 2. Thiết lập sự kiện chuyển trang

        // Mở trang Quản lý Sân
        btnActionAddCourt.setOnClickListener(v -> {
            Intent intent = new Intent(OwnerDashboardActivity.this, ManageCourtsActivity.class);
            if (currentCourtId != null && !currentCourtId.isEmpty()) {
                intent.putExtra("COURT_ID", currentCourtId);
            }
            if (currentCourtName != null && !currentCourtName.isEmpty()) {
                intent.putExtra("COURT_NAME", currentCourtName);
            }
            startActivity(intent);
        });

        // Mở trang Đóng/Mở Lịch (Khung giờ)
        btnActionManageSchedule.setOnClickListener(v -> {
            Intent intent = new Intent(OwnerDashboardActivity.this, ManageTimeSlotsActivity.class);
            startActivity(intent);
        });

        // Tính năng quét QR (Dự phòng cho tương lai)
        btnActionScanQr.setOnClickListener(v -> {
            Toast.makeText(this, "Tính năng Quét QR Check-in đang được phát triển!", Toast.LENGTH_SHORT).show();
        });

        // Nút xem tất cả đơn đặt sân
        tvViewAllBookings.setOnClickListener(v -> {
            Toast.makeText(this, "Chuyển đến danh sách toàn bộ đơn hàng...", Toast.LENGTH_SHORT).show();
            // Tương lai bạn có thể Intent sang HistoryActivity ở đây
        });
    }

    private void loadOwnerCourtInfo() {
        FirebaseUser currentUser = FirebaseAuth.getInstance().getCurrentUser();
        if (currentUser == null) return;

        DatabaseReference userRef = FirebaseDatabase.getInstance(DATABASE_URL)
                .getReference("users")
                .child(currentUser.getUid());

        userRef.addValueEventListener(new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                if (!snapshot.exists()) return;

                String cId = snapshot.child("courtId").getValue(String.class);
                if (cId == null || cId.trim().isEmpty()) {
                    cId = snapshot.child("managedCourtId").getValue(String.class);
                }
                currentCourtId = (cId != null && !cId.trim().isEmpty()) ? cId.trim() : null;

                String cName = snapshot.child("courtName").getValue(String.class);
                if (cName == null || cName.trim().isEmpty()) {
                    cName = snapshot.child("managedCourtName").getValue(String.class);
                }
                currentCourtName = (cName != null && !cName.trim().isEmpty()) ? cName.trim() : null;

                if (tvBusinessName != null) {
                    if (currentCourtId != null) {
                        tvBusinessName.setText(currentCourtName != null ? currentCourtName : currentCourtId);
                    } else {
                        tvBusinessName.setText("Chưa thiết lập sân");
                    }
                }
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                // Giữ trạng thái hiện tại
            }
        });
    }
}