package com.example.badmintonbooking.ui.owner;

import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.os.Bundle;
import android.view.View;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.badmintonbooking.R;
import com.example.badmintonbooking.adapter.HistoryAdapter;
import com.example.badmintonbooking.data.Booking;
import com.example.badmintonbooking.ui.QuanLyDonActivity;
import com.example.badmintonbooking.viewmodel.BookingViewModel;
import com.google.android.material.button.MaterialButton;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.ValueEventListener;

import java.text.DecimalFormat;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

public class OwnerRevenueActivity extends AppCompatActivity {

    private static final String FILTER_TODAY = "TODAY";
    private static final String FILTER_WEEK = "WEEK";
    private static final String FILTER_MONTH = "MONTH";
    private static final String FILTER_ALL = "ALL";

    private TextView tvRevenueCourtSubtitle, tvRealizedRevenue, tvRevenueOrderSummary;
    private TextView tvCountPending, tvCountConfirmed, tvCountCompleted, tvCountCancelled;
    private TextView tvRevenueListTitle, tvRevenueEmpty;
    private MaterialButton btnRevToday, btnRevWeek, btnRevMonth, btnRevAll;
    private RecyclerView rvRevenueBookings;

    private final List<DataSnapshot> allOwnerBookingSnapshots = new ArrayList<>();
    private final List<Booking> filteredBookings = new ArrayList<>();
    private HistoryAdapter adapter;

    private final Set<String> ownedCourtIds = new HashSet<>();
    private final Set<String> ownedCourtNamesLower = new HashSet<>();
    private String primaryCourtDisplayName = "Cụm sân của bạn";

