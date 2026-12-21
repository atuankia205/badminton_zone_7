package com.example.badmintonbooking.ui;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.badmintonbooking.R;
import com.example.badmintonbooking.adapter.CourtAdapter;
import com.example.badmintonbooking.model.Court;
import com.example.badmintonbooking.service.MyFirebaseMessagingService;
import com.google.android.material.bottomnavigation.BottomNavigationView;
import com.google.android.material.tabs.TabLayout;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.ValueEventListener;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

public class MainActivity extends AppCompatActivity {

    private RecyclerView rvCourts;
    private CourtAdapter courtAdapter;
    private final List<Court> allCourtsList = new ArrayList<>();
    private final List<Court> courtList = new ArrayList<>();
    private DatabaseReference courtsRef;

    // Thành phần tìm kiếm & lọc
    private LinearLayout layoutSearchBar, layoutActiveFilter;
    private EditText etSearchCourt;
    private TextView tvActiveFilter;

    private String searchQuery = "";
    private String filterKeyword = "";
    private String filterDate = "";
    private String filterCriteria = FilterActivity.CRITERIA_ALL;
    private String filterCriteriaLabel = "Tất cả sân";
    private int selectedTabIndex = 0;

    private final ActivityResultLauncher<String> notificationPermissionLauncher = registerForActivityResult(
            new ActivityResultContracts.RequestPermission(),
            isGranted -> {
                if (isGranted) {
                    MyFirebaseMessagingService.syncCurrentUserFcmToken();
                }
            }
    );

    private final ActivityResultLauncher<Intent> filterLauncher = registerForActivityResult(
            new ActivityResultContracts.StartActivityForResult(),
            result -> {
                if (result.getResultCode() == RESULT_OK && result.getData() != null) {
                    Intent data = result.getData();
                    filterKeyword = data.getStringExtra(FilterActivity.EXTRA_KEYWORD);
                    if (filterKeyword == null) filterKeyword = "";
                    filterDate = data.getStringExtra(FilterActivity.EXTRA_DATE);
                    if (filterDate == null) filterDate = "";
                    filterCriteria = data.getStringExtra(FilterActivity.EXTRA_CRITERIA);
                    if (filterCriteria == null) filterCriteria = FilterActivity.CRITERIA_ALL;
                    filterCriteriaLabel = data.getStringExtra(FilterActivity.EXTRA_CRITERIA_LABEL);
                    if (filterCriteriaLabel == null) filterCriteriaLabel = "Tất cả sân";

                    updateActiveFilterBanner();
                    applyFiltersAndSort();
                    Toast.makeText(this, "Tìm thấy " + courtList.size() + " cụm sân phù hợp", Toast.LENGTH_SHORT).show();
                }
            }
    );

    @Override
    protected void onResume() {
        super.onResume();
        BottomNavigationView bottomNav = findViewById(R.id.bottomNavigation);
        if (bottomNav != null) {
            bottomNav.setSelectedItemId(R.id.nav_home);
        }
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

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

        // 1. Xin quyền thông báo đẩy trên Android 13+ (API 33+) & đồng bộ FCM token cho user đang đăng nhập
        requestNotificationPermissionIfNeeded();
        MyFirebaseMessagingService.syncCurrentUserFcmToken();

        // 2. Ánh xạ RecyclerView
        rvCourts = findViewById(R.id.rvCourts);
        rvCourts.setHasFixedSize(true);
        rvCourts.setLayoutManager(new LinearLayoutManager(this));

        courtAdapter = new CourtAdapter(this, courtList);
        rvCourts.setAdapter(courtAdapter);

        // 2. Gắn sự kiện cho Header: Bộ lọc (ivMenu), Tìm kiếm (ivSearch), Hồ sơ (ivProfile), Tab phân loại
        setupHeaderAndFilters();

        // 3. Kết nối Firebase
        courtsRef = FirebaseDatabase.getInstance("https://badminton-booking-9e3a2-default-rtdb.asia-southeast1.firebasedatabase.app/")
                .getReference("courts");
        loadCourtsFromFirebase();

        // 4. Thanh Bottom Navigation
        BottomNavigationView bottomNavigationView = findViewById(R.id.bottomNavigation);
        bottomNavigationView.setOnItemSelectedListener(item -> {
            int itemId = item.getItemId();

            if (itemId == R.id.nav_home) {
                return true;
            } else if (itemId == R.id.nav_booking) {
                Intent intent = new Intent(MainActivity.this, MapActivity.class);
                startActivity(intent);
                overridePendingTransition(0, 0);
                return true;
            } else if (itemId == R.id.nav_match) {
                Intent intent = new Intent(MainActivity.this, MatchListActivity.class);
                startActivity(intent);
                overridePendingTransition(0, 0);
                return true;
            } else if (itemId == R.id.nav_profile) {
                Intent intent = new Intent(MainActivity.this, ProfileActivity.class);
                startActivity(intent);
                overridePendingTransition(0, 0);
                return true;
            }
            return false;
        });
    }

