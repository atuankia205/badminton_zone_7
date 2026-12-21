package com.example.badmintonbooking.viewmodel;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;

import com.example.badmintonbooking.data.TimeSlot;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.MutableData;
import com.google.firebase.database.Transaction;
import com.google.firebase.database.ValueEventListener;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

public class BookingViewModel extends ViewModel {

    public static final String DATABASE_URL =
            "https://badminton-booking-9e3a2-default-rtdb.asia-southeast1.firebasedatabase.app/";

    public interface OnBookingTransactionCallback {
        void onSuccess();
        void onFailure(String message);
    }

    private final MutableLiveData<List<TimeSlot>> timeSlotsLiveData = new MutableLiveData<>();
    private final MutableLiveData<String> errorLiveData = new MutableLiveData<>();
    private final MutableLiveData<String> bookingResultLiveData = new MutableLiveData<>();
    private final DatabaseReference timeSlotsRootRef;

    public BookingViewModel() {
        timeSlotsRootRef = FirebaseDatabase.getInstance(DATABASE_URL).getReference("timeSlots");
    }

    public LiveData<String> getBookingResult() {
        return bookingResultLiveData;
    }

    public LiveData<List<TimeSlot>> getTimeSlots() {
        return timeSlotsLiveData;
    }

    public LiveData<String> getError() {
        return errorLiveData;
    }

    /**
     * Đường dẫn chuẩn duy nhất toàn ứng dụng:
     * timeSlots/{courtId}/{subCourt}/{date}
     */
    public DatabaseReference getDateSlotsRef(String courtId, String subCourt, String date) {
        return timeSlotsRootRef.child(courtId).child(subCourt).child(date);
    }

    /**
     * Đặt 1 khung giờ đơn lẻ bằng Firebase Transaction trên path chuẩn:
     * timeSlots/{courtId}/{subCourt}/{date}/{slotId}
     */
    public void bookTimeSlot(String courtId, String subCourt, String date, String slotId) {
        DatabaseReference slotRef = getDateSlotsRef(courtId, subCourt, date).child(slotId);
        AtomicReference<String> conflictStatus = new AtomicReference<>(null);

        slotRef.runTransaction(new Transaction.Handler() {
            @NonNull
            @Override
            public Transaction.Result doTransaction(@NonNull MutableData currentData) {
                String currentStatus = currentData.child("status").getValue(String.class);
                if ("BOOKED".equalsIgnoreCase(currentStatus)
                        || "LOCKED".equalsIgnoreCase(currentStatus)
                        || "HELD".equalsIgnoreCase(currentStatus)) {
                    conflictStatus.set(currentStatus);
                    return Transaction.abort();
                }

                currentData.child("status").setValue("BOOKED");
                return Transaction.success(currentData);
            }

            @Override
            public void onComplete(@Nullable DatabaseError error, boolean committed, @Nullable DataSnapshot currentData) {
                if (error != null) {
                    bookingResultLiveData.setValue("Lỗi đặt sân: " + error.getMessage());
                } else if (committed) {
                    bookingResultLiveData.setValue("Đặt sân thành công!");
                } else if ("LOCKED".equalsIgnoreCase(conflictStatus.get())) {
                    bookingResultLiveData.setValue("Rất tiếc, khung giờ này vừa bị chủ sân khóa!");
                } else {
                    bookingResultLiveData.setValue("Rất tiếc, sân vừa bị người khác đặt mất!");
                }
            }
        });
    }

