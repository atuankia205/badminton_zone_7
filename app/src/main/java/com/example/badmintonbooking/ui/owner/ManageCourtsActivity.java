package com.example.badmintonbooking.ui.owner;

import android.os.Bundle;
import android.util.Log;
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

import com.example.badmintonbooking.R;
import com.google.android.material.button.MaterialButton;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.ValueEventListener;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class ManageCourtsActivity extends AppCompatActivity {

    private static final String TAG = "MANAGE_COURTS";
    private static final String DATABASE_URL =
            "https://badminton-booking-9e3a2-default-rtdb.asia-southeast1.firebasedatabase.app/";

    private EditText etCourtName, etCourtAddress, etCourtCount, etCourtPrice;
    private EditText etPeakPrice, etPeakStartHour, etPeakEndHour;
    private MaterialButton btnSaveCourtInfo, btnProposeNewCourt;
    private LinearLayout layoutSelectExistingCourt;
    private TextView tvSelectExistingCourt, tvNoAvailableCourts;

    private DatabaseReference courtsRootRef, usersRootRef, userRef;
    private FirebaseUser currentUser;

    // Mã sân đã gắn cố định cho chủ sân (nếu có) và mã sân đang chọn tạm từ danh sách có sẵn
    private String assignedCourtId = null;
    private String selectedCourtId = null;
    private final List<CourtOption> availableCourts = new ArrayList<>();

    private static class CourtOption {
        final String courtId;
        final String courtName;
        final String address;
        final String totalCourts;
        final String price;

        CourtOption(String courtId, String courtName, String address, String totalCourts, String price) {
            this.courtId = courtId;
            this.courtName = courtName;
            this.address = address;
            this.totalCourts = totalCourts;
            this.price = price;
        }
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_manage_courts);

        ImageView btnBack = findViewById(R.id.btnBack);
        if (btnBack != null) btnBack.setOnClickListener(v -> finish());

        etCourtName = findViewById(R.id.etCourtName);
        etCourtAddress = findViewById(R.id.etCourtAddress);
        etCourtCount = findViewById(R.id.etCourtCount);
        etCourtPrice = findViewById(R.id.etCourtPrice);
        etPeakPrice = findViewById(R.id.etPeakPrice);
        etPeakStartHour = findViewById(R.id.etPeakStartHour);
        etPeakEndHour = findViewById(R.id.etPeakEndHour);
        btnSaveCourtInfo = findViewById(R.id.btnSaveCourtInfo);
        btnProposeNewCourt = findViewById(R.id.btnProposeNewCourt);
        layoutSelectExistingCourt = findViewById(R.id.layoutSelectExistingCourt);
        tvSelectExistingCourt = findViewById(R.id.tvSelectExistingCourt);
        tvNoAvailableCourts = findViewById(R.id.tvNoAvailableCourts);

        String passedCourtId = getIntent().getStringExtra("COURT_ID");
        if (passedCourtId != null && !passedCourtId.trim().isEmpty()) {
            assignedCourtId = passedCourtId.trim();
        }

        FirebaseDatabase db = FirebaseDatabase.getInstance(DATABASE_URL);
        courtsRootRef = db.getReference("courts");
        usersRootRef = db.getReference("users");

        currentUser = FirebaseAuth.getInstance().getCurrentUser();
        if (currentUser != null) {
            userRef = usersRootRef.child(currentUser.getUid());
        }

        if (tvSelectExistingCourt != null) {
            tvSelectExistingCourt.setOnClickListener(v -> showAvailableCourtsDialog());
        }

        loadCourtInfo();

        btnSaveCourtInfo.setOnClickListener(v -> saveCourtInfo());
        if (btnProposeNewCourt != null) {
            btnProposeNewCourt.setOnClickListener(v -> showProposeNewCourtDialog());
        }
    }

    private void loadCourtInfo() {
        if (userRef != null) {
            userRef.addListenerForSingleValueEvent(new ValueEventListener() {
                @Override
                public void onDataChange(@NonNull DataSnapshot userSnap) {
                    String savedCourtId = userSnap.child("courtId").getValue(String.class);
                    if (savedCourtId == null || savedCourtId.trim().isEmpty()) {
                        savedCourtId = userSnap.child("managedCourtId").getValue(String.class);
                    }

                    if (savedCourtId != null && !savedCourtId.trim().isEmpty()) {
                        assignedCourtId = savedCourtId.trim();
                    }

                    if (assignedCourtId == null || assignedCourtId.isEmpty()) {
                        // OWNER chưa có courtId -> chỉ cho chọn trong danh sách sân có sẵn chưa có chủ
                        clearForm();
                        showCourtPickerSection();
                        loadAvailableCourts();
                        return;
                    }

                    // OWNER đã có courtId -> ẩn bộ chọn sân, tải đúng thông tin của sân đó
                    hideCourtPickerSection();
                    enableSaveButton(true);
                    loadFromCourtsNode(assignedCourtId, userSnap);
                }

                @Override
                public void onCancelled(@NonNull DatabaseError error) {
                    Log.e(TAG, "Lỗi đọc users/{uid}: " + error.getMessage());
                    Toast.makeText(ManageCourtsActivity.this,
                            "Lỗi tải thông tin tài khoản: " + error.getMessage(),
                            Toast.LENGTH_SHORT).show();
                }
            });
        } else {
            Toast.makeText(this, "Vui lòng đăng nhập tài khoản Chủ sân!", Toast.LENGTH_SHORT).show();
            enableSaveButton(false);
        }
    }

    private void loadAvailableCourts() {
        // Bước 1: Quét node users/ để lấy danh sách các courtId đã có OWNER quản lý
        usersRootRef.addListenerForSingleValueEvent(new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot usersSnap) {
                Set<String> occupiedCourtIds = new HashSet<>();
                String myUid = currentUser != null ? currentUser.getUid() : "";

                for (DataSnapshot u : usersSnap.getChildren()) {
                    if (myUid.equals(u.getKey())) continue;
                    String role = u.child("role").getValue(String.class);
                    if (!"OWNER".equalsIgnoreCase(role)) continue;

                    String cId = u.child("courtId").getValue(String.class);
                    if (cId == null || cId.trim().isEmpty()) {
                        cId = u.child("managedCourtId").getValue(String.class);
                    }
                    if (cId != null && !cId.trim().isEmpty()) {
                        occupiedCourtIds.add(cId.trim());
                    }
                }

                // Bước 2: Quét node courts/ và lọc ra các sân chưa có chủ quản lý
                courtsRootRef.addListenerForSingleValueEvent(new ValueEventListener() {
                    @Override
                    public void onDataChange(@NonNull DataSnapshot courtsSnap) {
                        availableCourts.clear();

                        for (DataSnapshot c : courtsSnap.getChildren()) {
                            String nodeKey = c.getKey();
                            if (nodeKey == null || nodeKey.trim().isEmpty()) continue;

                            String fieldCourtId = c.child("courtId").getValue(String.class);
                            String ownerId = c.child("ownerId").getValue(String.class);

                            boolean isOccupiedByUser = occupiedCourtIds.contains(nodeKey)
                                    || (fieldCourtId != null && occupiedCourtIds.contains(fieldCourtId.trim()));
                            boolean isOwnedDirectly = ownerId != null
                                    && !ownerId.trim().isEmpty()
                                    && !ownerId.trim().equals(myUid);

                            if (isOccupiedByUser || isOwnedDirectly) {
                                continue;
                            }

                            String name = c.child("courtName").getValue(String.class);
                            String address = c.child("address").getValue(String.class);
                            Object countObj = c.child("totalCourts").getValue();
                            Object priceObj = c.child("price").getValue();

                            availableCourts.add(new CourtOption(
                                    nodeKey,
                                    name != null && !name.isEmpty() ? name : nodeKey,
                                    address != null ? address : "",
                                    countObj != null ? String.valueOf(countObj) : "",
                                    priceObj != null ? String.valueOf(priceObj) : ""
                            ));
                        }

                        if (availableCourts.isEmpty()) {
                            if (tvSelectExistingCourt != null) {
                                tvSelectExistingCourt.setVisibility(View.GONE);
                            }
                            if (tvNoAvailableCourts != null) {
                                tvNoAvailableCourts.setVisibility(View.VISIBLE);
                            }
                            enableSaveButton(false);
                            Toast.makeText(ManageCourtsActivity.this,
                                    "Hiện không còn sân có sẵn nào chưa có chủ quản lý",
                                    Toast.LENGTH_LONG).show();
                        } else {
                            if (tvSelectExistingCourt != null) {
                                tvSelectExistingCourt.setVisibility(View.VISIBLE);
                                tvSelectExistingCourt.setText("Chạm để chọn sân có sẵn (" + availableCourts.size() + " sân trống)...");
                                tvSelectExistingCourt.setTextColor(
                                        ContextCompat.getColor(ManageCourtsActivity.this, R.color.text_hint));
                            }
                            if (tvNoAvailableCourts != null) {
                                tvNoAvailableCourts.setVisibility(View.GONE);
                            }
                            enableSaveButton(true);
                        }
                    }

                    @Override
                    public void onCancelled(@NonNull DatabaseError error) {
                        Log.e(TAG, "Lỗi tải danh sách sân: " + error.getMessage());
                        Toast.makeText(ManageCourtsActivity.this,
                                "Lỗi tải danh sách sân: " + error.getMessage(),
                                Toast.LENGTH_SHORT).show();
                    }
                });
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                Log.e(TAG, "Lỗi đối chiếu danh sách chủ sân: " + error.getMessage());
                Toast.makeText(ManageCourtsActivity.this,
                        "Lỗi kiểm tra danh sách sân trống: " + error.getMessage(),
                        Toast.LENGTH_SHORT).show();
            }
        });
    }

    private void showAvailableCourtsDialog() {
        if (availableCourts.isEmpty()) {
            Toast.makeText(this, "Hiện không còn sân có sẵn nào chưa có chủ quản lý", Toast.LENGTH_SHORT).show();
            return;
        }

        String[] labels = new String[availableCourts.size()];
        for (int i = 0; i < availableCourts.size(); i++) {
            CourtOption opt = availableCourts.get(i);
            labels[i] = opt.address.isEmpty()
                    ? opt.courtName
                    : opt.courtName + "\n(" + opt.address + ")";
        }

        new AlertDialog.Builder(this)
                .setTitle("Chọn sân có sẵn để quản lý")
                .setItems(labels, (dialog, which) -> {
                    CourtOption chosen = availableCourts.get(which);
                    selectedCourtId = chosen.courtId;

                    if (tvSelectExistingCourt != null) {
                        tvSelectExistingCourt.setText(chosen.courtName);
                        tvSelectExistingCourt.setTextColor(
                                ContextCompat.getColor(this, R.color.text_primary));
                    }

                    etCourtName.setText(chosen.courtName);
                    etCourtAddress.setText(chosen.address);
                    etCourtCount.setText(chosen.totalCourts);
                    etCourtPrice.setText(chosen.price);
                })
                .setNegativeButton("Đóng", null)
                .show();
    }

    private void loadFromCourtsNode(String targetCourtId, DataSnapshot fallbackUserSnap) {
        courtsRootRef.child(targetCourtId).addListenerForSingleValueEvent(new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                if (snapshot.exists()) {
                    String name = snapshot.child("courtName").getValue(String.class);
                    String address = snapshot.child("address").getValue(String.class);
                    Object countObj = snapshot.child("totalCourts").getValue();
                    Object priceObj = snapshot.child("normalPrice").getValue();
                    if (priceObj == null) priceObj = snapshot.child("price").getValue();
                    Object peakPriceObj = snapshot.child("peakPrice").getValue();
                    Object peakStartObj = snapshot.child("peakStartHour").getValue();
                    Object peakEndObj = snapshot.child("peakEndHour").getValue();

                    if (name != null) etCourtName.setText(name);
                    if (address != null) etCourtAddress.setText(address);
                    if (countObj != null) etCourtCount.setText(String.valueOf(countObj));
                    if (priceObj != null) etCourtPrice.setText(String.valueOf(priceObj));
                    if (peakPriceObj != null && etPeakPrice != null) etPeakPrice.setText(String.valueOf(peakPriceObj));
                    if (peakStartObj != null && etPeakStartHour != null) etPeakStartHour.setText(String.valueOf(peakStartObj));
                    if (peakEndObj != null && etPeakEndHour != null) etPeakEndHour.setText(String.valueOf(peakEndObj));
                } else if (fallbackUserSnap != null && fallbackUserSnap.hasChild("courtName")) {
                    String name = fallbackUserSnap.child("courtName").getValue(String.class);
                    String address = fallbackUserSnap.child("courtAddress").getValue(String.class);
                    Object countObj = fallbackUserSnap.child("totalCourts").getValue();
                    Object priceObj = fallbackUserSnap.child("courtPrice").getValue();

                    if (name != null) etCourtName.setText(name);
                    if (address != null) etCourtAddress.setText(address);
                    if (countObj != null) etCourtCount.setText(String.valueOf(countObj));
                    if (priceObj != null) etCourtPrice.setText(String.valueOf(priceObj));
                }
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                Log.e(TAG, "Lỗi đọc courts/" + targetCourtId + ": " + error.getMessage());
            }
        });
    }

    private void saveCourtInfo() {
        String targetCourtId = (assignedCourtId != null && !assignedCourtId.isEmpty())
                ? assignedCourtId
                : selectedCourtId;

        if (targetCourtId == null || targetCourtId.isEmpty()) {
            Toast.makeText(this, "Vui lòng chọn 1 sân có sẵn từ danh sách trước khi lưu!", Toast.LENGTH_LONG).show();
            return;
        }

        String name = etCourtName.getText().toString().trim();
        String address = etCourtAddress.getText().toString().trim();
        String countStr = etCourtCount.getText().toString().trim();
        String priceStr = etCourtPrice.getText().toString().trim();
        String peakPriceStr = etPeakPrice != null ? etPeakPrice.getText().toString().trim() : "";
        String peakStartStr = etPeakStartHour != null ? etPeakStartHour.getText().toString().trim() : "";
        String peakEndStr = etPeakEndHour != null ? etPeakEndHour.getText().toString().trim() : "";

        if (name.isEmpty()) {
            Toast.makeText(this, "Vui lòng nhập tên sân!", Toast.LENGTH_SHORT).show();
            return;
        }

        Integer parsedCount = null;
        if (!countStr.isEmpty()) {
            try {
                int count = Integer.parseInt(countStr);
                if (count <= 0) {
                    Toast.makeText(this, "Số sân phải là số nguyên dương lớn hơn 0!", Toast.LENGTH_SHORT).show();
                    return;
                }
                parsedCount = count;
            } catch (NumberFormatException e) {
                Toast.makeText(this, "Số sân phải là số nguyên hợp lệ!", Toast.LENGTH_SHORT).show();
                return;
            }
        }

        Double parsedPrice = null;
        if (!priceStr.isEmpty()) {
            try {
                double price = Double.parseDouble(priceStr);
                if (price < 0) {
                    Toast.makeText(this, "Giá giờ thường phải >= 0!", Toast.LENGTH_SHORT).show();
                    return;
                }
                parsedPrice = price;
            } catch (NumberFormatException e) {
                Toast.makeText(this, "Giá giờ thường phải là chữ số hợp lệ!", Toast.LENGTH_SHORT).show();
                return;
            }
        }

        Double parsedPeakPrice = null;
        if (!peakPriceStr.isEmpty()) {
            try {
                double pp = Double.parseDouble(peakPriceStr);
                if (pp < 0) {
                    Toast.makeText(this, "Giá giờ cao điểm phải >= 0!", Toast.LENGTH_SHORT).show();
                    return;
                }
                parsedPeakPrice = pp;
            } catch (NumberFormatException e) {
                Toast.makeText(this, "Giá giờ cao điểm phải là chữ số hợp lệ!", Toast.LENGTH_SHORT).show();
                return;
            }
        }

        int peakStartHour = 17;
        int peakEndHour = 21;
        try {
            if (!peakStartStr.isEmpty()) peakStartHour = Integer.parseInt(peakStartStr);
            if (!peakEndStr.isEmpty()) peakEndHour = Integer.parseInt(peakEndStr);
            if (peakStartHour < 0 || peakStartHour > 23 || peakEndHour <= peakStartHour || peakEndHour > 24) {
                Toast.makeText(this, "Khung giờ cao điểm không hợp lệ (VD: 17 đến 21)!", Toast.LENGTH_SHORT).show();
                return;
            }
        } catch (NumberFormatException e) {
            Toast.makeText(this, "Giờ cao điểm phải là số nguyên (0-24)!", Toast.LENGTH_SHORT).show();
            return;
        }

        btnSaveCourtInfo.setEnabled(false);
        btnSaveCourtInfo.setText("Đang lưu...");

        // Dùng updateChildren để GIỮ NGUYÊN ảnh, tọa độ bản đồ, rating, reviewCount và các trường để trống
        Map<String, Object> courtMap = new HashMap<>();
        courtMap.put("courtName", name);
        if (!address.isEmpty()) {
            courtMap.put("address", address);
        }
        if (parsedCount != null) {
            courtMap.put("totalCourts", parsedCount);
        }
        if (parsedPrice != null) {
            courtMap.put("price", parsedPrice);
            courtMap.put("normalPrice", parsedPrice);
        }
        if (parsedPeakPrice != null) {
            courtMap.put("peakPrice", parsedPeakPrice);
        } else if (parsedPrice != null) {
            courtMap.put("peakPrice", parsedPrice);
        }
        courtMap.put("peakStartHour", peakStartHour);
        courtMap.put("peakEndHour", peakEndHour);

        if (currentUser != null) {
            courtMap.put("ownerId", currentUser.getUid());
            if (currentUser.getEmail() != null) {
                courtMap.put("ownerEmail", currentUser.getEmail());
            }
        }

        final Integer finalCount = parsedCount;
        final Double finalPrice = parsedPrice;

        courtsRootRef.child(targetCourtId).updateChildren(courtMap)
                .addOnSuccessListener(aVoid -> {
                    if (userRef != null) {
                        Map<String, Object> userCourtMap = new HashMap<>();
                        userCourtMap.put("courtId", targetCourtId);
                        userCourtMap.put("courtName", name);
                        if (!address.isEmpty()) {
                            userCourtMap.put("courtAddress", address);
                        }
                        if (finalCount != null) {
                            userCourtMap.put("totalCourts", finalCount);
                        }
                        if (finalPrice != null) {
                            userCourtMap.put("courtPrice", finalPrice);
                        }

                        userRef.updateChildren(userCourtMap)
                                .addOnSuccessListener(uVoid -> {
                                    assignedCourtId = targetCourtId;
                                    selectedCourtId = null;
                                    hideCourtPickerSection();
                                    resetSaveButton();
                                    Toast.makeText(ManageCourtsActivity.this,
                                            "Cập nhật thông tin sân & bảng giá thành công!",
                                            Toast.LENGTH_SHORT).show();
                                })
                                .addOnFailureListener(e -> {
                                    resetSaveButton();
                                    Log.e(TAG, "Lỗi cập nhật users/{uid}", e);
                                    Toast.makeText(ManageCourtsActivity.this,
                                            "Lỗi cập nhật tài khoản chủ sân: " + e.getMessage(),
                                            Toast.LENGTH_LONG).show();
                                });
                    } else {
                        resetSaveButton();
                        Toast.makeText(ManageCourtsActivity.this,
                                "Cập nhật thông tin sân thành công!",
                                Toast.LENGTH_SHORT).show();
                    }
                })
                .addOnFailureListener(e -> {
                    resetSaveButton();
                    Log.e(TAG, "Lỗi cập nhật courts/" + targetCourtId, e);
                    Toast.makeText(ManageCourtsActivity.this,
                            "Lỗi lưu thông tin sân: " + e.getMessage(),
                            Toast.LENGTH_LONG).show();
                });
    }

    private void showProposeNewCourtDialog() {
        if (currentUser == null) {
            Toast.makeText(this, "Vui lòng đăng nhập tài khoản Chủ sân!", Toast.LENGTH_SHORT).show();
            return;
        }

        float density = getResources().getDisplayMetrics().density;
        int padH = (int) (20 * density);
        int padV = (int) (10 * density);
        int fieldPad = (int) (12 * density);
        int marginBottom = (int) (10 * density);

        android.widget.ScrollView sv = new android.widget.ScrollView(this);
        LinearLayout container = new LinearLayout(this);
        container.setOrientation(LinearLayout.VERTICAL);
        container.setPadding(padH, padV, padH, padV);
        sv.addView(container);

        EditText etNewName = buildDialogInput("Tên cụm sân mới *", android.text.InputType.TYPE_CLASS_TEXT, fieldPad, marginBottom);
        EditText etNewAddr = buildDialogInput("Địa chỉ cụm sân *", android.text.InputType.TYPE_CLASS_TEXT, fieldPad, marginBottom);
        EditText etNewCount = buildDialogInput("Số lượng sân con (VD: 6) *", android.text.InputType.TYPE_CLASS_NUMBER, fieldPad, marginBottom);
        EditText etNewNormal = buildDialogInput("Giá giờ thường (VD: 80000) *", android.text.InputType.TYPE_CLASS_NUMBER, fieldPad, marginBottom);
        EditText etNewPeak = buildDialogInput("Giá giờ cao điểm 17h-21h (VD: 120000)", android.text.InputType.TYPE_CLASS_NUMBER, fieldPad, 0);

        container.addView(etNewName);
        container.addView(etNewAddr);
        container.addView(etNewCount);
        container.addView(etNewNormal);
        container.addView(etNewPeak);

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("Đề xuất cụm sân mới")
                .setMessage("Cụm sân mới sẽ ở trạng thái CHỜ DUYỆT (PENDING) cho đến khi Quản trị viên phê duyệt.")
                .setView(sv)
                .setPositiveButton("Gửi đề xuất", null)
                .setNegativeButton("Hủy", null)
                .create();

        dialog.setOnShowListener(d -> {
            android.widget.Button btnSend = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
            btnSend.setOnClickListener(v -> {
                String cName = etNewName.getText().toString().trim();
                String cAddr = etNewAddr.getText().toString().trim();
                String cCountStr = etNewCount.getText().toString().trim();
                String cNormalStr = etNewNormal.getText().toString().trim();
                String cPeakStr = etNewPeak.getText().toString().trim();

                if (cName.isEmpty() || cAddr.isEmpty() || cCountStr.isEmpty() || cNormalStr.isEmpty()) {
                    Toast.makeText(ManageCourtsActivity.this, "Vui lòng nhập đầy đủ các trường bắt buộc (*)!", Toast.LENGTH_SHORT).show();
                    return;
                }

                int totalCourts;
                double normalPrice;
                double peakPrice;
                try {
                    totalCourts = Integer.parseInt(cCountStr);
                    normalPrice = Double.parseDouble(cNormalStr);
                    peakPrice = cPeakStr.isEmpty() ? normalPrice : Double.parseDouble(cPeakStr);
                    if (totalCourts <= 0 || normalPrice < 0 || peakPrice < 0) {
                        Toast.makeText(ManageCourtsActivity.this, "Số sân và giá không hợp lệ!", Toast.LENGTH_SHORT).show();
                        return;
                    }
                } catch (NumberFormatException e) {
                    Toast.makeText(ManageCourtsActivity.this, "Số sân và giá tiền phải là số hợp lệ!", Toast.LENGTH_SHORT).show();
                    return;
                }

                String newCourtId = courtsRootRef.push().getKey();
                if (newCourtId == null) return;

                btnSend.setEnabled(false);
                btnSend.setText("Đang gửi...");

                Map<String, Object> newCourt = new HashMap<>();
                newCourt.put("courtId", newCourtId);
                newCourt.put("courtName", cName);
                newCourt.put("address", cAddr);
                newCourt.put("totalCourts", totalCourts);
                newCourt.put("price", normalPrice);
                newCourt.put("normalPrice", normalPrice);
                newCourt.put("peakPrice", peakPrice);
                newCourt.put("peakStartHour", 17);
                newCourt.put("peakEndHour", 21);
                newCourt.put("rating", 5.0);
                newCourt.put("reviewCount", 0);
                newCourt.put("ownerId", currentUser.getUid());
                newCourt.put("ownerEmail", currentUser.getEmail() != null ? currentUser.getEmail() : "");
                newCourt.put("approvalStatus", "PENDING");
                newCourt.put("createdAt", System.currentTimeMillis());

                courtsRootRef.child(newCourtId).setValue(newCourt)
                        .addOnSuccessListener(aVoid -> {
                            Toast.makeText(ManageCourtsActivity.this,
                                    "Đã gửi đề xuất cụm sân mới! Chờ Quản trị viên phê duyệt.",
                                    Toast.LENGTH_LONG).show();
                            dialog.dismiss();
                        })
                        .addOnFailureListener(e -> {
                            btnSend.setEnabled(true);
                            btnSend.setText("Gửi đề xuất");
                            Toast.makeText(ManageCourtsActivity.this,
                                    "Lỗi gửi đề xuất: " + e.getMessage(),
                                    Toast.LENGTH_LONG).show();
                        });
            });
        });

        dialog.show();
    }

    private EditText buildDialogInput(String hint, int inputType, int pad, int marginBottom) {
        EditText et = new EditText(this);
        et.setHint(hint);
        et.setInputType(inputType);
        et.setTextColor(android.graphics.Color.parseColor("#0F172A"));
        et.setHintTextColor(android.graphics.Color.parseColor("#64748B"));
        et.setTextSize(14);
        et.setBackgroundResource(R.drawable.bg_input_field);
        et.setPadding(pad, pad, pad, pad);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        params.bottomMargin = marginBottom;
        et.setLayoutParams(params);
        return et;
    }

    private void showCourtPickerSection() {
        if (layoutSelectExistingCourt != null) {
            layoutSelectExistingCourt.setVisibility(View.VISIBLE);
        }
    }

    private void hideCourtPickerSection() {
        if (layoutSelectExistingCourt != null) {
            layoutSelectExistingCourt.setVisibility(View.GONE);
        }
    }

    private void clearForm() {
        etCourtName.setText("");
        etCourtAddress.setText("");
        etCourtCount.setText("");
        etCourtPrice.setText("");
    }

    private void enableSaveButton(boolean enabled) {
        btnSaveCourtInfo.setEnabled(enabled);
        btnSaveCourtInfo.setAlpha(enabled ? 1.0f : 0.5f);
    }

    private void resetSaveButton() {
        enableSaveButton(true);
        btnSaveCourtInfo.setText("LƯU THAY ĐỔI");
    }
}