package com.example.badmintonbooking.ui.owner;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.badmintonbooking.R;
import com.example.badmintonbooking.adapter.HistoryAdapter;
import com.example.badmintonbooking.data.Booking;
import com.example.badmintonbooking.ui.LoginActivity;
import com.example.badmintonbooking.ui.MainActivity;
import com.example.badmintonbooking.ui.QuanLyDonActivity;
import com.google.android.material.button.MaterialButton;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.ValueEventListener;

import java.text.DecimalFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class OwnerDashboardActivity extends AppCompatActivity {

    private static final String DATABASE_URL =
            "https://badminton-booking-9e3a2-default-rtdb.asia-southeast1.firebasedatabase.app/";

    private LinearLayout btnActionAddCourt, btnActionManageSchedule, btnActionManageBookings,
            btnActionScanQr, btnActionRevenue, btnActionReviews;
    private TextView tvBusinessName, tvTotalBookings, tvTotalRevenue, tvViewAllBookings, tvEmptyBookings;
    private RecyclerView rvUpcomingBookings;
    private MaterialButton btnOwnerLogout;

    private HistoryAdapter bookingsAdapter;
    private final List<Booking> recentBookings = new ArrayList<>();

    private DatabaseReference userRef, bookingsRef;
    private ValueEventListener userListener, bookingsListener;

    private String currentCourtId = null;
    private String currentCourtName = null;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_owner_dashboard);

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

        // 1. Ánh xạ view
        tvBusinessName = findViewById(R.id.tv_business_name);
        tvTotalBookings = findViewById(R.id.tv_total_bookings);
        tvTotalRevenue = findViewById(R.id.tv_total_revenue);
        tvEmptyBookings = findViewById(R.id.tv_empty_bookings);
        btnActionAddCourt = findViewById(R.id.btn_action_add_court);
        btnActionManageSchedule = findViewById(R.id.btn_action_manage_schedule);
        btnActionManageBookings = findViewById(R.id.btn_action_manage_bookings);
        btnActionScanQr = findViewById(R.id.btn_action_scan_qr);
        btnActionRevenue = findViewById(R.id.btn_action_revenue);
        btnActionReviews = findViewById(R.id.btn_action_reviews);
        tvViewAllBookings = findViewById(R.id.tv_view_all_bookings);
        rvUpcomingBookings = findViewById(R.id.rv_upcoming_bookings);
        btnOwnerLogout = findViewById(R.id.btn_owner_logout);
        ImageView ivNotifications = findViewById(R.id.iv_notifications);

        if (tvBusinessName != null) {
            tvBusinessName.setText("Chưa thiết lập sân");
        }

        // 2. Cấu hình danh sách đơn gần đây
        rvUpcomingBookings.setLayoutManager(new LinearLayoutManager(this));
        bookingsAdapter = new HistoryAdapter(this, recentBookings, booking ->
                startActivity(new Intent(OwnerDashboardActivity.this, QuanLyDonActivity.class)));
        rvUpcomingBookings.setAdapter(bookingsAdapter);

        // 3. Sự kiện điều hướng đầy đủ cho Chủ sân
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

        btnActionManageSchedule.setOnClickListener(v ->
                startActivity(new Intent(OwnerDashboardActivity.this, ManageTimeSlotsActivity.class)));

        if (btnActionManageBookings != null) {
            btnActionManageBookings.setOnClickListener(v ->
                    startActivity(new Intent(OwnerDashboardActivity.this, QuanLyDonActivity.class)));
        }

        // Nút "Xem như Người chơi" để chuyển sang MainActivity không bị kẹt khi demo
        if (btnActionScanQr != null) {
            btnActionScanQr.setOnClickListener(v ->
                    startActivity(new Intent(OwnerDashboardActivity.this, MainActivity.class)));
        }

        if (btnActionRevenue != null) {
            btnActionRevenue.setOnClickListener(v ->
                    startActivity(new Intent(OwnerDashboardActivity.this, OwnerRevenueActivity.class)));
        }

        if (btnActionReviews != null) {
            btnActionReviews.setOnClickListener(v ->
                    startActivity(new Intent(OwnerDashboardActivity.this, OwnerReviewsActivity.class)));
        }

        if (tvViewAllBookings != null) {
            tvViewAllBookings.setOnClickListener(v ->
                    startActivity(new Intent(OwnerDashboardActivity.this, QuanLyDonActivity.class)));
        }

        if (ivNotifications != null) {
            ivNotifications.setOnClickListener(v ->
                    startActivity(new Intent(OwnerDashboardActivity.this, QuanLyDonActivity.class)));
        }

        if (btnOwnerLogout != null) {
            btnOwnerLogout.setOnClickListener(v -> {
                detachListeners();
                getSharedPreferences("LOGIN_PREFS", MODE_PRIVATE).edit().clear().apply();
                FirebaseAuth.getInstance().signOut();
                Intent intent = new Intent(OwnerDashboardActivity.this, LoginActivity.class);
                intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
                startActivity(intent);
                finish();
            });
        }

        loadOwnerCourtInfo();
    }

    private void loadOwnerCourtInfo() {
        FirebaseUser currentUser = FirebaseAuth.getInstance().getCurrentUser();
        if (currentUser == null) {
            Toast.makeText(this, "Vui lòng đăng nhập tài khoản Chủ sân!", Toast.LENGTH_SHORT).show();
            startActivity(new Intent(this, LoginActivity.class));
            finish();
            return;
        }

        userRef = FirebaseDatabase.getInstance(DATABASE_URL)
                .getReference("users")
                .child(currentUser.getUid());

        userListener = new ValueEventListener() {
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

                loadOwnerBookingsRealtime();
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {}
        };
        userRef.addValueEventListener(userListener);
    }

    private void loadOwnerBookingsRealtime() {
        if (bookingsRef != null && bookingsListener != null) {
            bookingsRef.removeEventListener(bookingsListener);
        }

        if (currentCourtId == null && currentCourtName == null) {
            recentBookings.clear();
            bookingsAdapter.notifyDataSetChanged();
            updateStatsUI(0, 0);
            return;
        }

        bookingsRef = FirebaseDatabase.getInstance(DATABASE_URL).getReference("bookings");
        bookingsListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                recentBookings.clear();
                int totalCount = 0;
                double totalRev = 0;

                for (DataSnapshot item : snapshot.getChildren()) {
                    String bCourtName = item.child("courtId").getValue(String.class);
                    String bActualCourtId = item.child("actualCourtId").getValue(String.class);
                    if (!belongsToMyCourt(bCourtName, bActualCourtId)) continue;

                    String bId = item.child("bookingId").getValue(String.class);
                    if (bId == null) bId = item.getKey();

                    String email = item.child("userEmail").getValue(String.class);
                    String status = item.child("status").getValue(String.class);
                    if (status == null) status = "PENDING";

                    double price = 0;
                    Object pObj = item.child("totalPrice").getValue();
                    if (pObj instanceof Number) price = ((Number) pObj).doubleValue();

                    long ts = 0;
                    Object tsObj = item.child("timestamp").getValue();
                    if (tsObj instanceof Number) ts = ((Number) tsObj).longValue();

                    totalCount++;
                    if (!"CANCELLED".equalsIgnoreCase(status) && !"REJECTED".equalsIgnoreCase(status)) {
                        totalRev += price;
                    }

                    Booking b = new Booking(
                            bId,
                            bCourtName != null ? bCourtName : (currentCourtName != null ? currentCourtName : currentCourtId),
                            email,
                            price,
                            null,
                            ts
                    );
                    b.setStatus(status);
                    recentBookings.add(b);
                }

                Collections.reverse(recentBookings);
                if (recentBookings.size() > 5) {
                    recentBookings.subList(5, recentBookings.size()).clear();
                }

                bookingsAdapter.notifyDataSetChanged();
                updateStatsUI(totalCount, totalRev);
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {}
        };
        bookingsRef.addValueEventListener(bookingsListener);
    }

    private boolean belongsToMyCourt(String bookingCourtName, String bookingActualCourtId) {
        if (currentCourtId != null && bookingActualCourtId != null
                && currentCourtId.trim().equalsIgnoreCase(bookingActualCourtId.trim())) {
            return true;
        }
        if (currentCourtName != null && bookingCourtName != null) {
            String myName = currentCourtName.trim().toLowerCase();
            String bName = bookingCourtName.trim().toLowerCase();
            return bName.contains(myName) || myName.contains(bName);
        }
        return false;
    }

    private void updateStatsUI(int totalCount, double totalRev) {
        if (tvTotalBookings != null) {
            tvTotalBookings.setText(String.valueOf(totalCount));
        }
        if (tvTotalRevenue != null) {
            tvTotalRevenue.setText(new DecimalFormat("###,###,###").format(totalRev) + "đ");
        }
        if (tvEmptyBookings != null) {
            tvEmptyBookings.setVisibility(recentBookings.isEmpty() ? View.VISIBLE : View.GONE);
        }
    }

    private void detachListeners() {
        if (userRef != null && userListener != null) {
            userRef.removeEventListener(userListener);
            userListener = null;
        }
        if (bookingsRef != null && bookingsListener != null) {
            bookingsRef.removeEventListener(bookingsListener);
            bookingsListener = null;
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        detachListeners();
    }
}