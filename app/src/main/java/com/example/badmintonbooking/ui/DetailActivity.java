package com.example.badmintonbooking.ui;

import android.graphics.Color;
import android.os.Bundle;
import android.view.View;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

import com.example.badmintonbooking.R;
import com.example.badmintonbooking.viewmodel.BookingViewModel;
import com.google.android.material.button.MaterialButton;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.database.*;

import java.text.DecimalFormat;
import java.util.HashMap;
import java.util.Map;

public class DetailActivity extends AppCompatActivity {

    private TextView tvDetailBookingId, tvDetailCourtName, tvDetailTimeSlots, tvDetailTotalAmount, tvDetailPaymentStatus;
    private TextView tvStatusChoXacNhan, tvStatusDaXacNhan, tvStatusHoanThanh;
    private MaterialButton btnHuyDon, btnDanhGia;

    private DatabaseReference rootRef, bookingRef;
    private ValueEventListener bookingListener;

    private String bookingId;
    private String displayCourtName;
    private String actualCourtId;
    private String rejectReason;
    private boolean isReviewed = false;
    private String currentStatus = "PENDING";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_detail);

        bookingId = getIntent().getStringExtra("BOOKING_ID");
        if (bookingId == null) {
            Toast.makeText(this, "Không tìm thấy mã đơn hàng!", Toast.LENGTH_SHORT).show();
            finish();
            return;
        }

        ImageView btnBack = findViewById(R.id.btnBack);
        if (btnBack != null) btnBack.setOnClickListener(v -> finish());

        tvDetailBookingId = findViewById(R.id.tvDetailBookingId);
        tvDetailCourtName = findViewById(R.id.tvDetailCourtName);
        tvDetailTimeSlots = findViewById(R.id.tvDetailTimeSlots);
        tvDetailTotalAmount = findViewById(R.id.tvDetailTotalAmount);
        tvDetailPaymentStatus = findViewById(R.id.tvDetailPaymentStatus);

        tvStatusChoXacNhan = findViewById(R.id.tvStatusChoXacNhan);
        tvStatusDaXacNhan = findViewById(R.id.tvStatusDaXacNhan);
        tvStatusHoanThanh = findViewById(R.id.tvStatusHoanThanh);

        btnHuyDon = findViewById(R.id.btnHuyDon);
        btnDanhGia = findViewById(R.id.btnDanhGia);

        rootRef = FirebaseDatabase.getInstance(BookingViewModel.DATABASE_URL).getReference();
        bookingRef = rootRef.child("bookings").child(bookingId);

        loadBookingDetailsSafely();

        btnHuyDon.setOnClickListener(v -> handleCancelBooking());
        btnDanhGia.setOnClickListener(v -> showReviewDialog());
    }

    private void loadBookingDetailsSafely() {
        bookingListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                try {
                    if (!snapshot.exists()) return;

                    String shortId = bookingId.length() > 6 ? bookingId.substring(0, 6) : bookingId;
                    tvDetailBookingId.setText("Mã đơn: #" + shortId);

                    displayCourtName = snapshot.child("courtId").getValue(String.class);
                    actualCourtId = snapshot.child("actualCourtId").getValue(String.class);
                    rejectReason = snapshot.child("rejectReason").getValue(String.class);

                    if (displayCourtName != null) tvDetailCourtName.setText(displayCourtName);

                    double total = 0.0;
                    Object tObj = snapshot.child("totalPrice").getValue();
                    if (tObj instanceof Number) total = ((Number) tObj).doubleValue();
                    tvDetailTotalAmount.setText("Tổng thanh toán: " + new DecimalFormat("###,###,###").format(total) + " VNĐ");

                    String paymentStatus = snapshot.child("paymentStatus").getValue(String.class);
                    updatePaymentStatusUI(paymentStatus);

                    // Đọc danh sách ca giờ đặt
                    DataSnapshot slotsSnap = snapshot.child("bookedSlots");
                    if (slotsSnap.exists()) {
                        StringBuilder sb = new StringBuilder("Khung giờ đặt:\n");
                        for (DataSnapshot s : slotsSnap.getChildren()) {
                            String st = s.child("startTime").getValue(String.class);
                            String et = s.child("endTime").getValue(String.class);
                            if (st != null && et != null) {
                                sb.append("• ").append(st).append(" - ").append(et).append("\n");
                            }
                        }
                        tvDetailTimeSlots.setText(sb.toString().trim());
                    }

                    currentStatus = snapshot.child("status").getValue(String.class);
                    if (currentStatus == null) currentStatus = "PENDING";
                    updateStatusUI(currentStatus);

                    // Chỉ hiển thị và cho phép Đánh giá khi đơn ở trạng thái COMPLETED (UC32)
                    Boolean rev = snapshot.child("reviewed").getValue(Boolean.class);
                    isReviewed = Boolean.TRUE.equals(rev);

                    if ("COMPLETED".equalsIgnoreCase(currentStatus)) {
                        btnDanhGia.setVisibility(View.VISIBLE);
                        if (isReviewed) {
                            btnDanhGia.setEnabled(false);
                            btnDanhGia.setText("Đã đánh giá ⭐");
                            btnDanhGia.setAlpha(0.5f);
                        } else {
                            btnDanhGia.setEnabled(true);
                            btnDanhGia.setText("Đánh giá sân");
                            btnDanhGia.setAlpha(1.0f);
                        }
                    } else {
                        btnDanhGia.setVisibility(View.GONE);
                        btnDanhGia.setEnabled(false);
                    }

                    // CHẶN HỦY ĐƠN KHI ĐÃ HOÀN THÀNH, ĐÃ HỦY HOẶC BỊ TỪ CHỐI
                    if ("COMPLETED".equalsIgnoreCase(currentStatus)
                            || "CANCELLED".equalsIgnoreCase(currentStatus)
                            || "REJECTED".equalsIgnoreCase(currentStatus)) {
                        btnHuyDon.setEnabled(false);
                        btnHuyDon.setVisibility(View.GONE);
                    } else {
                        btnHuyDon.setEnabled(true);
                        btnHuyDon.setVisibility(View.VISIBLE);
                        btnHuyDon.setText("Hủy đơn đặt");
                        btnHuyDon.setAlpha(1.0f);
                    }
                } catch (Exception e) {
                    Toast.makeText(DetailActivity.this, "Lỗi nạp đơn: " + e.getMessage(), Toast.LENGTH_SHORT).show();
                }
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {}
        };
        bookingRef.addValueEventListener(bookingListener);
    }

    private void updatePaymentStatusUI(String paymentStatus) {
        if (tvDetailPaymentStatus == null) return;
        if ("PAID".equalsIgnoreCase(paymentStatus)) {
            tvDetailPaymentStatus.setText("Thanh toán: Đã thanh toán đủ");
            tvDetailPaymentStatus.setTextColor(Color.parseColor("#15803D"));
            tvDetailPaymentStatus.setBackgroundColor(Color.parseColor("#DCFCE7"));
        } else if ("DEPOSITED".equalsIgnoreCase(paymentStatus)) {
            tvDetailPaymentStatus.setText("Thanh toán: Đã đặt cọc");
            tvDetailPaymentStatus.setTextColor(Color.parseColor("#0369A1"));
            tvDetailPaymentStatus.setBackgroundColor(Color.parseColor("#E0F2FE"));
        } else {
            tvDetailPaymentStatus.setText("Thanh toán: Chưa thanh toán");
            tvDetailPaymentStatus.setTextColor(Color.parseColor("#B45309"));
            tvDetailPaymentStatus.setBackgroundColor(Color.parseColor("#FEF3C7"));
        }
    }

    private void updateStatusUI(String status) {
        tvStatusChoXacNhan.setText("○  Chờ xác nhận thanh toán");
        tvStatusChoXacNhan.setBackgroundColor(Color.parseColor("#F1F5F9"));
        tvStatusChoXacNhan.setTextColor(Color.parseColor("#64748B"));

        tvStatusDaXacNhan.setText("○  Đã xác nhận đặt sân");
        tvStatusDaXacNhan.setBackgroundColor(Color.parseColor("#F1F5F9"));
        tvStatusDaXacNhan.setTextColor(Color.parseColor("#64748B"));

        tvStatusHoanThanh.setText("○  Hoàn thành ca chơi");
        tvStatusHoanThanh.setBackgroundColor(Color.parseColor("#F1F5F9"));
        tvStatusHoanThanh.setTextColor(Color.parseColor("#64748B"));

        if ("PENDING".equalsIgnoreCase(status)) {
            tvStatusChoXacNhan.setText("●  Chờ xác nhận thanh toán");
            tvStatusChoXacNhan.setBackgroundColor(Color.parseColor("#FEF3C7"));
            tvStatusChoXacNhan.setTextColor(Color.parseColor("#B45309"));
        } else if ("CONFIRMED".equalsIgnoreCase(status)) {
            tvStatusDaXacNhan.setText("●  Đã xác nhận đặt sân");
            tvStatusDaXacNhan.setBackgroundColor(Color.parseColor("#DCFCE7"));
            tvStatusDaXacNhan.setTextColor(Color.parseColor("#15803D"));
        } else if ("COMPLETED".equalsIgnoreCase(status)) {
            tvStatusHoanThanh.setText("●  Hoàn thành ca chơi");
            tvStatusHoanThanh.setBackgroundColor(Color.parseColor("#DCFCE7"));
            tvStatusHoanThanh.setTextColor(Color.parseColor("#15803D"));
        } else if ("REJECTED".equalsIgnoreCase(status)) {
            String reasonSuffix = (rejectReason != null && !rejectReason.trim().isEmpty())
                    ? " (" + rejectReason.trim() + ")"
                    : "";
            tvStatusChoXacNhan.setText("●  Đơn bị chủ sân từ chối" + reasonSuffix);
            tvStatusChoXacNhan.setBackgroundColor(Color.parseColor("#FEE2E2"));
            tvStatusChoXacNhan.setTextColor(Color.parseColor("#DC2626"));
        } else if ("CANCELLED".equalsIgnoreCase(status)) {
            tvStatusChoXacNhan.setText("●  Đơn đặt đã bị hủy");
            tvStatusChoXacNhan.setBackgroundColor(Color.parseColor("#FEE2E2"));
            tvStatusChoXacNhan.setTextColor(Color.parseColor("#DC2626"));
        }
    }

    private void handleCancelBooking() {
        if ("COMPLETED".equalsIgnoreCase(currentStatus)) {
            Toast.makeText(this, "Ca chơi đã hoàn thành, không thể hủy đơn đặt!", Toast.LENGTH_SHORT).show();
            return;
        }
        if ("CANCELLED".equalsIgnoreCase(currentStatus) || "REJECTED".equalsIgnoreCase(currentStatus)) {
            Toast.makeText(this, "Đơn đặt này đã kết thúc, không thể hủy!", Toast.LENGTH_SHORT).show();
            return;
        }

        new AlertDialog.Builder(this)
                .setTitle("Hủy lịch đặt")
                .setMessage("Bạn có chắc chắn muốn hủy đơn đặt sân này? Khung giờ sẽ được giải phóng ngay lập tức.")
                .setPositiveButton("Hủy đơn", (dialog, which) -> {
                    bookingRef.child("status").setValue("CANCELLED");

                    bookingRef.addListenerForSingleValueEvent(new ValueEventListener() {
                        @Override
                        public void onDataChange(@NonNull DataSnapshot snapshot) {
                            try {
                                String targetCourtId = snapshot.child("actualCourtId").getValue(String.class);
                                String subCourt = snapshot.child("subCourt").getValue(String.class);
                                String bookingDate = snapshot.child("date").getValue(String.class);

                                // Chỉ giải phóng đúng slot thuộc targetCourtId đã đặt (KHÔNG đụng vào court_01)
                                if (targetCourtId != null && !targetCourtId.trim().isEmpty()
                                        && subCourt != null && !subCourt.trim().isEmpty()
                                        && bookingDate != null && !bookingDate.trim().isEmpty()) {

                                    DatabaseReference dateSlotsRef = rootRef.child("timeSlots")
                                            .child(targetCourtId.trim())
                                            .child(subCourt.trim())
                                            .child(bookingDate.trim());

                                    DataSnapshot slotsSnap = snapshot.child("bookedSlots");
                                    if (slotsSnap.exists()) {
                                        for (DataSnapshot s : slotsSnap.getChildren()) {
                                            String sId = s.child("_id").getValue(String.class);
                                            if (sId == null) sId = s.child("slotId").getValue(String.class);
                                            if (sId == null) sId = s.getKey();

                                            if (sId != null && !sId.isEmpty()) {
                                                dateSlotsRef.child(sId).child("status").setValue("AVAILABLE");
                                            }
                                        }
                                    }
                                }

                                Toast.makeText(DetailActivity.this, "🎉 Đã hủy đơn và trả sân về trạng thái Còn trống!", Toast.LENGTH_SHORT).show();
                            } catch (Exception e) {
                                Toast.makeText(DetailActivity.this, "Lỗi hủy: " + e.getMessage(), Toast.LENGTH_SHORT).show();
                            }
                        }

                        @Override
                        public void onCancelled(@NonNull DatabaseError error) {}
                    });
                })
                .setNegativeButton("Đóng", null)
                .show();
    }

    private void showReviewDialog() {
        if (!"COMPLETED".equalsIgnoreCase(currentStatus)) {
            Toast.makeText(this, "Chỉ có thể đánh giá sau khi hoàn thành ca chơi!", Toast.LENGTH_SHORT).show();
            return;
        }
        if (isReviewed) {
            Toast.makeText(this, "Bạn đã đánh giá đơn này rồi!", Toast.LENGTH_SHORT).show();
            return;
        }

        final String targetCourtId = (actualCourtId != null && !actualCourtId.trim().isEmpty())
                ? actualCourtId.trim()
                : null;
        if (targetCourtId == null) {
            Toast.makeText(this, "Không xác định được mã cụm sân để lưu đánh giá!", Toast.LENGTH_SHORT).show();
            return;
        }

        String targetName = (displayCourtName != null && !displayCourtName.isEmpty()) ? displayCourtName : targetCourtId;
        RatingDialog ratingDialog = new RatingDialog(targetName, (rating, comment) -> {
            String userId = FirebaseAuth.getInstance().getCurrentUser() != null
                    ? FirebaseAuth.getInstance().getCurrentUser().getUid() : "anonymous";
            String userEmail = FirebaseAuth.getInstance().getCurrentUser() != null
                    ? FirebaseAuth.getInstance().getCurrentUser().getEmail() : "anonymous";

            // Lưu đánh giá vào đúng nhánh reviews/{actualCourtId}
            DatabaseReference revRef = rootRef.child("reviews").child(targetCourtId);

            String rId = revRef.push().getKey();
            Map<String, Object> map = new HashMap<>();
            map.put("bookingId", bookingId);
            map.put("courtId", targetCourtId);
            map.put("userId", userId);
            map.put("userEmail", userEmail);
            map.put("rating", rating);
            map.put("comment", comment);
            map.put("createdAt", System.currentTimeMillis());

            if (rId != null) {
                revRef.child(rId).setValue(map)
                        .addOnSuccessListener(aVoid -> {
                            bookingRef.child("reviewed").setValue(true);
                            recalculateCourtRating(targetCourtId);
                            Toast.makeText(DetailActivity.this, "🎉 Cảm ơn bạn đã gửi đánh giá!", Toast.LENGTH_SHORT).show();
                        })
                        .addOnFailureListener(e -> Toast.makeText(DetailActivity.this,
                                "Lỗi lưu đánh giá: " + e.getMessage(),
                                Toast.LENGTH_LONG).show());
            }
        });
        ratingDialog.show(getSupportFragmentManager(), "RatingDialog");
    }

    /**
     * Tính lại điểm trung bình (rating) và tổng số đánh giá (reviewCount)
     * từ nhánh reviews/{actualCourtId} rồi cập nhật lên courts/{actualCourtId}.
     */
    private void recalculateCourtRating(String targetCourtId) {
        rootRef.child("reviews").child(targetCourtId)
                .addListenerForSingleValueEvent(new ValueEventListener() {
                    @Override
                    public void onDataChange(@NonNull DataSnapshot snapshot) {
                        int count = 0;
                        double sum = 0.0;
                        for (DataSnapshot item : snapshot.getChildren()) {
                            Object rObj = item.child("rating").getValue();
                            if (rObj instanceof Number) {
                                sum += ((Number) rObj).doubleValue();
                                count++;
                            }
                        }
                        if (count > 0) {
                            double avg = Math.round((sum / count) * 10.0) / 10.0;
                            Map<String, Object> courtRatingUpdate = new HashMap<>();
                            courtRatingUpdate.put("rating", avg);
                            courtRatingUpdate.put("reviewCount", count);
                            rootRef.child("courts").child(targetCourtId).updateChildren(courtRatingUpdate);
                        }
                    }

                    @Override
                    public void onCancelled(@NonNull DatabaseError error) {}
                });
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (bookingRef != null && bookingListener != null) {
            bookingRef.removeEventListener(bookingListener);
        }
    }
}