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
    private MaterialButton btnSaveCourtInfo;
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
        btnSaveCourtInfo = findViewById(R.id.btnSaveCourtInfo);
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
                    Object priceObj = snapshot.child("price").getValue();

                    if (name != null) etCourtName.setText(name);
                    if (address != null) etCourtAddress.setText(address);
                    if (countObj != null) etCourtCount.setText(String.valueOf(countObj));
                    if (priceObj != null) etCourtPrice.setText(String.valueOf(priceObj));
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
                    Toast.makeText(this, "Giá tiền phải là số không âm (>= 0)!", Toast.LENGTH_SHORT).show();
                    return;
                }
                parsedPrice = price;
            } catch (NumberFormatException e) {
                Toast.makeText(this, "Giá tiền phải là chữ số hợp lệ!", Toast.LENGTH_SHORT).show();
                return;
            }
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
        }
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