    /**
     * Đặt đồng thời 1 hoặc nhiều khung giờ bằng Firebase Transaction nguyên tử (all-or-nothing)
     * trên đúng nhánh timeSlots/{courtId}/{subCourt}/{date}/{slotId}.
     * Nếu bất kỳ khung giờ nào đã BOOKED hoặc LOCKED, toàn bộ giao dịch sẽ abort().
     */
    public void bookTimeSlotsWithTransaction(
            String courtId,
            String subCourt,
            String date,
            List<TimeSlot> selectedSlots,
            OnBookingTransactionCallback callback
    ) {
        if (selectedSlots == null || selectedSlots.isEmpty()) {
            if (callback != null) callback.onFailure("Vui lòng chọn ít nhất 1 khung giờ!");
            return;
        }

        DatabaseReference dateRef = getDateSlotsRef(courtId, subCourt, date);
        AtomicReference<String> conflictReason = new AtomicReference<>(null);

        dateRef.runTransaction(new Transaction.Handler() {
            @NonNull
            @Override
            public Transaction.Result doTransaction(@NonNull MutableData currentData) {
                // Kiểm tra tất cả slot trước khi ghi để đảm bảo nguyên tử
                for (TimeSlot slot : selectedSlots) {
                    String sId = slot.get_id();
                    if (sId == null || sId.isEmpty()) continue;

                    MutableData slotNode = currentData.child(sId);
                    String currentStatus = slotNode.child("status").getValue(String.class);

                    if ("LOCKED".equalsIgnoreCase(currentStatus)) {
                        conflictReason.set("Khung giờ " + slot.getStartTime() + " - " + slot.getEndTime() + " đã bị chủ sân khóa!");
                        return Transaction.abort();
                    }
                    if ("BOOKED".equalsIgnoreCase(currentStatus) || "HELD".equalsIgnoreCase(currentStatus)) {
                        conflictReason.set("Khung giờ " + slot.getStartTime() + " - " + slot.getEndTime() + " vừa có người khác đặt mất!");
                        return Transaction.abort();
                    }
                }

                // Toàn bộ slot đều AVAILABLE (hoặc chưa khởi tạo) -> khóa sang BOOKED
                for (TimeSlot slot : selectedSlots) {
                    String sId = slot.get_id();
                    if (sId == null || sId.isEmpty()) continue;

                    MutableData slotNode = currentData.child(sId);
                    if (slotNode.child("_id").getValue() == null) {
                        slotNode.child("_id").setValue(sId);
                    }
                    if (slotNode.child("courtId").getValue() == null) {
                        slotNode.child("courtId").setValue(courtId);
                    }
                    if (slotNode.child("date").getValue() == null) {
                        slotNode.child("date").setValue(date);
                    }
                    if (slotNode.child("startTime").getValue() == null) {
                        slotNode.child("startTime").setValue(slot.getStartTime());
                    }
                    if (slotNode.child("endTime").getValue() == null) {
                        slotNode.child("endTime").setValue(slot.getEndTime());
                    }
                    slotNode.child("price").setValue(slot.getPrice());
                    slotNode.child("status").setValue("BOOKED");
                }

                return Transaction.success(currentData);
            }

            @Override
            public void onComplete(@Nullable DatabaseError error, boolean committed, @Nullable DataSnapshot currentData) {
                if (error != null) {
                    String msg = "Lỗi giao dịch đặt sân: " + error.getMessage();
                    bookingResultLiveData.setValue(msg);
                    if (callback != null) callback.onFailure(msg);
                } else if (committed) {
                    bookingResultLiveData.setValue("Đặt sân thành công!");
                    if (callback != null) callback.onSuccess();
                } else {
                    String msg = conflictReason.get() != null
                            ? conflictReason.get()
                            : "Rất tiếc, khung giờ bạn chọn vừa có người đặt hoặc đã bị khóa!";
                    bookingResultLiveData.setValue(msg);
                    if (callback != null) callback.onFailure(msg);
                }
            }
        });
    }

    public void loadTimeSlotsForDate(String courtId, String subCourt, String date) {
        getDateSlotsRef(courtId, subCourt, date).addValueEventListener(new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                List<TimeSlot> slots = new ArrayList<>();
                for (DataSnapshot dataSnapshot : snapshot.getChildren()) {
                    TimeSlot slot = dataSnapshot.getValue(TimeSlot.class);
                    if (slot != null) {
                        if (slot.get_id() == null) slot.set_id(dataSnapshot.getKey());
                        slots.add(slot);
                    }
                }
                timeSlotsLiveData.setValue(slots);
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                errorLiveData.setValue("Lỗi tải dữ liệu: " + error.getMessage());
            }
        });
    }
}
