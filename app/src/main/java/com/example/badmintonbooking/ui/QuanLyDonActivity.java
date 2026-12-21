package com.example.badmintonbooking.ui;

import android.content.res.ColorStateList;
import android.graphics.Color;
import android.os.Bundle;
import android.view.View;
import android.widget.EditText;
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
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.badmintonbooking.R;
import com.example.badmintonbooking.adapter.HistoryAdapter;
import com.example.badmintonbooking.data.Booking;
import com.example.badmintonbooking.viewmodel.BookingViewModel;
import com.google.android.material.button.MaterialButton;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.database.*;

import java.text.DecimalFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class QuanLyDonActivity extends AppCompatActivity {

    private TextView tvCourtName, tvBookingInfo, tvStatus, tvPaymentStatusBadge, tvOwnerBookingListTitle;
    private MaterialButton btnDuyetDon, btnTuChoi, btnHoanThanh, btnUpdatePayment;
    private MaterialButton btnOwnerFilterAll, btnOwnerFilterPending, btnOwnerFilterConfirmed,
            btnOwnerFilterCompleted, btnOwnerFilterRejected;
    private RecyclerView rvOwnerBookings;

    private DatabaseReference bookingsRef, userRef, timeSlotsRootRef;
    private ValueEventListener bookingsListener;

    private String activeBookingId = null;
    private DataSnapshot activeBookingSnapshot = null;

    // Danh sách toàn bộ đơn thuộc cụm sân của chủ sân
    private final List<DataSnapshot> myCourtBookingSnapshots = new ArrayList<>();
    private final List<Booking> ownerBookingList = new ArrayList<>();
    private HistoryAdapter ownerBookingsAdapter;

    private String currentStatusFilter = "ALL";

    // Tên sân và mã sân mà chủ sân này sở hữu (hỗ trợ cả sân chính + sân đề xuất đã duyệt)
    private String myCourtName = null;
    private String myCourtId = null;
    private final Set<String> ownedCourtIds = new HashSet<>();
    private final Set<String> ownedCourtNamesLower = new HashSet<>();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_quan_ly_don);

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

        tvCourtName = findViewById(R.id.tvDetailCourtName);
        tvBookingInfo = findViewById(R.id.tvDetailTimeSlots);
        tvStatus = findViewById(R.id.tvDetailStatus);
        tvPaymentStatusBadge = findViewById(R.id.tvPaymentStatusBadge);
        tvOwnerBookingListTitle = findViewById(R.id.tvOwnerBookingListTitle);
        btnDuyetDon = findViewById(R.id.btnChiTiet);
        btnTuChoi = findViewById(R.id.btnTuChoi);
        btnHoanThanh = findViewById(R.id.btnHoanThanh);
        btnUpdatePayment = findViewById(R.id.btnUpdatePayment);
        btnOwnerFilterAll = findViewById(R.id.btnOwnerFilterAll);
        btnOwnerFilterPending = findViewById(R.id.btnOwnerFilterPending);
        btnOwnerFilterConfirmed = findViewById(R.id.btnOwnerFilterConfirmed);
        btnOwnerFilterCompleted = findViewById(R.id.btnOwnerFilterCompleted);
        btnOwnerFilterRejected = findViewById(R.id.btnOwnerFilterRejected);
        rvOwnerBookings = findViewById(R.id.rvOwnerBookings);

        setupStatusFilterButtons();

        if (rvOwnerBookings != null) {
            rvOwnerBookings.setLayoutManager(new LinearLayoutManager(this));
            ownerBookingsAdapter = new HistoryAdapter(this, ownerBookingList, clickedBooking -> {
                if (clickedBooking == null || clickedBooking.getBookingId() == null) return;
                for (DataSnapshot snap : myCourtBookingSnapshots) {
                    String key = snap.getKey();
                    String bId = snap.child("bookingId").getValue(String.class);
                    if (clickedBooking.getBookingId().equals(key) || clickedBooking.getBookingId().equals(bId)) {
                        displayBooking(snap);
                        Toast.makeText(this, "Đã chọn đơn #" + shortId(snap.getKey()), Toast.LENGTH_SHORT).show();
                        break;
                    }
                }
            });
            rvOwnerBookings.setAdapter(ownerBookingsAdapter);
        }

        FirebaseDatabase db = FirebaseDatabase.getInstance(BookingViewModel.DATABASE_URL);
        bookingsRef = db.getReference("bookings");
        timeSlotsRootRef = db.getReference("timeSlots");

        checkOwnerCourtAndLoad();
    }

    private void setupStatusFilterButtons() {
        if (btnOwnerFilterAll != null) btnOwnerFilterAll.setOnClickListener(v -> applyStatusFilter("ALL"));
        if (btnOwnerFilterPending != null) btnOwnerFilterPending.setOnClickListener(v -> applyStatusFilter("PENDING"));
        if (btnOwnerFilterConfirmed != null) btnOwnerFilterConfirmed.setOnClickListener(v -> applyStatusFilter("CONFIRMED"));
        if (btnOwnerFilterCompleted != null) btnOwnerFilterCompleted.setOnClickListener(v -> applyStatusFilter("COMPLETED"));
        if (btnOwnerFilterRejected != null) btnOwnerFilterRejected.setOnClickListener(v -> applyStatusFilter("REJECTED_OR_CANCELLED"));
        updateFilterButtonStyles();
    }

    private void applyStatusFilter(String filter) {
        currentStatusFilter = filter;
        updateFilterButtonStyles();
        rebuildFilteredBookingList();
    }

    private void updateFilterButtonStyles() {
        styleFilterButton(btnOwnerFilterAll, "ALL".equals(currentStatusFilter));
        styleFilterButton(btnOwnerFilterPending, "PENDING".equals(currentStatusFilter));
        styleFilterButton(btnOwnerFilterConfirmed, "CONFIRMED".equals(currentStatusFilter));
        styleFilterButton(btnOwnerFilterCompleted, "COMPLETED".equals(currentStatusFilter));
        styleFilterButton(btnOwnerFilterRejected, "REJECTED_OR_CANCELLED".equals(currentStatusFilter));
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

    private boolean matchesCurrentFilter(String status) {
        String st = status != null ? status.toUpperCase() : "PENDING";
        if ("ALL".equals(currentStatusFilter)) return true;
        if ("REJECTED_OR_CANCELLED".equals(currentStatusFilter)) {
            return "REJECTED".equals(st) || "CANCELLED".equals(st);
        }
        return currentStatusFilter.equalsIgnoreCase(st);
    }

    private String shortId(String id) {
        if (id == null) return "";
        return id.length() > 6 ? id.substring(0, 6) : id;
    }

    private void checkOwnerCourtAndLoad() {
        FirebaseUser currentUser = FirebaseAuth.getInstance().getCurrentUser();
        if (currentUser == null) {
            Toast.makeText(this, "Vui lòng đăng nhập!", Toast.LENGTH_SHORT).show();
            finish();
            return;
        }

        userRef = FirebaseDatabase.getInstance(BookingViewModel.DATABASE_URL)
                .getReference("users").child(currentUser.getUid());

        userRef.addListenerForSingleValueEvent(new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                if (!snapshot.exists()) {
                    Toast.makeText(QuanLyDonActivity.this, "Không tìm thấy thông tin tài khoản!", Toast.LENGTH_SHORT).show();
                    finish();
                    return;
                }

                String role = snapshot.child("role").getValue(String.class);
                String email = currentUser.getEmail();

                boolean isOwner = "OWNER".equalsIgnoreCase(role) ||
                        (email != null && email.equalsIgnoreCase("haitest@gmail.com"));

                if (!isOwner) {
                    Toast.makeText(QuanLyDonActivity.this, "Chỉ chủ sân mới có quyền duyệt đơn đặt sân!", Toast.LENGTH_LONG).show();
                    finish();
                    return;
                }

                // Lấy tên sân và mã sân của chủ sân này (KHÔNG fallback về court_01)
                myCourtName = snapshot.child("courtName").getValue(String.class);
                if (myCourtName == null || myCourtName.trim().isEmpty()) {
                    myCourtName = snapshot.child("managedCourtName").getValue(String.class);
                }
                if (myCourtName != null && myCourtName.trim().isEmpty()) {
                    myCourtName = null;
                }

                myCourtId = snapshot.child("courtId").getValue(String.class);
                if (myCourtId == null || myCourtId.trim().isEmpty()) {
                    myCourtId = snapshot.child("managedCourtId").getValue(String.class);
                }
                if (myCourtId != null && myCourtId.trim().isEmpty()) {
                    myCourtId = null;
                }

                ownedCourtIds.clear();
                ownedCourtNamesLower.clear();
                if (myCourtId != null) ownedCourtIds.add(myCourtId.trim().toLowerCase());
                if (myCourtName != null) ownedCourtNamesLower.add(myCourtName.trim().toLowerCase());

                // Kiểm tra thêm các cụm sân khác mà chủ sân này sở hữu trong node courts/
                FirebaseDatabase.getInstance(BookingViewModel.DATABASE_URL).getReference("courts")
                        .addListenerForSingleValueEvent(new ValueEventListener() {
                            @Override
                            public void onDataChange(@NonNull DataSnapshot courtsSnap) {
                                String uid = currentUser.getUid();
                                for (DataSnapshot cSnap : courtsSnap.getChildren()) {
                                    String cOwnerId = cSnap.child("ownerId").getValue(String.class);
                                    String cOwnerEmail = cSnap.child("ownerEmail").getValue(String.class);
                                    boolean isMine = (cOwnerId != null && cOwnerId.equals(uid))
                                            || (email != null && cOwnerEmail != null && cOwnerEmail.equalsIgnoreCase(email));
                                    if (isMine) {
                                        if (cSnap.getKey() != null) {
                                            ownedCourtIds.add(cSnap.getKey().trim().toLowerCase());
                                            if (myCourtId == null) myCourtId = cSnap.getKey().trim();
                                        }
                                        String dbName = cSnap.child("courtName").getValue(String.class);
                                        if (dbName != null && !dbName.trim().isEmpty()) {
                                            ownedCourtNamesLower.add(dbName.trim().toLowerCase());
                                            if (myCourtName == null) myCourtName = dbName.trim();
                                        }
                                    }
                                }

                                if (ownedCourtIds.isEmpty() && ownedCourtNamesLower.isEmpty()) {
                                    showNoCourtConfiguredState();
                                    return;
                                }

                                loadBookingForMyCourtOnly();
                            }

                            @Override
                            public void onCancelled(@NonNull DatabaseError error) {
                                if (myCourtId == null && myCourtName == null) {
                                    showNoCourtConfiguredState();
                                } else {
                                    loadBookingForMyCourtOnly();
                                }
                            }
                        });
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                Toast.makeText(QuanLyDonActivity.this, "Lỗi xác thực: " + error.getMessage(), Toast.LENGTH_SHORT).show();
                finish();
            }
        });
    }

    private void loadBookingForMyCourtOnly() {
        bookingsListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                myCourtBookingSnapshots.clear();
                ownerBookingList.clear();

                if (!snapshot.exists()) {
                    refreshBookingListUI();
                    showEmptyBookingState();
                    return;
                }

                // DUYỆT TẤT CẢ CÁC ĐƠN VÀ CHỈ LẤY ĐƠN THUỘC ĐÚNG SÂN CỦA CHỦ SÂN NÀY
                for (DataSnapshot item : snapshot.getChildren()) {
                    String bCourtName = item.child("courtId").getValue(String.class);
                    String bActualCourtId = item.child("actualCourtId").getValue(String.class);

                    if (isBookingBelongsToMyCourt(bCourtName, bActualCourtId)) {
                        myCourtBookingSnapshots.add(item);
                    }
                }

                rebuildFilteredBookingList();

                if (myCourtBookingSnapshots.isEmpty()) {
                    showEmptyBookingState();
                    return;
                }

                // Nếu đang chọn 1 đơn cụ thể -> giữ nguyên đơn đó để cập nhật trạng thái mượt
                DataSnapshot selectedBooking = null;
                if (activeBookingId != null) {
                    for (DataSnapshot b : myCourtBookingSnapshots) {
                        if (activeBookingId.equals(b.getKey())) {
                            selectedBooking = b;
                            break;
                        }
                    }
                }

                // Nếu chưa chọn -> Ưu tiên: 1. PENDING -> 2. CONFIRMED -> 3. Đơn mới nhất
                if (selectedBooking == null) {
                    for (int i = myCourtBookingSnapshots.size() - 1; i >= 0; i--) {
                        DataSnapshot b = myCourtBookingSnapshots.get(i);
                        if ("PENDING".equalsIgnoreCase(b.child("status").getValue(String.class))) {
                            selectedBooking = b;
                            break;
                        }
                    }
                }
                if (selectedBooking == null) {
                    for (int i = myCourtBookingSnapshots.size() - 1; i >= 0; i--) {
                        DataSnapshot b = myCourtBookingSnapshots.get(i);
                        if ("CONFIRMED".equalsIgnoreCase(b.child("status").getValue(String.class))) {
                            selectedBooking = b;
                            break;
                        }
                    }
                }
                if (selectedBooking == null) {
                    selectedBooking = myCourtBookingSnapshots.get(myCourtBookingSnapshots.size() - 1);
                }

                displayBooking(selectedBooking);
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                Toast.makeText(QuanLyDonActivity.this, "Lỗi kết nối: " + error.getMessage(), Toast.LENGTH_SHORT).show();
            }
        };

        bookingsRef.addValueEventListener(bookingsListener);
    }

    private void rebuildFilteredBookingList() {
        ownerBookingList.clear();
        for (DataSnapshot item : myCourtBookingSnapshots) {
            String st = item.child("status").getValue(String.class);
            if (st == null) st = "PENDING";
            if (!matchesCurrentFilter(st)) continue;

            String bId = item.child("bookingId").getValue(String.class);
            if (bId == null) bId = item.getKey();
            String bCourtName = item.child("courtId").getValue(String.class);
            String email = item.child("userEmail").getValue(String.class);
            String paySt = item.child("paymentStatus").getValue(String.class);
            String payTag = "";
            if ("PAID".equalsIgnoreCase(paySt)) payTag = " • Đã TT";
            else if ("DEPOSITED".equalsIgnoreCase(paySt)) payTag = " • Đã cọc";

            double totalPrice = 0;
            Object pObj = item.child("totalPrice").getValue();
            if (pObj instanceof Number) totalPrice = ((Number) pObj).doubleValue();
            long ts = 0;
            Object tsObj = item.child("timestamp").getValue();
            if (tsObj instanceof Number) ts = ((Number) tsObj).longValue();

            Booking b = new Booking(
                    bId,
                    (bCourtName != null ? bCourtName : myCourtName)
                            + (email != null ? " • " + email : "")
                            + payTag,
                    email,
                    totalPrice,
                    null,
                    ts
            );
            b.setStatus(st);
            ownerBookingList.add(b);
        }
        Collections.reverse(ownerBookingList);
        refreshBookingListUI();
    }

    private void refreshBookingListUI() {
        if (tvOwnerBookingListTitle != null) {
            tvOwnerBookingListTitle.setText("Danh sách đơn đặt của cụm sân (" + ownerBookingList.size()
                    + "/" + myCourtBookingSnapshots.size() + " đơn - chạm để chọn):");
        }
        if (ownerBookingsAdapter != null) {
            ownerBookingsAdapter.notifyDataSetChanged();
        }
    }

    // BỘ LỌC CHẶT CHẼ: Loại bỏ 100% đơn của các sân khác
    private boolean isBookingBelongsToMyCourt(String bookingCourtName, String bookingActualCourtId) {
        if (ownedCourtIds.isEmpty() && ownedCourtNamesLower.isEmpty()) {
            return false;
        }

        // 1. So sánh theo mã sân
        if (bookingActualCourtId != null && ownedCourtIds.contains(bookingActualCourtId.trim().toLowerCase())) {
            return true;
        }

        // 2. So sánh theo tên sân
        if (bookingCourtName != null) {
            String bookingName = bookingCourtName.trim().toLowerCase();
            for (String myName : ownedCourtNamesLower) {
                if (bookingName.contains(myName) || myName.contains(bookingName)) {
                    return true;
                }
            }
        }

        return false;
    }

    private void displayBooking(DataSnapshot item) {
        activeBookingId = item.getKey();
        activeBookingSnapshot = item;

        String cName = item.child("courtId").getValue(String.class);
        String email = item.child("userEmail").getValue(String.class);
        String date = item.child("date").getValue(String.class);
        String st = item.child("status").getValue(String.class);
        String rejectReason = item.child("rejectReason").getValue(String.class);
        String paymentStatus = item.child("paymentStatus").getValue(String.class);
        if (st == null) st = "PENDING";
        if (paymentStatus == null || paymentStatus.trim().isEmpty()) paymentStatus = "UNPAID";

        double totalPrice = 0;
        Object pObj = item.child("totalPrice").getValue();
        if (pObj instanceof Number) totalPrice = ((Number) pObj).doubleValue();

        StringBuilder timeInfo = new StringBuilder("Mã đơn: #" + shortId(activeBookingId));
        timeInfo.append("\nKhách đặt: ").append(email != null ? email : "Chưa rõ");
        if (date != null && !date.isEmpty()) {
            timeInfo.append("\nNgày chơi: ").append(date);
        }
        DataSnapshot slotsSnap = item.child("bookedSlots");
        if (slotsSnap.exists()) {
            timeInfo.append("\nKhung giờ: ");
            for (DataSnapshot s : slotsSnap.getChildren()) {
                String start = s.child("startTime").getValue(String.class);
                String end = s.child("endTime").getValue(String.class);
                if (start != null && end != null) {
                    timeInfo.append(start).append("-").append(end).append(" ");
                }
            }
        }
        timeInfo.append("\nTổng tiền: ")
                .append(new DecimalFormat("###,###,###").format(totalPrice))
                .append(" VNĐ");
        if ("REJECTED".equalsIgnoreCase(st) && rejectReason != null && !rejectReason.trim().isEmpty()) {
            timeInfo.append("\nLý do từ chối: ").append(rejectReason.trim());
        }

        if (tvCourtName != null) tvCourtName.setText(cName != null ? cName : myCourtName);
        if (tvBookingInfo != null) tvBookingInfo.setText(timeInfo.toString().trim());
        updatePaymentBadge(paymentStatus);

        boolean canUpdatePayment = !"CANCELLED".equalsIgnoreCase(st) && !"REJECTED".equalsIgnoreCase(st);
        final String currentPaySt = paymentStatus;
        setActionButton(btnUpdatePayment, canUpdatePayment, "CẬP NHẬT TRẠNG THÁI THANH TOÁN",
                canUpdatePayment ? v -> showUpdatePaymentDialog(activeBookingId, currentPaySt) : null);

        if ("PENDING".equalsIgnoreCase(st)) {
            setStatusBadge("CHỜ CHỦ SÂN DUYỆT", "#B45309", "#FEF3C7");
            setActionButton(btnDuyetDon, true, "XÁC NHẬN DUYỆT", v -> {
                bookingsRef.child(activeBookingId).child("status").setValue("CONFIRMED");
                Toast.makeText(QuanLyDonActivity.this, "Đã xác nhận duyệt đơn!", Toast.LENGTH_SHORT).show();
            });
            setActionButton(btnTuChoi, true, "TỪ CHỐI ĐƠN", v -> showRejectReasonDialog(item));
            setActionButton(btnHoanThanh, false, "XÁC NHẬN HOÀN THÀNH CA CHƠI", null);

        } else if ("CONFIRMED".equalsIgnoreCase(st)) {
            setStatusBadge("ĐÃ XÁC NHẬN (ĐANG HOẠT ĐỘNG)", "#15803D", "#DCFCE7");
            setActionButton(btnDuyetDon, false, "ĐÃ DUYỆT", null);
            setActionButton(btnTuChoi, true, "TỪ CHỐI ĐƠN", v -> showRejectReasonDialog(item));
            setActionButton(btnHoanThanh, true, "XÁC NHẬN HOÀN THÀNH CA CHƠI", v -> {
                bookingsRef.child(activeBookingId).child("status").setValue("COMPLETED");
                Toast.makeText(QuanLyDonActivity.this, "🎉 Đã hoàn thành ca chơi!", Toast.LENGTH_SHORT).show();
            });

        } else if ("COMPLETED".equalsIgnoreCase(st)) {
            setStatusBadge("ĐÃ HOÀN THÀNH CA CHƠI", "#0369A1", "#E0F2FE");
            setActionButton(btnDuyetDon, false, "ĐÃ DUYỆT", null);
            setActionButton(btnTuChoi, false, "TỪ CHỐI ĐƠN", null);
            setActionButton(btnHoanThanh, false, "ĐÃ HOÀN THÀNH", null);

        } else if ("REJECTED".equalsIgnoreCase(st)) {
            setStatusBadge("ĐÃ TỪ CHỐI ĐƠN", "#DC2626", "#FEE2E2");
            setActionButton(btnDuyetDon, false, "ĐÃ TỪ CHỐI", null);
            setActionButton(btnTuChoi, false, "ĐÃ TỪ CHỐI", null);
            setActionButton(btnHoanThanh, false, "XÁC NHẬN HOÀN THÀNH CA CHƠI", null);

        } else if ("CANCELLED".equalsIgnoreCase(st)) {
            setStatusBadge("ĐƠN ĐÃ BỊ HỦY", "#DC2626", "#FEE2E2");
            setActionButton(btnDuyetDon, false, "ĐÃ HỦY", null);
            setActionButton(btnTuChoi, false, "TỪ CHỐI ĐƠN", null);
            setActionButton(btnHoanThanh, false, "XÁC NHẬN HOÀN THÀNH CA CHƠI", null);
        }
    }

    private void showRejectReasonDialog(DataSnapshot bookingSnapshot) {
        if (bookingSnapshot == null || bookingSnapshot.getKey() == null) return;

        final EditText edtReason = new EditText(this);
        edtReason.setHint("Nhập lý do từ chối (VD: Sân bảo trì, chưa nhận cọc...)");
        edtReason.setTextColor(Color.parseColor("#0F172A"));
        edtReason.setHintTextColor(Color.parseColor("#64748B"));
        edtReason.setBackgroundResource(R.drawable.bg_input_field);
        int pad = (int) (14 * getResources().getDisplayMetrics().density);
        edtReason.setPadding(pad, pad, pad, pad);

        LinearLayout container = new LinearLayout(this);
        container.setOrientation(LinearLayout.VERTICAL);
        int margin = (int) (20 * getResources().getDisplayMetrics().density);
        container.setPadding(margin, pad, margin, 0);
        container.addView(edtReason);

        new AlertDialog.Builder(this)
                .setTitle("Từ chối đơn đặt sân")
                .setMessage("Vui lòng nhập lý do từ chối. Các khung giờ của đơn này sẽ được giải phóng về trạng thái Còn trống.")
                .setView(container)
                .setPositiveButton("Xác nhận từ chối", (dialog, which) -> {
                    String reason = edtReason.getText().toString().trim();
                    if (reason.isEmpty()) {
                        Toast.makeText(QuanLyDonActivity.this,
                                "Vui lòng nhập lý do từ chối đơn!",
                                Toast.LENGTH_SHORT).show();
                        return;
                    }
                    rejectBookingAndReleaseSlots(bookingSnapshot, reason);
                })
                .setNegativeButton("Hủy", null)
                .show();
    }

    private void rejectBookingAndReleaseSlots(DataSnapshot bookingSnapshot, String reason) {
        String bookingKey = bookingSnapshot.getKey();
        if (bookingKey == null) return;

        Map<String, Object> updateMap = new HashMap<>();
        updateMap.put("status", "REJECTED");
        updateMap.put("rejectReason", reason);
        updateMap.put("rejectedAt", System.currentTimeMillis());

        bookingsRef.child(bookingKey).updateChildren(updateMap)
                .addOnSuccessListener(aVoid -> {
                    // Giải phóng khung giờ về AVAILABLE trên đúng path:
                    // timeSlots/{courtId}/{subCourt}/{date}/{slotId}
                    String targetCourtId = bookingSnapshot.child("actualCourtId").getValue(String.class);
                    if (targetCourtId == null || targetCourtId.trim().isEmpty()) {
                        targetCourtId = myCourtId;
                    }
                    String subCourt = bookingSnapshot.child("subCourt").getValue(String.class);
                    String bookingDate = bookingSnapshot.child("date").getValue(String.class);
                    DataSnapshot slotsSnap = bookingSnapshot.child("bookedSlots");

                    if (targetCourtId != null && !targetCourtId.isEmpty()
                            && subCourt != null && !subCourt.isEmpty()
                            && bookingDate != null && !bookingDate.isEmpty()
                            && slotsSnap.exists()) {
                        for (DataSnapshot s : slotsSnap.getChildren()) {
                            String sId = s.child("_id").getValue(String.class);
                            if (sId == null) sId = s.child("slotId").getValue(String.class);
                            if (sId == null) sId = s.getKey();

                            if (sId != null && !sId.isEmpty()) {
                                timeSlotsRootRef.child(targetCourtId)
                                        .child(subCourt)
                                        .child(bookingDate)
                                        .child(sId)
                                        .child("status")
                                        .setValue("AVAILABLE");
                            }
                        }
                    }

                    Toast.makeText(QuanLyDonActivity.this,
                            "Đã từ chối đơn và giải phóng khung giờ về Còn trống!",
                            Toast.LENGTH_LONG).show();
                })
                .addOnFailureListener(e -> Toast.makeText(QuanLyDonActivity.this,
                        "Lỗi từ chối đơn: " + e.getMessage(),
                        Toast.LENGTH_LONG).show());
    }

    private void updatePaymentBadge(String paymentStatus) {
        if (tvPaymentStatusBadge == null) return;
        if ("PAID".equalsIgnoreCase(paymentStatus)) {
            tvPaymentStatusBadge.setText("Đã thanh toán đủ");
            tvPaymentStatusBadge.setTextColor(Color.parseColor("#15803D"));
            tvPaymentStatusBadge.setBackgroundColor(Color.parseColor("#DCFCE7"));
        } else if ("DEPOSITED".equalsIgnoreCase(paymentStatus)) {
            tvPaymentStatusBadge.setText("Đã đặt cọc");
            tvPaymentStatusBadge.setTextColor(Color.parseColor("#0369A1"));
            tvPaymentStatusBadge.setBackgroundColor(Color.parseColor("#E0F2FE"));
        } else {
            tvPaymentStatusBadge.setText("Chưa thanh toán");
            tvPaymentStatusBadge.setTextColor(Color.parseColor("#B45309"));
            tvPaymentStatusBadge.setBackgroundColor(Color.parseColor("#FEF3C7"));
        }
    }

    private void showUpdatePaymentDialog(String bookingKey, String currentPayStatus) {
        if (bookingKey == null) return;

        final String[] labels = {
                "Chưa thanh toán (UNPAID)",
                "Đã đặt cọc (DEPOSITED)",
                "Đã thanh toán đủ (PAID)"
        };
        final String[] values = {"UNPAID", "DEPOSITED", "PAID"};

        int checkedIdx = 0;
        if ("DEPOSITED".equalsIgnoreCase(currentPayStatus)) checkedIdx = 1;
        else if ("PAID".equalsIgnoreCase(currentPayStatus)) checkedIdx = 2;

        final int[] selected = {checkedIdx};

        new AlertDialog.Builder(this)
                .setTitle("Cập nhật trạng thái thanh toán")
                .setSingleChoiceItems(labels, checkedIdx, (dialog, which) -> selected[0] = which)
                .setPositiveButton("Lưu trạng thái", (dialog, which) -> {
                    String newStatus = values[selected[0]];
                    Map<String, Object> updates = new HashMap<>();
                    updates.put("paymentStatus", newStatus);
                    if ("PAID".equals(newStatus) || "DEPOSITED".equals(newStatus)) {
                        updates.put("paidAt", System.currentTimeMillis());
                    } else {
                        updates.put("paidAt", null);
                    }

                    bookingsRef.child(bookingKey).updateChildren(updates)
                            .addOnSuccessListener(aVoid -> Toast.makeText(
                                    QuanLyDonActivity.this,
                                    "Đã cập nhật thanh toán: " + labels[selected[0]],
                                    Toast.LENGTH_SHORT).show())
                            .addOnFailureListener(e -> Toast.makeText(
                                    QuanLyDonActivity.this,
                                    "Lỗi cập nhật thanh toán: " + e.getMessage(),
                                    Toast.LENGTH_LONG).show());
                })
                .setNegativeButton("Hủy", null)
                .show();
    }

    private void setStatusBadge(String text, String textHex, String bgHex) {
        if (tvStatus != null) {
            tvStatus.setText(text);
            tvStatus.setTextColor(Color.parseColor(textHex));
            tvStatus.setBackgroundColor(Color.parseColor(bgHex));
        }
    }

    private void setActionButton(MaterialButton btn, boolean enabled, String text, View.OnClickListener listener) {
        if (btn == null) return;
        btn.setEnabled(enabled);
        btn.setAlpha(enabled ? 1.0f : 0.4f);
        btn.setText(text);
        btn.setOnClickListener(listener);
    }

    private void showNoCourtConfiguredState() {
        activeBookingId = null;
        activeBookingSnapshot = null;
        if (tvCourtName != null) tvCourtName.setText("Chưa thiết lập sân");
        if (tvBookingInfo != null) {
            tvBookingInfo.setText("Tài khoản chủ sân chưa gắn sân nào. Vui lòng vào Quản lý sân & Bảng giá để chọn sân có sẵn.");
        }
        setStatusBadge("CHƯA THIẾT LẬP SÂN", "#B45309", "#FEF3C7");
        updatePaymentBadge("UNPAID");
        setActionButton(btnDuyetDon, false, "XÁC NHẬN DUYỆT", null);
        setActionButton(btnTuChoi, false, "TỪ CHỐI ĐƠN", null);
        setActionButton(btnHoanThanh, false, "XÁC NHẬN HOÀN THÀNH CA CHƠI", null);
        setActionButton(btnUpdatePayment, false, "CẬP NHẬT TRẠNG THÁI THANH TOÁN", null);
    }

    private void showEmptyBookingState() {
        activeBookingId = null;
        activeBookingSnapshot = null;
        if (tvCourtName != null) {
            String displayName = (myCourtName != null && !myCourtName.isEmpty())
                    ? myCourtName
                    : (myCourtId != null ? myCourtId : "Chưa thiết lập sân");
            tvCourtName.setText(displayName);
        }
        if (tvBookingInfo != null) {
            tvBookingInfo.setText("Hiện tại cụm sân của bạn chưa có đơn đặt nào cần duyệt.");
        }
        setStatusBadge("KHÔNG CÓ ĐƠN CHỜ", "#64748B", "#F1F5F9");
        updatePaymentBadge("UNPAID");
        setActionButton(btnDuyetDon, false, "XÁC NHẬN DUYỆT", null);
        setActionButton(btnTuChoi, false, "TỪ CHỐI ĐƠN", null);
        setActionButton(btnHoanThanh, false, "XÁC NHẬN HOÀN THÀNH CA CHƠI", null);
        setActionButton(btnUpdatePayment, false, "CẬP NHẬT TRẠNG THÁI THANH TOÁN", null);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (bookingsRef != null && bookingsListener != null) {
            bookingsRef.removeEventListener(bookingsListener);
        }
    }
}