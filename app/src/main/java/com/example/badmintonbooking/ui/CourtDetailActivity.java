package com.example.badmintonbooking.ui;

import android.os.Bundle;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.badmintonbooking.R;
import com.example.badmintonbooking.adapter.TimeSlotAdapter;
import com.example.badmintonbooking.data.TimeSlot;
import com.example.badmintonbooking.viewmodel.BookingViewModel;
import com.google.android.material.button.MaterialButton;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.database.*;

import java.text.DecimalFormat;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class CourtDetailActivity extends AppCompatActivity {

    private RecyclerView rvTimeSlots;
    private TimeSlotAdapter timeSlotAdapter;
    private List<TimeSlot> timeSlotList;
    private TextView tvTotalPrice, tvDetailCourtName, tvSelectedSubCourt, tvSelectedDate, tvCourtLayoutCaption;
    private LinearLayout layoutSubCourts, layoutDates;
    private MaterialButton btnBookCourt;
    private String courtId, courtName;
    private DatabaseReference mDatabase;
    private BookingViewModel bookingViewModel;
    private String selectedDate;
    private String selectedSubCourt = "Sân 1";

    // Đồng bộ động từ node courts/{courtId} trên Firebase (bao gồm bảng giá theo khung giờ)
    private int totalSubCourts = 6;
    private double courtNormalPrice = 80000.0;
    private double courtPeakPrice = 80000.0;
    private int peakStartHour = 17;
    private int peakEndHour = 21;
    private boolean hasLoadedCourtPrice = false;
    private final List<String> subCourtNames = new ArrayList<>();

    private DatabaseReference courtInfoRef;
    private ValueEventListener courtInfoListener;

    private DatabaseReference currentSlotsRef;
    private ValueEventListener currentSlotsListener;

    // Lớp chứa dữ liệu của 7 ngày trong tuần
    public static class DayItem {
        String dbDate;      // Định dạng lưu Firebase: "2026-09-04"
        String displayDay;  // "Hôm nay", "Thứ Bảy", "Chủ Nhật"...
        String displayDate; // "04/09", "05/09"...

        public DayItem(String dbDate, String displayDay, String displayDate) {
            this.dbDate = dbDate;
            this.displayDay = displayDay;
            this.displayDate = displayDate;
        }
    }

    private final List<DayItem> weekDays = new ArrayList<>();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_court_detail);

        android.view.View headerLayout = findViewById(R.id.headerLayout);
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

        courtName = getIntent().getStringExtra("COURT_NAME");
        courtId = getIntent().getStringExtra("COURT_ID");
        double passedPrice = getIntent().getDoubleExtra("COURT_PRICE", 0.0);
        if (passedPrice > 0) {
            courtNormalPrice = passedPrice;
            courtPeakPrice = passedPrice;
        }
        if (courtId == null || courtId.isEmpty()) courtId = "court_02";
        if (courtName == null || courtName.isEmpty()) courtName = "Sân Cầu Lông ĐH Công Nghiệp";

        tvDetailCourtName = findViewById(R.id.tvDetailCourtName);
        tvTotalPrice = findViewById(R.id.tvTotalPrice);
        rvTimeSlots = findViewById(R.id.rvTimeSlots);
        tvSelectedSubCourt = findViewById(R.id.tvSelectedSubCourt);
        tvCourtLayoutCaption = findViewById(R.id.tvCourtLayoutCaption);
        layoutSubCourts = findViewById(R.id.layoutSubCourts);
        tvSelectedDate = findViewById(R.id.tvSelectedDate);
        layoutDates = findViewById(R.id.layoutDates);
        btnBookCourt = findViewById(R.id.btnBookCourt);
        ImageView ivBack = findViewById(R.id.ivBack);
        ImageView ivReportCourt = findViewById(R.id.ivReportCourt);

        if (tvDetailCourtName != null) tvDetailCourtName.setText(courtName);
        if (ivBack != null) ivBack.setOnClickListener(v -> finish());
        if (ivReportCourt != null) {
            ivReportCourt.setOnClickListener(v -> ViolationReportDialogHelper.show(
                    CourtDetailActivity.this,
                    ViolationReportDialogHelper.TARGET_TYPE_COURT,
                    courtId,
                    courtName
            ));
        }

        bookingViewModel = new ViewModelProvider(this).get(BookingViewModel.class);
        mDatabase = FirebaseDatabase.getInstance(BookingViewModel.DATABASE_URL).getReference();

        // 1. Khởi tạo danh sách sân con ban đầu, sau đó tự động cập nhật realtime từ courts/{courtId}
        rebuildSubCourts(totalSubCourts);

        // 2. Khởi tạo 7 ngày trong tuần theo thời gian thực
        selectedDate = new SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(new Date());
        setupWeekDays();

        // 3. Khởi tạo danh sách khung giờ cuộn ngang
        rvTimeSlots.setLayoutManager(new LinearLayoutManager(this, LinearLayoutManager.HORIZONTAL, false));
        timeSlotList = new ArrayList<>();
        timeSlotAdapter = new TimeSlotAdapter(this, timeSlotList, this::calculateTotalPrice);
        rvTimeSlots.setAdapter(timeSlotAdapter);

        // 4. Lắng nghe realtime totalCourts và price từ node courts/{courtId}
        loadCourtInfoRealtime();

        // 5. Tải lịch khung giờ realtime trên path chuẩn timeSlots/{courtId}/{subCourt}/{date}
        loadSlotsForCourt(courtId, selectedDate);

        // 6. Nút Đặt sân (dùng Firebase Transaction chống đặt trùng)
        if (btnBookCourt != null) {
            btnBookCourt.setOnClickListener(v -> processBookingWithTransaction());
        }
    }

    private void loadCourtInfoRealtime() {
        courtInfoRef = mDatabase.child("courts").child(courtId);
        courtInfoListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                if (!snapshot.exists()) return;

                String dbName = snapshot.child("courtName").getValue(String.class);
                if (dbName != null && !dbName.trim().isEmpty()) {
                    courtName = dbName.trim();
                    if (tvDetailCourtName != null) tvDetailCourtName.setText(courtName);
                }

                Object countObj = snapshot.child("totalCourts").getValue();
                if (countObj instanceof Number) {
                    int dbCount = ((Number) countObj).intValue();
                    if (dbCount > 0 && dbCount != totalSubCourts) {
                        totalSubCourts = dbCount;
                        boolean needReloadSlots = !isValidSubCourt(selectedSubCourt, totalSubCourts);
                        if (needReloadSlots) {
                            selectedSubCourt = "Sân 1";
                        }
                        rebuildSubCourts(totalSubCourts);
                        if (needReloadSlots) {
                            loadSlotsForCourt(courtId, selectedDate);
                        }
                    }
                }

                Object normalObj = snapshot.child("normalPrice").getValue();
                if (normalObj == null) normalObj = snapshot.child("price").getValue();
                Object peakObj = snapshot.child("peakPrice").getValue();
                Object peakStartObj = snapshot.child("peakStartHour").getValue();
                Object peakEndObj = snapshot.child("peakEndHour").getValue();

                if (peakStartObj instanceof Number) peakStartHour = ((Number) peakStartObj).intValue();
                if (peakEndObj instanceof Number) peakEndHour = ((Number) peakEndObj).intValue();

                if (normalObj instanceof Number && ((Number) normalObj).doubleValue() > 0) {
                    courtNormalPrice = ((Number) normalObj).doubleValue();
                    courtPeakPrice = (peakObj instanceof Number && ((Number) peakObj).doubleValue() > 0)
                            ? ((Number) peakObj).doubleValue()
                            : courtNormalPrice;
                    hasLoadedCourtPrice = true;

                    for (TimeSlot slot : timeSlotList) {
                        slot.setPrice(getSlotPriceForTime(slot.getStartTime()));
                    }
                    timeSlotAdapter.notifyDataSetChanged();
                    calculateTotalPrice();
                }

                updateCourtCaption();
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {}
        };
        courtInfoRef.addValueEventListener(courtInfoListener);
    }

    private boolean isValidSubCourt(String subCourt, int count) {
        for (int i = 1; i <= count; i++) {
            if (("Sân " + i).equals(subCourt)) return true;
        }
        return false;
    }

    private double getSlotPriceForTime(String startTime) {
        if (startTime != null && startTime.contains(":")) {
            try {
                int hour = Integer.parseInt(startTime.substring(0, startTime.indexOf(":")).trim());
                if (courtPeakPrice > 0 && hour >= peakStartHour && hour < peakEndHour) {
                    return courtPeakPrice;
                }
            } catch (Exception ignored) {}
        }
        return courtNormalPrice;
    }

    private void updateCourtCaption() {
        if (tvCourtLayoutCaption != null) {
            DecimalFormat fmt = new DecimalFormat("###,###,###");
            if (courtPeakPrice > courtNormalPrice) {
                tvCourtLayoutCaption.setText("🔍 " + totalSubCourts + " sân • Thường: " + fmt.format(courtNormalPrice)
                        + "đ | Cao điểm (" + peakStartHour + "h-" + peakEndHour + "h): " + fmt.format(courtPeakPrice) + "đ");
            } else {
                tvCourtLayoutCaption.setText("🔍 Sơ đồ bố trí " + totalSubCourts + " sân thi đấu • Giá: " + fmt.format(courtNormalPrice) + "đ/giờ");
            }
        }
    }

    // TẠO 7 NGÀY THEO THỜI GIAN THỰC (BẮT ĐẦU TỪ HÔM NAY)
    private void setupWeekDays() {
        weekDays.clear();
        Calendar cal = Calendar.getInstance();

        for (int i = 0; i < 7; i++) {
            Date d = cal.getTime();
            String dbDate = new SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(d);
            String displayDate = new SimpleDateFormat("dd/MM", Locale.getDefault()).format(d);

            String displayDay;
            if (i == 0) {
                displayDay = "Hôm nay";
            } else {
                int dayOfWeek = cal.get(Calendar.DAY_OF_WEEK);
                if (dayOfWeek == Calendar.SUNDAY) displayDay = "Chủ Nhật";
                else displayDay = "Thứ " + dayOfWeek;
            }

            weekDays.add(new DayItem(dbDate, displayDay, displayDate));
            cal.add(Calendar.DAY_OF_YEAR, 1);
        }

        renderDateButtons();
    }

    private void renderDateButtons() {
        layoutDates.removeAllViews();
        for (DayItem day : weekDays) {
            MaterialButton btn = new MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle);
            btn.setText(day.displayDay + "\n" + day.displayDate);
            btn.setCornerRadius(16);
            btn.setTextSize(12);

            boolean isSelected = day.dbDate.equals(selectedDate);
            btn.setStrokeColorResource(isSelected ? R.color.brand_primary : R.color.border_default);
            btn.setTextColor(ContextCompat.getColor(this, isSelected ? R.color.brand_primary : R.color.text_secondary));

            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
            );
            params.setMargins(8, 0, 8, 0);
            btn.setLayoutParams(params);

            btn.setOnClickListener(v -> {
                selectedDate = day.dbDate;
                if (tvSelectedDate != null) {
                    tvSelectedDate.setText("Chọn ngày: " + day.displayDay + " (" + day.displayDate + ")");
                }
                renderDateButtons();
                loadSlotsForCourt(courtId, selectedDate);
            });

            layoutDates.addView(btn);
        }
    }

    private void rebuildSubCourts(int count) {
        subCourtNames.clear();
        int safeCount = Math.max(1, count);
        for (int i = 1; i <= safeCount; i++) {
            subCourtNames.add("Sân " + i);
        }
        if (!subCourtNames.contains(selectedSubCourt)) {
            selectedSubCourt = subCourtNames.get(0);
        }
        if (tvSelectedSubCourt != null) {
            tvSelectedSubCourt.setText("Chọn sân: " + selectedSubCourt + " (Đang chọn)");
        }
        updateCourtCaption();
        setupSubCourts();
    }

    private void setupSubCourts() {
        if (layoutSubCourts == null) return;
        layoutSubCourts.removeAllViews();

        for (String courtStr : subCourtNames) {
            MaterialButton btn = new MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle);
            btn.setText(courtStr);
            btn.setCornerRadius(20);
            btn.setTextSize(13);

            boolean isSelected = courtStr.equals(selectedSubCourt);
            btn.setStrokeColorResource(isSelected ? R.color.brand_primary : R.color.border_default);
            btn.setTextColor(ContextCompat.getColor(this, isSelected ? R.color.brand_primary : R.color.text_secondary));

            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
            );
            params.setMargins(8, 0, 8, 0);
            btn.setLayoutParams(params);

            btn.setOnClickListener(v -> {
                selectedSubCourt = courtStr;
                if (tvSelectedSubCourt != null) {
                    tvSelectedSubCourt.setText("Chọn sân: " + courtStr + " (Đang chọn)");
                }
                setupSubCourts();
                loadSlotsForCourt(courtId, selectedDate);
            });

            layoutSubCourts.addView(btn);
        }
    }

    private void loadSlotsForCourt(String cId, String date) {
        if (currentSlotsRef != null && currentSlotsListener != null) {
            currentSlotsRef.removeEventListener(currentSlotsListener);
        }

        // ĐƯỜNG DẪN CHUẨN DUY NHẤT: timeSlots/{courtId}/{subCourt}/{selectedDate}
        currentSlotsRef = bookingViewModel.getDateSlotsRef(cId, selectedSubCourt, date);

        currentSlotsListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                try {
                    timeSlotList.clear();

                    if (!snapshot.exists() || snapshot.getChildrenCount() == 0) {
                        initDefaultSlotsSafely(currentSlotsRef, cId, date);
                        return;
                    }

                    for (DataSnapshot item : snapshot.getChildren()) {
                        String sId = item.getKey();
                        String startTime = item.child("startTime").getValue(String.class);
                        String endTime = item.child("endTime").getValue(String.class);
                        String status = item.child("status").getValue(String.class);

                        String stVal = startTime != null ? startTime : "06:00";
                        double price = getSlotPriceForTime(stVal);
                        if (!hasLoadedCourtPrice) {
                            try {
                                Object pObj = item.child("price").getValue();
                                if (pObj instanceof Number && ((Number) pObj).doubleValue() > 0) {
                                    price = ((Number) pObj).doubleValue();
                                }
                            } catch (Exception ignored) {}
                        }

                        TimeSlot slot = new TimeSlot(sId, cId, date,
                                stVal,
                                endTime != null ? endTime : "07:00",
                                price,
                                status != null ? status : "AVAILABLE");

                        timeSlotList.add(slot);
                    }

                    timeSlotAdapter.notifyDataSetChanged();
                    calculateTotalPrice();
                } catch (Exception e) {
                    Toast.makeText(CourtDetailActivity.this, "Lỗi nạp khung giờ: " + e.getMessage(), Toast.LENGTH_SHORT).show();
                }
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {}
        };

        currentSlotsRef.addValueEventListener(currentSlotsListener);
    }

    private void initDefaultSlotsSafely(DatabaseReference ref, String cId, String date) {
        String[] startTimes = {"06:00", "07:00", "08:00", "15:00", "16:00", "17:00", "18:00", "19:00", "20:00"};
        String[] endTimes   = {"07:00", "08:00", "09:00", "16:00", "17:00", "18:00", "19:00", "20:00", "21:00"};

        Map<String, Object> batchSlots = new HashMap<>();
        timeSlotList.clear();

        for (int i = 0; i < startTimes.length; i++) {
            String slotId = "slot_" + (i + 1);
            double slotPrice = getSlotPriceForTime(startTimes[i]);
            TimeSlot s = new TimeSlot(slotId, cId, date, startTimes[i], endTimes[i], slotPrice, "AVAILABLE");
            timeSlotList.add(s);
            batchSlots.put(slotId, s);
        }

        ref.setValue(batchSlots);
        timeSlotAdapter.notifyDataSetChanged();
        calculateTotalPrice();
    }

    private void calculateTotalPrice() {
        double total = 0;
        for (TimeSlot slot : timeSlotList) {
            if ("SELECTED".equalsIgnoreCase(slot.getStatus())) {
                total += slot.getPrice();
            }
        }
        if (tvTotalPrice != null) {
            tvTotalPrice.setText(new DecimalFormat("###,###,###").format(total) + "đ");
        }
    }

    private void processBookingWithTransaction() {
        FirebaseUser currentUser = FirebaseAuth.getInstance().getCurrentUser();
        if (currentUser == null) {
            Toast.makeText(this, "Vui lòng đăng nhập để đặt sân!", Toast.LENGTH_SHORT).show();
            return;
        }

        List<TimeSlot> selectedSlots = new ArrayList<>();
        double total = 0;
        for (TimeSlot slot : timeSlotList) {
            if ("SELECTED".equalsIgnoreCase(slot.getStatus())) {
                selectedSlots.add(slot);
                total += slot.getPrice();
            }
        }

        if (selectedSlots.isEmpty()) {
            Toast.makeText(this, "Vui lòng chọn ít nhất 1 khung giờ!", Toast.LENGTH_SHORT).show();
            return;
        }

        final double finalTotal = total;
        final String userEmail = currentUser.getEmail();
        final String userId = currentUser.getUid();

        // 1. Tạo khối mã QR thu nhỏ 180dp
        LinearLayout layoutQr = new LinearLayout(this);
        layoutQr.setOrientation(LinearLayout.VERTICAL);
        layoutQr.setGravity(android.view.Gravity.CENTER_HORIZONTAL);
        layoutQr.setPadding(20, 10, 20, 10);

        ImageView ivQr = new ImageView(this);
        ivQr.setImageResource(R.drawable.qrtest);

        int qrSizeInPx = (int) (180 * getResources().getDisplayMetrics().density);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(qrSizeInPx, qrSizeInPx);
        params.gravity = android.view.Gravity.CENTER_HORIZONTAL;
        ivQr.setLayoutParams(params);
        ivQr.setScaleType(ImageView.ScaleType.FIT_CENTER);
        ivQr.setAdjustViewBounds(true);
        layoutQr.addView(ivQr);

        new AlertDialog.Builder(this)
                .setTitle("Thanh toán tiền cọc")
                .setMessage("Sân: " + courtName + " (" + selectedSubCourt + ")\nNgày: " + selectedDate + "\nTổng tiền: " + new DecimalFormat("###,###,###").format(finalTotal) + "đ")
                .setView(layoutQr)
                .setPositiveButton("Xác nhận đã chuyển khoản", (dialog, which) -> {
                    if (btnBookCourt != null) {
                        btnBookCourt.setEnabled(false);
                        btnBookCourt.setText("Đang giữ sân...");
                    }

                    // Dùng Firebase Transaction nguyên tử để chống đặt trùng lịch / đặt đè khung giờ đã khóa
                    bookingViewModel.bookTimeSlotsWithTransaction(
                            courtId,
                            selectedSubCourt,
                            selectedDate,
                            selectedSlots,
                            new BookingViewModel.OnBookingTransactionCallback() {
                                @Override
                                public void onSuccess() {
                                    String bookingId = mDatabase.child("bookings").push().getKey();

                                    List<TimeSlot> bookedSnapshot = new ArrayList<>();
                                    for (TimeSlot slot : selectedSlots) {
                                        slot.setStatus("BOOKED");
                                        bookedSnapshot.add(slot);
                                    }

                                    Map<String, Object> bookingMap = new HashMap<>();
                                    bookingMap.put("bookingId", bookingId);
                                    bookingMap.put("courtId", courtName + " (" + selectedSubCourt + ")");
                                    bookingMap.put("actualCourtId", courtId);
                                    bookingMap.put("subCourt", selectedSubCourt);
                                    bookingMap.put("date", selectedDate);
                                    bookingMap.put("userEmail", userEmail);
                                    bookingMap.put("userId", userId);
                                    bookingMap.put("totalPrice", finalTotal);
                                    bookingMap.put("status", "PENDING");
                                    bookingMap.put("bookedSlots", bookedSnapshot);
                                    bookingMap.put("timestamp", System.currentTimeMillis());
                                    bookingMap.put("reviewed", false);

                                    if (bookingId != null) {
                                        mDatabase.child("bookings").child(bookingId).setValue(bookingMap)
                                                .addOnSuccessListener(aVoid -> {
                                                    restoreBookButton();
                                                    timeSlotAdapter.notifyDataSetChanged();
                                                    calculateTotalPrice();
                                                    Toast.makeText(CourtDetailActivity.this,
                                                            "🎉 Đã gửi đơn đặt! Vui lòng chờ chủ sân duyệt.",
                                                            Toast.LENGTH_LONG).show();
                                                    finish();
                                                })
                                                .addOnFailureListener(e -> {
                                                    restoreBookButton();
                                                    Toast.makeText(CourtDetailActivity.this,
                                                            "Lỗi tạo đơn đặt: " + e.getMessage(),
                                                            Toast.LENGTH_LONG).show();
                                                });
                                    } else {
                                        restoreBookButton();
                                        finish();
                                    }
                                }

                                @Override
                                public void onFailure(String message) {
                                    restoreBookButton();
                                    Toast.makeText(CourtDetailActivity.this, message, Toast.LENGTH_LONG).show();
                                    loadSlotsForCourt(courtId, selectedDate);
                                }
                            }
                    );
                })
                .setNegativeButton("Hủy", null)
                .show();
    }

    private void restoreBookButton() {
        if (btnBookCourt != null) {
            btnBookCourt.setEnabled(true);
            btnBookCourt.setText("ĐẶT SÂN");
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (currentSlotsRef != null && currentSlotsListener != null) {
            currentSlotsRef.removeEventListener(currentSlotsListener);
        }
        if (courtInfoRef != null && courtInfoListener != null) {
            courtInfoRef.removeEventListener(courtInfoListener);
        }
    }
}