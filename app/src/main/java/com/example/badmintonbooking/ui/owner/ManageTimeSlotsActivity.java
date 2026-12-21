package com.example.badmintonbooking.ui.owner;

import android.app.DatePickerDialog;
import android.graphics.Color;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.example.badmintonbooking.R;
import com.example.badmintonbooking.data.TimeSlot;
import com.example.badmintonbooking.viewmodel.BookingViewModel;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.MutableData;
import com.google.firebase.database.Transaction;
import com.google.firebase.database.ValueEventListener;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class ManageTimeSlotsActivity extends AppCompatActivity {

    private EditText etSubCourtId, etTimeSlot, etLockReason;
    private Switch switchLockStatus;
    private RadioGroup rgLockType;
    private RadioButton rbLockMaintenance, rbLockFixed;
    private LinearLayout layoutLockOptions;
    private Button btnUpdateStatus;
    private MaterialButton btnSelectDate;
    private TextView tvOwnerCourtTitle, tvSelectedSubCourtOwner;
    private LinearLayout layoutOwnerSubCourts, layoutSlotsList;

    private DatabaseReference mDatabase;
    private DatabaseReference currentSlotsRef;
    private ValueEventListener currentSlotsListener;

    private String ownerCourtId = null;
    private String ownerCourtName = null;
    private int totalSubCourts = 6;
    private double courtBasePrice = 80000.0;
    private double courtPeakPrice = 0.0;
    private int peakStartHour = 17;
    private int peakEndHour = 21;

    private String selectedSubCourt = "Sân 1";
    private String selectedDate;
    private String selectedSlotId = null;
    private String selectedSlotLabel = null;
    private final List<TimeSlot> currentSlots = new ArrayList<>();
    private final Map<String, String> slotLockTypes = new HashMap<>();
    private final Map<String, String> slotLockReasons = new HashMap<>();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_manage_time_slots);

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

        etSubCourtId = findViewById(R.id.etSubCourtId);
        etTimeSlot = findViewById(R.id.etTimeSlot);
        etLockReason = findViewById(R.id.etLockReason);
        switchLockStatus = findViewById(R.id.switchLockStatus);
        rgLockType = findViewById(R.id.rgLockType);
        rbLockMaintenance = findViewById(R.id.rbLockMaintenance);
        rbLockFixed = findViewById(R.id.rbLockFixed);
        layoutLockOptions = findViewById(R.id.layoutLockOptions);
        btnUpdateStatus = findViewById(R.id.btnUpdateStatus);
        btnSelectDate = findViewById(R.id.btnSelectDate);
        tvOwnerCourtTitle = findViewById(R.id.tvOwnerCourtTitle);
        tvSelectedSubCourtOwner = findViewById(R.id.tvSelectedSubCourtOwner);
        layoutOwnerSubCourts = findViewById(R.id.layoutOwnerSubCourts);
        layoutSlotsList = findViewById(R.id.layoutSlotsList);

        if (switchLockStatus != null && layoutLockOptions != null) {
            layoutLockOptions.setVisibility(switchLockStatus.isChecked() ? View.VISIBLE : View.GONE);
            switchLockStatus.setOnCheckedChangeListener((buttonView, isChecked) ->
                    layoutLockOptions.setVisibility(isChecked ? View.VISIBLE : View.GONE));
        }

        mDatabase = FirebaseDatabase.getInstance(BookingViewModel.DATABASE_URL).getReference();

        // Mặc định chọn ngày hôm nay (định dạng yyyy-MM-dd giống CourtDetailActivity)
        Date now = new Date();
        selectedDate = new SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(now);
        updateDateButtonLabel(now);

        if (btnSelectDate != null) {
            btnSelectDate.setOnClickListener(v -> showDatePicker());
        }

        btnUpdateStatus.setEnabled(false);
        loadOwnerCourtInfo();

        btnUpdateStatus.setOnClickListener(v -> {
            if (ownerCourtId == null || ownerCourtId.isEmpty()) {
                Toast.makeText(this,
                        "Bạn chưa chọn sân quản lý! Vui lòng vào Quản lý sân để chọn sân có sẵn trước.",
                        Toast.LENGTH_LONG).show();
                return;
            }
            if (selectedSlotId == null || selectedSlotId.isEmpty()) {
                Toast.makeText(this, "Vui lòng chạm chọn 1 khung giờ cần khóa hoặc mở!", Toast.LENGTH_SHORT).show();
                return;
            }

            boolean shouldLock = switchLockStatus.isChecked();
            toggleTimeSlotStatus(selectedSubCourt, selectedDate, selectedSlotId, shouldLock);
        });
    }

    private void showDatePicker() {
        Calendar cal = Calendar.getInstance();
        try {
            Date parsed = new SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).parse(selectedDate);
            if (parsed != null) cal.setTime(parsed);
        } catch (Exception ignored) {}

        new DatePickerDialog(
                this,
                (view, year, month, dayOfMonth) -> {
                    Calendar picked = Calendar.getInstance();
                    picked.set(year, month, dayOfMonth);
                    selectedDate = new SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(picked.getTime());
                    updateDateButtonLabel(picked.getTime());
                    clearSlotSelection();
                    loadSlotsRealtime();
                },
                cal.get(Calendar.YEAR),
                cal.get(Calendar.MONTH),
                cal.get(Calendar.DAY_OF_MONTH)
        ).show();
    }

    private void updateDateButtonLabel(Date date) {
        if (btnSelectDate == null) return;
        String todayStr = new SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(new Date());
        String pickedStr = new SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(date);
        String display = new SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()).format(date);
        if (todayStr.equals(pickedStr)) {
            btnSelectDate.setText("📅 Hôm nay (" + display + ")");
        } else {
            btnSelectDate.setText("📅 Ngày " + display);
        }
    }

    private void loadOwnerCourtInfo() {
        FirebaseUser currentUser = FirebaseAuth.getInstance().getCurrentUser();
        if (currentUser == null) {
            Toast.makeText(this, "Vui lòng đăng nhập tài khoản Chủ sân!", Toast.LENGTH_SHORT).show();
            return;
        }

        mDatabase.child("users").child(currentUser.getUid())
                .addListenerForSingleValueEvent(new ValueEventListener() {
                    @Override
                    public void onDataChange(@NonNull DataSnapshot snapshot) {
                        String cId = snapshot.child("courtId").getValue(String.class);
                        if (cId == null || cId.trim().isEmpty()) {
                            cId = snapshot.child("managedCourtId").getValue(String.class);
                        }
                        String cName = snapshot.child("courtName").getValue(String.class);
                        if (cName == null || cName.trim().isEmpty()) {
                            cName = snapshot.child("managedCourtName").getValue(String.class);
                        }

                        if (cId != null && !cId.trim().isEmpty()) {
                            ownerCourtId = cId.trim();
                            ownerCourtName = (cName != null && !cName.trim().isEmpty()) ? cName.trim() : ownerCourtId;
                            if (tvOwnerCourtTitle != null) tvOwnerCourtTitle.setText(ownerCourtName);
                            btnUpdateStatus.setEnabled(true);
                            loadCourtConfigAndSlots();
                        } else {
                            ownerCourtId = null;
                            if (tvOwnerCourtTitle != null) tvOwnerCourtTitle.setText("Chưa thiết lập sân");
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

    private void loadCourtConfigAndSlots() {
        mDatabase.child("courts").child(ownerCourtId)
                .addListenerForSingleValueEvent(new ValueEventListener() {
                    @Override
                    public void onDataChange(@NonNull DataSnapshot snapshot) {
                        if (snapshot.exists()) {
                            String dbName = snapshot.child("courtName").getValue(String.class);
                            if (dbName != null && !dbName.trim().isEmpty()) {
                                ownerCourtName = dbName.trim();
                                if (tvOwnerCourtTitle != null) tvOwnerCourtTitle.setText(ownerCourtName);
                            }

                            Object countObj = snapshot.child("totalCourts").getValue();
                            if (countObj instanceof Number && ((Number) countObj).intValue() > 0) {
                                totalSubCourts = ((Number) countObj).intValue();
                            }

                            Object normalObj = snapshot.child("normalPrice").getValue();
                            Object priceObj = snapshot.child("price").getValue();
                            if (normalObj instanceof Number && ((Number) normalObj).doubleValue() > 0) {
                                courtBasePrice = ((Number) normalObj).doubleValue();
                            } else if (priceObj instanceof Number && ((Number) priceObj).doubleValue() > 0) {
                                courtBasePrice = ((Number) priceObj).doubleValue();
                            }

                            Object peakObj = snapshot.child("peakPrice").getValue();
                            if (peakObj instanceof Number && ((Number) peakObj).doubleValue() > 0) {
                                courtPeakPrice = ((Number) peakObj).doubleValue();
                            }

                            Object peakStartObj = snapshot.child("peakStartHour").getValue();
                            if (peakStartObj instanceof Number) {
                                peakStartHour = ((Number) peakStartObj).intValue();
                            }
                            Object peakEndObj = snapshot.child("peakEndHour").getValue();
                            if (peakEndObj instanceof Number) {
                                peakEndHour = ((Number) peakEndObj).intValue();
                            }
                        }

                        renderSubCourtButtons();
                        loadSlotsRealtime();
                    }

                    @Override
                    public void onCancelled(@NonNull DatabaseError error) {
                        renderSubCourtButtons();
                        loadSlotsRealtime();
                    }
                });
    }

    private void renderSubCourtButtons() {
        if (layoutOwnerSubCourts == null) return;
        layoutOwnerSubCourts.removeAllViews();

        int safeCount = Math.max(1, totalSubCourts);
        for (int i = 1; i <= safeCount; i++) {
            final String subCourtName = "Sân " + i;
            MaterialButton btn = new MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle);
            btn.setText(subCourtName);
            btn.setCornerRadius(20);
            btn.setTextSize(13);

            boolean isSelected = subCourtName.equals(selectedSubCourt);
            btn.setStrokeColorResource(isSelected ? R.color.brand_primary : R.color.border_default);
            btn.setTextColor(ContextCompat.getColor(this, isSelected ? R.color.brand_primary : R.color.text_secondary));

            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
            );
            params.setMargins(0, 0, 12, 0);
            btn.setLayoutParams(params);

            btn.setOnClickListener(v -> {
                selectedSubCourt = subCourtName;
                if (tvSelectedSubCourtOwner != null) {
                    tvSelectedSubCourtOwner.setText("Chọn sân con: " + selectedSubCourt);
                }
                if (etSubCourtId != null) {
                    etSubCourtId.setText(selectedSubCourt);
                }
                clearSlotSelection();
                renderSubCourtButtons();
                loadSlotsRealtime();
            });

            layoutOwnerSubCourts.addView(btn);
        }

        if (tvSelectedSubCourtOwner != null) {
            tvSelectedSubCourtOwner.setText("Chọn sân con: " + selectedSubCourt);
        }
        if (etSubCourtId != null) {
            etSubCourtId.setText(selectedSubCourt);
        }
    }

    private void loadSlotsRealtime() {
        if (ownerCourtId == null || ownerCourtId.isEmpty()) return;

        if (currentSlotsRef != null && currentSlotsListener != null) {
            currentSlotsRef.removeEventListener(currentSlotsListener);
        }

        // Đường dẫn chuẩn đồng bộ 100% với CourtDetailActivity & BookingViewModel:
        // timeSlots/{courtId}/{subCourt}/{date}
        currentSlotsRef = mDatabase.child("timeSlots")
                .child(ownerCourtId)
                .child(selectedSubCourt)
                .child(selectedDate);

        currentSlotsListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                currentSlots.clear();
                slotLockTypes.clear();
                slotLockReasons.clear();

                if (!snapshot.exists() || snapshot.getChildrenCount() == 0) {
                    initDefaultSlotsForDate(currentSlotsRef);
                    return;
                }

                for (DataSnapshot item : snapshot.getChildren()) {
                    String sId = item.getKey();
                    String startTime = item.child("startTime").getValue(String.class);
                    String endTime = item.child("endTime").getValue(String.class);
                    String status = item.child("status").getValue(String.class);
                    String lockType = item.child("lockType").getValue(String.class);
                    String lockReason = item.child("lockReason").getValue(String.class);

                    double price = getPriceForStartTime(startTime);
                    Object pObj = item.child("price").getValue();
                    if (pObj instanceof Number && ((Number) pObj).doubleValue() > 0) {
                        price = ((Number) pObj).doubleValue();
                    }

                    if (sId != null) {
                        if (lockType != null && !lockType.trim().isEmpty()) {
                            slotLockTypes.put(sId, lockType.trim());
                        }
                        if (lockReason != null && !lockReason.trim().isEmpty()) {
                            slotLockReasons.put(sId, lockReason.trim());
                        }
                    }

                    currentSlots.add(new TimeSlot(
                            sId,
                            ownerCourtId,
                            selectedDate,
                            startTime != null ? startTime : "06:00",
                            endTime != null ? endTime : "07:00",
                            price,
                            status != null ? status : "AVAILABLE"
                    ));
                }

                renderSlotsList();
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                Toast.makeText(ManageTimeSlotsActivity.this,
                        "Lỗi tải khung giờ: " + error.getMessage(),
                        Toast.LENGTH_SHORT).show();
            }
        };

        currentSlotsRef.addValueEventListener(currentSlotsListener);
    }

    private double getPriceForStartTime(String startTime) {
        if (courtPeakPrice > 0 && startTime != null && startTime.contains(":")) {
            try {
                int hour = Integer.parseInt(startTime.split(":")[0].trim());
                if (hour >= peakStartHour && hour < peakEndHour) {
                    return courtPeakPrice;
                }
            } catch (Exception ignored) {}
        }
        return courtBasePrice;
    }

    private void initDefaultSlotsForDate(DatabaseReference ref) {
        String[] startTimes = {"06:00", "07:00", "08:00", "15:00", "16:00", "17:00", "18:00", "19:00", "20:00"};
        String[] endTimes   = {"07:00", "08:00", "09:00", "16:00", "17:00", "18:00", "19:00", "20:00", "21:00"};

        Map<String, Object> batchSlots = new HashMap<>();
        for (int i = 0; i < startTimes.length; i++) {
            String slotId = "slot_" + (i + 1);
            double slotPrice = getPriceForStartTime(startTimes[i]);
            TimeSlot s = new TimeSlot(slotId, ownerCourtId, selectedDate, startTimes[i], endTimes[i], slotPrice, "AVAILABLE");
            batchSlots.put(slotId, s);
        }
        ref.setValue(batchSlots);
    }

    private void renderSlotsList() {
        if (layoutSlotsList == null) return;
        layoutSlotsList.removeAllViews();

        float density = getResources().getDisplayMetrics().density;
        int marginBottom = (int) (8 * density);
        int padH = (int) (14 * density);
        int padV = (int) (12 * density);

        for (TimeSlot slot : currentSlots) {
            final String sId = slot.get_id();
            final String label = slot.getStartTime() + " - " + slot.getEndTime();
            final String status = slot.getStatus() != null ? slot.getStatus().toUpperCase(Locale.ROOT) : "AVAILABLE";
            final boolean isSelected = sId != null && sId.equals(selectedSlotId);

            MaterialCardView card = new MaterialCardView(this);
            LinearLayout.LayoutParams cardParams = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
            );
            cardParams.bottomMargin = marginBottom;
            card.setLayoutParams(cardParams);
            card.setRadius(12 * density);
            card.setCardElevation(isSelected ? 4 * density : 1 * density);

            int bgColor;
            int strokeColor;
            int statusColor;
            String statusText;

            final String lockType = sId != null ? slotLockTypes.get(sId) : null;
            final String lockReason = sId != null ? slotLockReasons.get(sId) : null;

            if ("BOOKED".equals(status) || "HELD".equals(status)) {
                bgColor = Color.parseColor("#F1F5F9");
                strokeColor = Color.parseColor("#CBD5E1");
                statusColor = Color.parseColor("#64748B");
                statusText = "Đã đặt (BOOKED)";
            } else if ("LOCKED".equals(status)) {
                bgColor = Color.parseColor("#FEE2E2");
                strokeColor = isSelected ? Color.parseColor("#0F172A") : Color.parseColor("#EF4444");
                statusColor = Color.parseColor("#DC2626");
                String typeLabel = "FIXED".equalsIgnoreCase(lockType) ? "Lịch cố định" : "Bảo trì";
                statusText = "Đã khóa • " + typeLabel;
            } else {
                bgColor = Color.parseColor("#DCFCE7");
                strokeColor = isSelected ? Color.parseColor("#0F172A") : Color.parseColor("#15803D");
                statusColor = Color.parseColor("#15803D");
                statusText = "Còn trống (AVAILABLE)";
            }

            card.setCardBackgroundColor(bgColor);
            card.setStrokeColor(strokeColor);
            card.setStrokeWidth((int) ((isSelected ? 2.5f : 1f) * density));

            LinearLayout container = new LinearLayout(this);
            container.setOrientation(LinearLayout.VERTICAL);
            container.setPadding(padH, padV, padH, padV);

            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);

            TextView tvTime = new TextView(this);
            tvTime.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
            tvTime.setText(label);
            tvTime.setTextSize(15);
            tvTime.setTextColor(Color.parseColor("#0F172A"));
            tvTime.setTypeface(null, android.graphics.Typeface.BOLD);

            TextView tvSt = new TextView(this);
            tvSt.setText(statusText);
            tvSt.setTextSize(13);
            tvSt.setTextColor(statusColor);
            tvSt.setTypeface(null, android.graphics.Typeface.BOLD);

            row.addView(tvTime);
            row.addView(tvSt);
            container.addView(row);

            if ("LOCKED".equals(status) && lockReason != null && !lockReason.isEmpty()) {
                TextView tvReason = new TextView(this);
                tvReason.setText("Ghi chú: " + lockReason);
                tvReason.setTextSize(12);
                tvReason.setTextColor(Color.parseColor("#991B1B"));
                LinearLayout.LayoutParams rParams = new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                );
                rParams.topMargin = (int) (4 * density);
                tvReason.setLayoutParams(rParams);
                container.addView(tvReason);
            }

            card.addView(container);

            card.setOnClickListener(v -> {
                if ("BOOKED".equals(status) || "HELD".equals(status)) {
                    Toast.makeText(ManageTimeSlotsActivity.this,
                            "Khung giờ " + label + " đã có khách đặt (BOOKED), không thể khóa đè!",
                            Toast.LENGTH_LONG).show();
                    return;
                }

                selectedSlotId = sId;
                selectedSlotLabel = label;
                if (etTimeSlot != null) {
                    etTimeSlot.setText(selectedSubCourt + " • " + label);
                }
                if (etLockReason != null) {
                    etLockReason.setText(lockReason != null ? lockReason : "");
                }
                if (rbLockFixed != null && rbLockMaintenance != null) {
                    if ("FIXED".equalsIgnoreCase(lockType)) {
                        rbLockFixed.setChecked(true);
                    } else {
                        rbLockMaintenance.setChecked(true);
                    }
                }
                // Tự động gợi ý thao tác ngược lại với trạng thái hiện tại
                if (switchLockStatus != null) {
                    switchLockStatus.setChecked(!"LOCKED".equals(status));
                }
                renderSlotsList();
            });

            layoutSlotsList.addView(card);
        }
    }

    private void clearSlotSelection() {
        selectedSlotId = null;
        selectedSlotLabel = null;
        if (etTimeSlot != null) {
            etTimeSlot.setText("");
        }
    }

    /**
     * Khóa/mở khung giờ bằng Firebase Transaction trên path chuẩn:
     * timeSlots/{courtId}/{subCourt}/{date}/{slotId} với trường status ("AVAILABLE" | "LOCKED").
     * Chặn khóa đè nếu khung giờ đang ở trạng thái "BOOKED".
     */
    private void toggleTimeSlotStatus(String subCourt, String date, String slotId, boolean isLocked) {
        DatabaseReference slotRef = mDatabase.child("timeSlots")
                .child(ownerCourtId)
                .child(subCourt)
                .child(date)
                .child(slotId);

        final String selectedLockType = (rbLockFixed != null && rbLockFixed.isChecked())
                ? "FIXED" : "MAINTENANCE";
        final String lockReasonText = (etLockReason != null)
                ? etLockReason.getText().toString().trim() : "";

        btnUpdateStatus.setEnabled(false);

        slotRef.runTransaction(new Transaction.Handler() {
            @NonNull
            @Override
            public Transaction.Result doTransaction(@NonNull MutableData currentData) {
                String currentStatus = currentData.child("status").getValue(String.class);
                if ("BOOKED".equalsIgnoreCase(currentStatus) || "HELD".equalsIgnoreCase(currentStatus)) {
                    return Transaction.abort();
                }

                if (isLocked) {
                    currentData.child("status").setValue("LOCKED");
                    currentData.child("lockType").setValue(selectedLockType);
                    currentData.child("lockReason").setValue(lockReasonText.isEmpty() ? null : lockReasonText);
                } else {
                    currentData.child("status").setValue("AVAILABLE");
                    currentData.child("lockType").setValue(null);
                    currentData.child("lockReason").setValue(null);
                }
                return Transaction.success(currentData);
            }

            @Override
            public void onComplete(@Nullable DatabaseError error, boolean committed, @Nullable DataSnapshot currentData) {
                btnUpdateStatus.setEnabled(true);
                String displaySlot = selectedSlotLabel != null ? selectedSlotLabel : slotId;

                if (error != null) {
                    Toast.makeText(ManageTimeSlotsActivity.this,
                            "Lỗi cập nhật: " + error.getMessage(),
                            Toast.LENGTH_LONG).show();
                } else if (!committed) {
                    Toast.makeText(ManageTimeSlotsActivity.this,
                            "Không thể khóa! Khung giờ " + displaySlot + " đã có khách đặt (BOOKED).",
                            Toast.LENGTH_LONG).show();
                } else {
                    String typeText = "FIXED".equals(selectedLockType) ? "Lịch cố định" : "Bảo trì";
                    String msg = isLocked
                            ? "Đã khóa " + displaySlot + " (" + typeText + ")"
                            : "Đã mở lại khung giờ " + displaySlot + " (AVAILABLE)";
                    Toast.makeText(ManageTimeSlotsActivity.this, msg, Toast.LENGTH_SHORT).show();
                }
            }
        });
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (currentSlotsRef != null && currentSlotsListener != null) {
            currentSlotsRef.removeEventListener(currentSlotsListener);
        }
    }
}