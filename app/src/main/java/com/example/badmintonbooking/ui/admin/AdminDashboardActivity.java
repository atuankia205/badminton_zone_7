package com.example.badmintonbooking.ui.admin;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.example.badmintonbooking.R;
import com.example.badmintonbooking.ui.LoginActivity;
import com.example.badmintonbooking.ui.MainActivity;
import com.example.badmintonbooking.viewmodel.BookingViewModel;
import com.google.android.material.button.MaterialButton;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.ValueEventListener;

public class AdminDashboardActivity extends AppCompatActivity {

    private TextView tvAdminSubtitle, tvAdminPendingOwners, tvAdminPendingCourts,
            tvAdminPendingReports, tvAdminTotalUsers;

    private DatabaseReference rootRef;
    private ValueEventListener usersListener, courtsListener, reportsListener;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_admin_dashboard);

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

        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null) {
            Toast.makeText(this, "Vui lòng đăng nhập tài khoản Quản trị viên!", Toast.LENGTH_SHORT).show();
            startActivity(new Intent(this, LoginActivity.class));
            finish();
            return;
        }

        tvAdminSubtitle = findViewById(R.id.tvAdminSubtitle);
        tvAdminPendingOwners = findViewById(R.id.tvAdminPendingOwners);
        tvAdminPendingCourts = findViewById(R.id.tvAdminPendingCourts);
        tvAdminPendingReports = findViewById(R.id.tvAdminPendingReports);
        tvAdminTotalUsers = findViewById(R.id.tvAdminTotalUsers);

        if (user.getEmail() != null) {
            tvAdminSubtitle.setText(user.getEmail());
        }

        LinearLayout btnAdminUsers = findViewById(R.id.btnAdminUsers);
        LinearLayout btnAdminApproveOwners = findViewById(R.id.btnAdminApproveOwners);
        LinearLayout btnAdminApproveCourts = findViewById(R.id.btnAdminApproveCourts);
        LinearLayout btnAdminModeration = findViewById(R.id.btnAdminModeration);
        LinearLayout btnAdminReports = findViewById(R.id.btnAdminReports);
        LinearLayout btnAdminStats = findViewById(R.id.btnAdminStats);
        MaterialButton btnAdminViewAsPlayer = findViewById(R.id.btnAdminViewAsPlayer);
        MaterialButton btnAdminLogout = findViewById(R.id.btnAdminLogout);

        btnAdminUsers.setOnClickListener(v -> startActivity(new Intent(this, AdminUsersActivity.class)));
        btnAdminApproveOwners.setOnClickListener(v -> startActivity(new Intent(this, AdminApproveOwnersActivity.class)));
        btnAdminApproveCourts.setOnClickListener(v -> startActivity(new Intent(this, AdminApproveCourtsActivity.class)));
        btnAdminModeration.setOnClickListener(v -> startActivity(new Intent(this, AdminModerationActivity.class)));
        btnAdminReports.setOnClickListener(v -> startActivity(new Intent(this, AdminReportsActivity.class)));
        btnAdminStats.setOnClickListener(v -> startActivity(new Intent(this, AdminStatsActivity.class)));

        btnAdminViewAsPlayer.setOnClickListener(v -> startActivity(new Intent(this, MainActivity.class)));

        btnAdminLogout.setOnClickListener(v -> {
            detachListeners();
            getSharedPreferences("LOGIN_PREFS", MODE_PRIVATE).edit().clear().apply();
            FirebaseAuth.getInstance().signOut();
            Intent intent = new Intent(this, LoginActivity.class);
            intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
            startActivity(intent);
            finish();
        });

        rootRef = FirebaseDatabase.getInstance(BookingViewModel.DATABASE_URL).getReference();
        observeQuickSummary();
    }

    private void observeQuickSummary() {
        usersListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                int totalUsers = 0;
                int pendingOwners = 0;
                for (DataSnapshot u : snapshot.getChildren()) {
                    totalUsers++;
                    String role = u.child("role").getValue(String.class);
                    String approval = u.child("approvalStatus").getValue(String.class);
                    if ("OWNER".equalsIgnoreCase(role) && "PENDING".equalsIgnoreCase(approval)) {
                        pendingOwners++;
                    }
                }
                tvAdminTotalUsers.setText(String.valueOf(totalUsers));
                tvAdminPendingOwners.setText(String.valueOf(pendingOwners));
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {}
        };
        rootRef.child("users").addValueEventListener(usersListener);

        courtsListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                int pendingCourts = 0;
                for (DataSnapshot c : snapshot.getChildren()) {
                    String approval = c.child("approvalStatus").getValue(String.class);
                    if ("PENDING".equalsIgnoreCase(approval)) {
                        pendingCourts++;
                    }
                }
                tvAdminPendingCourts.setText(String.valueOf(pendingCourts));
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {}
        };
        rootRef.child("courts").addValueEventListener(courtsListener);

        reportsListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                int pendingReports = 0;
                for (DataSnapshot r : snapshot.getChildren()) {
                    String st = r.child("status").getValue(String.class);
                    if (st == null || "PENDING".equalsIgnoreCase(st)) {
                        pendingReports++;
                    }
                }
                tvAdminPendingReports.setText(String.valueOf(pendingReports));
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {}
        };
        rootRef.child("violationReports").addValueEventListener(reportsListener);
    }

    private void detachListeners() {
        if (rootRef != null) {
            if (usersListener != null) rootRef.child("users").removeEventListener(usersListener);
            if (courtsListener != null) rootRef.child("courts").removeEventListener(courtsListener);
            if (reportsListener != null) rootRef.child("violationReports").removeEventListener(reportsListener);
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        detachListeners();
    }
}
