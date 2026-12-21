package com.example.badmintonbooking.ui.admin;

import android.os.Bundle;
import android.view.View;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.example.badmintonbooking.R;
import com.example.badmintonbooking.viewmodel.BookingViewModel;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.ValueEventListener;

import java.text.DecimalFormat;

public class AdminStatsActivity extends AppCompatActivity {

    private TextView tvSysTotalRevenue, tvSysRevenueNote;
    private TextView tvSysUsersSummary, tvSysCourtsSummary, tvSysBookingsSummary, tvSysCommunitySummary;

    private DatabaseReference rootRef;
    private ValueEventListener usersListener, courtsListener, bookingsListener, postsListener, reportsListener;

    private int totalPosts = 0, hiddenPosts = 0;
    private int totalReports = 0, pendingReports = 0, resolvedReports = 0;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_admin_stats);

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

        tvSysTotalRevenue = findViewById(R.id.tvSysTotalRevenue);
        tvSysRevenueNote = findViewById(R.id.tvSysRevenueNote);
        tvSysUsersSummary = findViewById(R.id.tvSysUsersSummary);
        tvSysCourtsSummary = findViewById(R.id.tvSysCourtsSummary);
        tvSysBookingsSummary = findViewById(R.id.tvSysBookingsSummary);
        tvSysCommunitySummary = findViewById(R.id.tvSysCommunitySummary);

        rootRef = FirebaseDatabase.getInstance(BookingViewModel.DATABASE_URL).getReference();
        observeSystemStats();
    }

    private void observeSystemStats() {
        // 1. Người dùng
        usersListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                int total = 0, players = 0, owners = 0, admins = 0, locked = 0, pendingOwners = 0;
                for (DataSnapshot u : snapshot.getChildren()) {
                    total++;
                    String role = u.child("role").getValue(String.class);
                    String status = u.child("status").getValue(String.class);
                    String approval = u.child("approvalStatus").getValue(String.class);

                    if ("ADMIN".equalsIgnoreCase(role)) admins++;
                    else if ("OWNER".equalsIgnoreCase(role)) {
                        owners++;
                        if ("PENDING".equalsIgnoreCase(approval)) pendingOwners++;
                    } else {
                        players++;
                    }

                    if ("LOCKED".equalsIgnoreCase(status)) locked++;
                }

                String text = "• Tổng tài khoản: " + total
                        + "\n• Người chơi (PLAYER): " + players
                        + "\n• Chủ sân (OWNER): " + owners + " (chờ duyệt: " + pendingOwners + ")"
                        + "\n• Quản trị viên (ADMIN): " + admins
                        + "\n• Tài khoản đang bị khóa: " + locked;
                tvSysUsersSummary.setText(text);
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {}
        };
        rootRef.child("users").addValueEventListener(usersListener);

        // 2. Cụm sân
        courtsListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                int total = 0, approved = 0, pending = 0, rejected = 0;
                for (DataSnapshot c : snapshot.getChildren()) {
                    total++;
                    String approval = c.child("approvalStatus").getValue(String.class);
                    if ("PENDING".equalsIgnoreCase(approval)) pending++;
                    else if ("REJECTED".equalsIgnoreCase(approval)) rejected++;
                    else approved++;
                }

                String text = "• Tổng số cụm sân: " + total
                        + "\n• Đã phê duyệt (đang hoạt động): " + approved
                        + "\n• Đang chờ duyệt: " + pending
                        + "\n• Đã từ chối: " + rejected;
                tvSysCourtsSummary.setText(text);
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {}
        };
        rootRef.child("courts").addValueEventListener(courtsListener);

        // 3. Đơn đặt sân & Doanh thu toàn hệ thống
        bookingsListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                int total = 0, pending = 0, confirmed = 0, completed = 0, cancelled = 0, rejected = 0;
                int paidOrCompleted = 0;
                double totalRevenue = 0.0;

                for (DataSnapshot b : snapshot.getChildren()) {
                    total++;
                    String status = b.child("status").getValue(String.class);
                    if (status == null) status = "PENDING";
                    String paySt = b.child("paymentStatus").getValue(String.class);

                    double price = 0.0;
                    Object pObj = b.child("totalPrice").getValue();
                    if (pObj instanceof Number) price = ((Number) pObj).doubleValue();

                    if ("PENDING".equalsIgnoreCase(status)) pending++;
                    else if ("CONFIRMED".equalsIgnoreCase(status)) confirmed++;
                    else if ("COMPLETED".equalsIgnoreCase(status)) completed++;
                    else if ("CANCELLED".equalsIgnoreCase(status)) cancelled++;
                    else if ("REJECTED".equalsIgnoreCase(status)) rejected++;

                    boolean isEndedBad = "CANCELLED".equalsIgnoreCase(status) || "REJECTED".equalsIgnoreCase(status);
                    if (!isEndedBad && ("PAID".equalsIgnoreCase(paySt) || "COMPLETED".equalsIgnoreCase(status))) {
                        totalRevenue += price;
                        paidOrCompleted++;
                    }
                }

                DecimalFormat df = new DecimalFormat("###,###,###");
                tvSysTotalRevenue.setText(df.format(totalRevenue) + " VNĐ");
                tvSysRevenueNote.setText("Tính trên " + paidOrCompleted + " đơn đã thanh toán / hoàn thành (tổng " + total + " đơn)");

                String text = "• Tổng số đơn đặt sân: " + total
                        + "\n• Chờ xác nhận (PENDING): " + pending
                        + "\n• Đã xác nhận (CONFIRMED): " + confirmed
                        + "\n• Đã hoàn thành (COMPLETED): " + completed
                        + "\n• Đã hủy (CANCELLED): " + cancelled
                        + "\n• Chủ sân từ chối (REJECTED): " + rejected;
                tvSysBookingsSummary.setText(text);
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {}
        };
        rootRef.child("bookings").addValueEventListener(bookingsListener);

        // 4. Bài đăng ghép sân
        postsListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                totalPosts = 0;
                hiddenPosts = 0;
                for (DataSnapshot p : snapshot.getChildren()) {
                    totalPosts++;
                    String st = p.child("approvalStatus").getValue(String.class);
                    if ("HIDDEN".equalsIgnoreCase(st) || "REJECTED".equalsIgnoreCase(st)) {
                        hiddenPosts++;
                    }
                }
                renderCommunitySummary();
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {}
        };
        rootRef.child("matchPosts").addValueEventListener(postsListener);

        // 5. Báo cáo vi phạm
        reportsListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                totalReports = 0;
                pendingReports = 0;
                resolvedReports = 0;
                for (DataSnapshot r : snapshot.getChildren()) {
                    totalReports++;
                    String st = r.child("status").getValue(String.class);
                    if (st == null || "PENDING".equalsIgnoreCase(st)) pendingReports++;
                    else if ("RESOLVED".equalsIgnoreCase(st)) resolvedReports++;
                }
                renderCommunitySummary();
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {}
        };
        rootRef.child("violationReports").addValueEventListener(reportsListener);
    }

    private void renderCommunitySummary() {
        String text = "• Tổng bài đăng ghép sân: " + totalPosts
                + " (đang hiển thị: " + Math.max(0, totalPosts - hiddenPosts) + ", đã ẩn: " + hiddenPosts + ")"
                + "\n• Tổng báo cáo vi phạm: " + totalReports
                + "\n• Báo cáo chưa xử lý (PENDING): " + pendingReports
                + "\n• Báo cáo đã xử lý (RESOLVED): " + resolvedReports;
        tvSysCommunitySummary.setText(text);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (rootRef != null) {
            if (usersListener != null) rootRef.child("users").removeEventListener(usersListener);
            if (courtsListener != null) rootRef.child("courts").removeEventListener(courtsListener);
            if (bookingsListener != null) rootRef.child("bookings").removeEventListener(bookingsListener);
            if (postsListener != null) rootRef.child("matchPosts").removeEventListener(postsListener);
            if (reportsListener != null) rootRef.child("violationReports").removeEventListener(reportsListener);
        }
    }
}