    private void requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                    != PackageManager.PERMISSION_GRANTED) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS);
            }
        }
    }

    private void setupHeaderAndFilters() {
        ImageView ivMenu = findViewById(R.id.ivMenu);
        ImageView ivSearch = findViewById(R.id.ivSearch);
        ImageView ivProfile = findViewById(R.id.ivProfile);
        layoutSearchBar = findViewById(R.id.layoutSearchBar);
        etSearchCourt = findViewById(R.id.etSearchCourt);
        ImageView ivClearSearch = findViewById(R.id.ivClearSearch);
        layoutActiveFilter = findViewById(R.id.layoutActiveFilter);
        tvActiveFilter = findViewById(R.id.tvActiveFilter);
        TextView tvClearFilter = findViewById(R.id.tvClearFilter);
        TabLayout tabCategories = findViewById(R.id.tabCategories);

        // Nút Bộ lọc (góc trái header) -> mở FilterActivity và nhận kết quả lọc thật
        if (ivMenu != null) {
            ivMenu.setOnClickListener(v -> {
                Intent intent = new Intent(MainActivity.this, FilterActivity.class);
                intent.putExtra(FilterActivity.EXTRA_KEYWORD, filterKeyword);
                intent.putExtra(FilterActivity.EXTRA_DATE, filterDate);
                intent.putExtra(FilterActivity.EXTRA_CRITERIA, filterCriteria);
                filterLauncher.launch(intent);
            });
        }

        // Nút Tìm kiếm -> ẩn/hiện thanh tìm kiếm nhanh trên header
        if (ivSearch != null && layoutSearchBar != null) {
            ivSearch.setOnClickListener(v -> {
                if (layoutSearchBar.getVisibility() == View.VISIBLE) {
                    layoutSearchBar.setVisibility(View.GONE);
                    if (etSearchCourt != null && !searchQuery.isEmpty()) {
                        etSearchCourt.setText("");
                    }
                } else {
                    layoutSearchBar.setVisibility(View.VISIBLE);
                    if (etSearchCourt != null) etSearchCourt.requestFocus();
                }
            });
        }

        if (etSearchCourt != null) {
            etSearchCourt.addTextChangedListener(new TextWatcher() {
                @Override
                public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

                @Override
                public void onTextChanged(CharSequence s, int start, int before, int count) {
                    searchQuery = s != null ? s.toString().trim() : "";
                    applyFiltersAndSort();
                }

                @Override
                public void afterTextChanged(Editable s) {}
            });
        }

        if (ivClearSearch != null) {
            ivClearSearch.setOnClickListener(v -> {
                if (etSearchCourt != null) etSearchCourt.setText("");
                if (layoutSearchBar != null) layoutSearchBar.setVisibility(View.GONE);
            });
        }

        // Nút Hồ sơ góc phải header -> mở ProfileActivity
        if (ivProfile != null) {
            ivProfile.setOnClickListener(v -> {
                startActivity(new Intent(MainActivity.this, ProfileActivity.class));
                overridePendingTransition(0, 0);
            });
        }

        // Xóa bộ lọc từ FilterActivity
        if (tvClearFilter != null) {
            tvClearFilter.setOnClickListener(v -> {
                filterKeyword = "";
                filterDate = "";
                filterCriteria = FilterActivity.CRITERIA_ALL;
                filterCriteriaLabel = "Tất cả sân";
                updateActiveFilterBanner();
                applyFiltersAndSort();
            });
        }

        // Tab phân loại sân: Tất cả sân | Gần tôi | Khuyến mãi | Sân thảm VIP
        if (tabCategories != null) {
            tabCategories.addOnTabSelectedListener(new TabLayout.OnTabSelectedListener() {
                @Override
                public void onTabSelected(TabLayout.Tab tab) {
                    selectedTabIndex = tab.getPosition();
                    applyFiltersAndSort();
                }

                @Override
                public void onTabUnselected(TabLayout.Tab tab) {}

                @Override
                public void onTabReselected(TabLayout.Tab tab) {
                    selectedTabIndex = tab.getPosition();
                    applyFiltersAndSort();
                }
            });
        }
    }

    private void updateActiveFilterBanner() {
        if (layoutActiveFilter == null || tvActiveFilter == null) return;
        boolean hasFilter = !filterKeyword.isEmpty()
                || !filterDate.isEmpty()
                || !FilterActivity.CRITERIA_ALL.equals(filterCriteria);

        if (!hasFilter) {
            layoutActiveFilter.setVisibility(View.GONE);
            return;
        }

        StringBuilder sb = new StringBuilder("Bộ lọc: ");
        List<String> parts = new ArrayList<>();
        if (!filterKeyword.isEmpty()) parts.add("\"" + filterKeyword + "\"");
        if (!FilterActivity.CRITERIA_ALL.equals(filterCriteria)) parts.add(filterCriteriaLabel);
        if (!filterDate.isEmpty()) parts.add("Ngày " + filterDate);

        for (int i = 0; i < parts.size(); i++) {
            if (i > 0) sb.append(" • ");
            sb.append(parts.get(i));
        }

        tvActiveFilter.setText(sb.toString());
        layoutActiveFilter.setVisibility(View.VISIBLE);
    }

    private void loadCourtsFromFirebase() {
        courtsRef.addValueEventListener(new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                allCourtsList.clear();
                for (DataSnapshot dataSnapshot : snapshot.getChildren()) {
                    // Ẩn cụm sân đang chờ Admin duyệt hoặc bị từ chối (sân cũ không có trường này mặc định hiển thị)
                    String approvalStatus = dataSnapshot.child("approvalStatus").getValue(String.class);
                    if ("PENDING".equalsIgnoreCase(approvalStatus) || "REJECTED".equalsIgnoreCase(approvalStatus)) {
                        continue;
                    }
                    Court court = dataSnapshot.getValue(Court.class);
                    if (court != null) {
                        if (court.getCourtId() == null || court.getCourtId().isEmpty()) {
                            court.setCourtId(dataSnapshot.getKey());
                        }
                        allCourtsList.add(court);
                    }
                }
                applyFiltersAndSort();
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                Toast.makeText(MainActivity.this, "Lỗi tải dữ liệu!", Toast.LENGTH_SHORT).show();
            }
        });
    }

    private void applyFiltersAndSort() {
        List<Court> filtered = new ArrayList<>();
        String qSearch = searchQuery.toLowerCase(Locale.ROOT);
        String qFilter = filterKeyword.toLowerCase(Locale.ROOT);

        for (Court c : allCourtsList) {
            String name = c.getCourtName() != null ? c.getCourtName().toLowerCase(Locale.ROOT) : "";
            String addr = c.getAddress() != null ? c.getAddress().toLowerCase(Locale.ROOT) : "";

            // 1. Lọc theo thanh tìm kiếm nhanh
            if (!qSearch.isEmpty() && !name.contains(qSearch) && !addr.contains(qSearch)) {
                continue;
            }

            // 2. Lọc theo khu vực/từ khóa từ FilterActivity
            if (!qFilter.isEmpty() && !name.contains(qFilter) && !addr.contains(qFilter)) {
                continue;
            }

            // 3. Lọc theo tiêu chí giá / đánh giá từ FilterActivity
            if (FilterActivity.CRITERIA_PRICE_LOW.equals(filterCriteria) && c.getPrice() >= 80000) {
                continue;
            } else if (FilterActivity.CRITERIA_PRICE_MID.equals(filterCriteria)
                    && (c.getPrice() < 80000 || c.getPrice() > 100000)) {
                continue;
            } else if (FilterActivity.CRITERIA_PRICE_HIGH.equals(filterCriteria) && c.getPrice() <= 100000) {
                continue;
            } else if (FilterActivity.CRITERIA_HIGH_RATING.equals(filterCriteria) && c.getRating() < 4.5) {
                continue;
            }

            // 4. Lọc theo tabCategories
            if (selectedTabIndex == 1) {
                // "Gần tôi": ưu tiên sân khu vực Bắc Từ Liêm / Cầu Diễn / Lai Xá / Tây Tựu / Công Nghiệp / Phúc Diễn / Cầu Giấy
                boolean isNearby = name.contains("công nghiệp") || name.contains("lai xá")
                        || name.contains("tây tựu") || name.contains("phúc diễn")
                        || name.contains("cầu giấy") || addr.contains("bắc từ liêm")
                        || addr.contains("cầu diễn") || addr.contains("cầu giấy")
                        || addr.contains("hồ tùng mậu");
                if (!isNearby) continue;
            } else if (selectedTabIndex == 2) {
                // "Khuyến mãi": sân giá tốt <= 85.000đ
                if (c.getPrice() > 85000) continue;
            } else if (selectedTabIndex == 3) {
                // "Sân thảm VIP": sân đánh giá cao >= 4.5 sao
                if (c.getRating() < 4.5) continue;
            }

            filtered.add(c);
        }

        // Sắp xếp kết quả theo tab hoặc tiêu chí FilterActivity
        if (FilterActivity.CRITERIA_SORT_PRICE_ASC.equals(filterCriteria) || selectedTabIndex == 2) {
            Collections.sort(filtered, Comparator.comparingDouble(Court::getPrice));
        } else if (FilterActivity.CRITERIA_HIGH_RATING.equals(filterCriteria) || selectedTabIndex == 3) {
            Collections.sort(filtered, (a, b) -> Double.compare(b.getRating(), a.getRating()));
        }

        courtList.clear();
        courtList.addAll(filtered);
        courtAdapter.notifyDataSetChanged();
    }
}