    private String currentPeriodFilter = FILTER_ALL;
    private DatabaseReference rootRef, bookingsRef;
    private ValueEventListener bookingsListener;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_owner_revenue);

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

        tvRevenueCourtSubtitle = findViewById(R.id.tvRevenueCourtSubtitle);
        tvRealizedRevenue = findViewById(R.id.tvRealizedRevenue);
        tvRevenueOrderSummary = findViewById(R.id.tvRevenueOrderSummary);
        tvCountPending = findViewById(R.id.tvCountPending);
        tvCountConfirmed = findViewById(R.id.tvCountConfirmed);
        tvCountCompleted = findViewById(R.id.tvCountCompleted);
        tvCountCancelled = findViewById(R.id.tvCountCancelled);
        tvRevenueListTitle = findViewById(R.id.tvRevenueListTitle);
        tvRevenueEmpty = findViewById(R.id.tvRevenueEmpty);
        btnRevToday = findViewById(R.id.btnRevToday);
        btnRevWeek = findViewById(R.id.btnRevWeek);
        btnRevMonth = findViewById(R.id.btnRevMonth);
        btnRevAll = findViewById(R.id.btnRevAll);
        rvRevenueBookings = findViewById(R.id.rvRevenueBookings);

        rvRevenueBookings.setLayoutManager(new LinearLayoutManager(this));
        adapter = new HistoryAdapter(this, filteredBookings, booking ->
                startActivity(new Intent(OwnerRevenueActivity.this, QuanLyDonActivity.class)));
        rvRevenueBookings.setAdapter(adapter);

        btnRevToday.setOnClickListener(v -> setPeriodFilter(FILTER_TODAY));
        btnRevWeek.setOnClickListener(v -> setPeriodFilter(FILTER_WEEK));
        btnRevMonth.setOnClickListener(v -> setPeriodFilter(FILTER_MONTH));
        btnRevAll.setOnClickListener(v -> setPeriodFilter(FILTER_ALL));
        updatePeriodButtonsUI();

        rootRef = FirebaseDatabase.getInstance(BookingViewModel.DATABASE_URL).getReference();
        bookingsRef = rootRef.child("bookings");

        loadOwnerCourtsThenBookings();
    }

    private void setPeriodFilter(String filter) {
        currentPeriodFilter = filter;
        updatePeriodButtonsUI();
        recalculateAndRender();
    }

    private void updatePeriodButtonsUI() {
        styleFilterButton(btnRevToday, FILTER_TODAY.equals(currentPeriodFilter));
        styleFilterButton(btnRevWeek, FILTER_WEEK.equals(currentPeriodFilter));
        styleFilterButton(btnRevMonth, FILTER_MONTH.equals(currentPeriodFilter));
        styleFilterButton(btnRevAll, FILTER_ALL.equals(currentPeriodFilter));
    }

    private void styleFilterButton(MaterialButton btn, boolean active) {
        if (btn == null) return;
        int primary = ContextCompat.getColor(this, R.color.brand_primary);
        int surface = ContextCompat.getColor(this, R.color.bg_surface);
        int textSecondary = ContextCompat.getColor(this, R.color.text_secondary);
        int border = ContextCompat.getColor(this, R.color.border_default);

        if (active) {
            btn.setBackgroundTintList(ColorStateList.valueOf(primary));
            btn.setTextColor(Color.WHITE);
            btn.setStrokeColor(ColorStateList.valueOf(primary));
        } else {
            btn.setBackgroundTintList(ColorStateList.valueOf(surface));
            btn.setTextColor(textSecondary);
            btn.setStrokeColor(ColorStateList.valueOf(border));
        }
    }

    private void loadOwnerCourtsThenBookings() {
        FirebaseUser currentUser = FirebaseAuth.getInstance().getCurrentUser();
        if (currentUser == null) {
            Toast.makeText(this, "Vui lòng đăng nhập tài khoản Chủ sân!", Toast.LENGTH_SHORT).show();
            finish();
            return;
        }

        final String uid = currentUser.getUid();
        final String email = currentUser.getEmail();

        rootRef.child("users").child(uid).addListenerForSingleValueEvent(new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot userSnap) {
                ownedCourtIds.clear();
                ownedCourtNamesLower.clear();

                String cId = userSnap.child("courtId").getValue(String.class);
                if (cId == null || cId.trim().isEmpty()) {
                    cId = userSnap.child("managedCourtId").getValue(String.class);
                }
                if (cId != null && !cId.trim().isEmpty()) {
                    ownedCourtIds.add(cId.trim().toLowerCase());
                }

                String cName = userSnap.child("courtName").getValue(String.class);
                if (cName == null || cName.trim().isEmpty()) {
                    cName = userSnap.child("managedCourtName").getValue(String.class);
                }
                if (cName != null && !cName.trim().isEmpty()) {
                    primaryCourtDisplayName = cName.trim();
                    ownedCourtNamesLower.add(cName.trim().toLowerCase());
                }

                // Quét thêm node courts/ cho các sân có ownerId / ownerEmail khớp
                rootRef.child("courts").addListenerForSingleValueEvent(new ValueEventListener() {
                    @Override
                    public void onDataChange(@NonNull DataSnapshot courtsSnap) {
                        for (DataSnapshot cSnap : courtsSnap.getChildren()) {
                            String cOwnerId = cSnap.child("ownerId").getValue(String.class);
                            String cOwnerEmail = cSnap.child("ownerEmail").getValue(String.class);
                            boolean isMine = (cOwnerId != null && cOwnerId.equals(uid))
                                    || (email != null && cOwnerEmail != null && cOwnerEmail.equalsIgnoreCase(email));
                            if (isMine) {
                                if (cSnap.getKey() != null) {
                                    ownedCourtIds.add(cSnap.getKey().trim().toLowerCase());
                                }
                                String dbName = cSnap.child("courtName").getValue(String.class);
                                if (dbName != null && !dbName.trim().isEmpty()) {
                                    ownedCourtNamesLower.add(dbName.trim().toLowerCase());
                                    if ("Cụm sân của bạn".equals(primaryCourtDisplayName)) {
                                        primaryCourtDisplayName = dbName.trim();
                                    }
                                }
                            }
                        }

                        if (ownedCourtIds.isEmpty() && ownedCourtNamesLower.isEmpty()) {
                            tvRevenueCourtSubtitle.setText("Chưa thiết lập cụm sân");
                            tvRevenueEmpty.setText("Bạn chưa gắn cụm sân nào để thống kê doanh thu.");
                            tvRevenueEmpty.setVisibility(View.VISIBLE);
                            return;
                        }

                        tvRevenueCourtSubtitle.setText(primaryCourtDisplayName
                                + (ownedCourtIds.size() > 1 ? " (+" + (ownedCourtIds.size() - 1) + " sân)" : ""));
                        listenOwnerBookings();
                    }

                    @Override
                    public void onCancelled(@NonNull DatabaseError error) {
                        listenOwnerBookings();
                    }
                });
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                Toast.makeText(OwnerRevenueActivity.this, "Lỗi tải thông tin chủ sân!", Toast.LENGTH_SHORT).show();
            }
        });
    }

    private void listenOwnerBookings() {
        if (bookingsListener != null) {
            bookingsRef.removeEventListener(bookingsListener);
        }

        bookingsListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                allOwnerBookingSnapshots.clear();
                for (DataSnapshot item : snapshot.getChildren()) {
                    String bCourtName = item.child("courtId").getValue(String.class);
                    String bActualCourtId = item.child("actualCourtId").getValue(String.class);
                    if (belongsToMyCourts(bCourtName, bActualCourtId)) {
                        allOwnerBookingSnapshots.add(item);
                    }
                }
                recalculateAndRender();
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                Toast.makeText(OwnerRevenueActivity.this, "Lỗi tải dữ liệu đơn: " + error.getMessage(), Toast.LENGTH_SHORT).show();
            }
        };
        bookingsRef.addValueEventListener(bookingsListener);
    }

    private boolean belongsToMyCourts(String bookingCourtName, String bookingActualCourtId) {
        if (bookingActualCourtId != null && ownedCourtIds.contains(bookingActualCourtId.trim().toLowerCase())) {
            return true;
        }
        if (bookingCourtName != null) {
            String lower = bookingCourtName.trim().toLowerCase();
            for (String myName : ownedCourtNamesLower) {
                if (lower.contains(myName) || myName.contains(lower)) {
                    return true;
                }
            }
        }
        return false;
    }

    private void recalculateAndRender() {
        filteredBookings.clear();

        double realizedRevenue = 0.0;
        int paidOrCompletedCount = 0;
        int countPending = 0;
        int countConfirmed = 0;
        int countCompleted = 0;
        int countCancelledOrRejected = 0;

        for (DataSnapshot item : allOwnerBookingSnapshots) {
            if (!matchesPeriodFilter(item)) continue;

            String status = item.child("status").getValue(String.class);
            if (status == null) status = "PENDING";
            String paymentStatus = item.child("paymentStatus").getValue(String.class);
            if (paymentStatus == null) paymentStatus = "UNPAID";

            double price = 0.0;
            Object pObj = item.child("totalPrice").getValue();
            if (pObj instanceof Number) price = ((Number) pObj).doubleValue();

            if ("PENDING".equalsIgnoreCase(status)) countPending++;
            else if ("CONFIRMED".equalsIgnoreCase(status)) countConfirmed++;
            else if ("COMPLETED".equalsIgnoreCase(status)) countCompleted++;
            else if ("CANCELLED".equalsIgnoreCase(status) || "REJECTED".equalsIgnoreCase(status)) {
                countCancelledOrRejected++;
            }

            boolean isCanceled = "CANCELLED".equalsIgnoreCase(status) || "REJECTED".equalsIgnoreCase(status);
            if (!isCanceled && ("PAID".equalsIgnoreCase(paymentStatus) || "COMPLETED".equalsIgnoreCase(status))) {
                realizedRevenue += price;
                paidOrCompletedCount++;
            }

            String bId = item.child("bookingId").getValue(String.class);
            if (bId == null) bId = item.getKey();
            String bCourtName = item.child("courtId").getValue(String.class);
            String email = item.child("userEmail").getValue(String.class);
            String dateStr = item.child("date").getValue(String.class);

            long ts = 0;
            Object tsObj = item.child("timestamp").getValue();
            if (tsObj instanceof Number) ts = ((Number) tsObj).longValue();

            String paySuffix = "";
            if ("PAID".equalsIgnoreCase(paymentStatus)) paySuffix = " • Đã TT";
            else if ("DEPOSITED".equalsIgnoreCase(paymentStatus)) paySuffix = " • Đã cọc";

            String displayTitle = (bCourtName != null ? bCourtName : primaryCourtDisplayName)
                    + (dateStr != null && !dateStr.isEmpty() ? " (" + dateStr + ")" : "")
                    + paySuffix;

            Booking b = new Booking(bId, displayTitle, email, price, null, ts);
            b.setStatus(status);
            filteredBookings.add(b);
        }

        Collections.reverse(filteredBookings);
        adapter.notifyDataSetChanged();

        DecimalFormat formatter = new DecimalFormat("###,###,###");
        tvRealizedRevenue.setText(formatter.format(realizedRevenue) + " VNĐ");
        tvRevenueOrderSummary.setText(paidOrCompletedCount + " đơn đã thanh toán/hoàn thành • Tổng "
                + filteredBookings.size() + " đơn trong kỳ");

        tvCountPending.setText(String.valueOf(countPending));
        tvCountConfirmed.setText(String.valueOf(countConfirmed));
        tvCountCompleted.setText(String.valueOf(countCompleted));
        tvCountCancelled.setText(String.valueOf(countCancelledOrRejected));

        tvRevenueListTitle.setText("Chi tiết đơn trong kỳ (" + filteredBookings.size() + " đơn)");
        tvRevenueEmpty.setVisibility(filteredBookings.isEmpty() ? View.VISIBLE : View.GONE);
    }

    private boolean matchesPeriodFilter(DataSnapshot item) {
        if (FILTER_ALL.equals(currentPeriodFilter)) return true;

        Calendar bookingCal = extractBookingCalendar(item);
        if (bookingCal == null) return false;

        Calendar now = Calendar.getInstance();
        now.setFirstDayOfWeek(Calendar.MONDAY);
        bookingCal.setFirstDayOfWeek(Calendar.MONDAY);

        if (FILTER_TODAY.equals(currentPeriodFilter)) {
            return now.get(Calendar.YEAR) == bookingCal.get(Calendar.YEAR)
                    && now.get(Calendar.DAY_OF_YEAR) == bookingCal.get(Calendar.DAY_OF_YEAR);
        } else if (FILTER_WEEK.equals(currentPeriodFilter)) {
            return now.get(Calendar.YEAR) == bookingCal.get(Calendar.YEAR)
                    && now.get(Calendar.WEEK_OF_YEAR) == bookingCal.get(Calendar.WEEK_OF_YEAR);
        } else if (FILTER_MONTH.equals(currentPeriodFilter)) {
            return now.get(Calendar.YEAR) == bookingCal.get(Calendar.YEAR)
                    && now.get(Calendar.MONTH) == bookingCal.get(Calendar.MONTH);
        }
        return true;
    }

    private Calendar extractBookingCalendar(DataSnapshot item) {
        String dateStr = item.child("date").getValue(String.class);
        if (dateStr != null && !dateStr.trim().isEmpty()) {
            try {
                Date parsed = new SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).parse(dateStr.trim());
                if (parsed != null) {
                    Calendar c = Calendar.getInstance();
                    c.setTime(parsed);
                    return c;
                }
            } catch (Exception ignored) {}
        }

        Object tsObj = item.child("timestamp").getValue();
        if (tsObj instanceof Number && ((Number) tsObj).longValue() > 0) {
            Calendar c = Calendar.getInstance();
            c.setTimeInMillis(((Number) tsObj).longValue());
            return c;
        }
        return null;
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (bookingsRef != null && bookingsListener != null) {
            bookingsRef.removeEventListener(bookingsListener);
        }
    }
}
