package com.example.badmintonbooking.ui;

import android.app.DatePickerDialog;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.RadioGroup;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.example.badmintonbooking.R;

import java.util.Calendar;

public class FilterActivity extends AppCompatActivity {

    public static final String EXTRA_KEYWORD = "FILTER_KEYWORD";
    public static final String EXTRA_DATE = "FILTER_DATE";
    public static final String EXTRA_CRITERIA = "FILTER_CRITERIA";
    public static final String EXTRA_CRITERIA_LABEL = "FILTER_CRITERIA_LABEL";

    public static final String CRITERIA_ALL = "ALL";
    public static final String CRITERIA_PRICE_LOW = "PRICE_UNDER_80K";
    public static final String CRITERIA_PRICE_MID = "PRICE_80K_100K";
    public static final String CRITERIA_PRICE_HIGH = "PRICE_OVER_100K";
    public static final String CRITERIA_HIGH_RATING = "RATING_4_5_PLUS";
    public static final String CRITERIA_SORT_PRICE_ASC = "SORT_PRICE_ASC";

    private Button btnBack;
    private Button btnChonNgay;
    private Button btnApDung;
    private Button btnResetFilter;
    private EditText etFilterKeyword;
    private RadioGroup radioStatus;

    private String selectedDate = "";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_filter);

        View root = findViewById(R.id.layoutFilterRoot);
        if (root != null) {
            final int baseTop = root.getPaddingTop();
            ViewCompat.setOnApplyWindowInsetsListener(root, (v, insets) -> {
                Insets statusBars = insets.getInsets(WindowInsetsCompat.Type.statusBars());
                v.setPadding(v.getPaddingLeft(), baseTop + statusBars.top, v.getPaddingRight(), v.getPaddingBottom());
                return insets;
            });
        }

        btnBack = findViewById(R.id.btnBack);
        btnChonNgay = findViewById(R.id.btnChonNgay);
        btnApDung = findViewById(R.id.btnApDung);
        btnResetFilter = findViewById(R.id.btnResetFilter);
        etFilterKeyword = findViewById(R.id.etFilterKeyword);
        radioStatus = findViewById(R.id.radioStatus);

        // Khôi phục giá trị bộ lọc đang dùng (nếu có)
        String initKeyword = getIntent().getStringExtra(EXTRA_KEYWORD);
        if (initKeyword != null && etFilterKeyword != null) {
            etFilterKeyword.setText(initKeyword);
        }
        String initDate = getIntent().getStringExtra(EXTRA_DATE);
        if (initDate != null && !initDate.isEmpty()) {
            selectedDate = initDate;
            btnChonNgay.setText("📅  " + selectedDate);
        }
        String initCriteria = getIntent().getStringExtra(EXTRA_CRITERIA);
        if (CRITERIA_PRICE_LOW.equals(initCriteria)) {
            radioStatus.check(R.id.radioPending);
        } else if (CRITERIA_PRICE_MID.equals(initCriteria)) {
            radioStatus.check(R.id.radioConfirmed);
        } else if (CRITERIA_PRICE_HIGH.equals(initCriteria)) {
            radioStatus.check(R.id.radioPlaying);
        } else if (CRITERIA_HIGH_RATING.equals(initCriteria)) {
            radioStatus.check(R.id.radioCompleted);
        } else if (CRITERIA_SORT_PRICE_ASC.equals(initCriteria)) {
            radioStatus.check(R.id.radioCancelled);
        } else {
            radioStatus.check(R.id.radioAll);
        }

        btnBack.setOnClickListener(v -> finish());
        btnChonNgay.setOnClickListener(v -> showDatePicker());

        btnApDung.setOnClickListener(v -> {
            int checkedId = radioStatus.getCheckedRadioButtonId();
            String criteria;
            String label;

            if (checkedId == R.id.radioPending) {
                criteria = CRITERIA_PRICE_LOW;
                label = "Giá dưới 80.000đ";
            } else if (checkedId == R.id.radioConfirmed) {
                criteria = CRITERIA_PRICE_MID;
                label = "Giá 80k - 100k";
            } else if (checkedId == R.id.radioPlaying) {
                criteria = CRITERIA_PRICE_HIGH;
                label = "Giá trên 100.000đ";
            } else if (checkedId == R.id.radioCompleted) {
                criteria = CRITERIA_HIGH_RATING;
                label = "Đánh giá ≥ 4.5★";
            } else if (checkedId == R.id.radioCancelled) {
                criteria = CRITERIA_SORT_PRICE_ASC;
                label = "Giá thấp → cao";
            } else {
                criteria = CRITERIA_ALL;
                label = "Tất cả sân";
            }

            String keyword = etFilterKeyword != null ? etFilterKeyword.getText().toString().trim() : "";

            Intent resultIntent = new Intent();
            resultIntent.putExtra(EXTRA_KEYWORD, keyword);
            resultIntent.putExtra(EXTRA_DATE, selectedDate);
            resultIntent.putExtra(EXTRA_CRITERIA, criteria);
            resultIntent.putExtra(EXTRA_CRITERIA_LABEL, label);
            setResult(RESULT_OK, resultIntent);
            finish();
        });

        if (btnResetFilter != null) {
            btnResetFilter.setOnClickListener(v -> {
                Intent resultIntent = new Intent();
                resultIntent.putExtra(EXTRA_KEYWORD, "");
                resultIntent.putExtra(EXTRA_DATE, "");
                resultIntent.putExtra(EXTRA_CRITERIA, CRITERIA_ALL);
                resultIntent.putExtra(EXTRA_CRITERIA_LABEL, "Tất cả sân");
                setResult(RESULT_OK, resultIntent);
                finish();
            });
        }
    }

    private void showDatePicker() {
        Calendar calendar = Calendar.getInstance();
        int year = calendar.get(Calendar.YEAR);
        int month = calendar.get(Calendar.MONTH);
        int day = calendar.get(Calendar.DAY_OF_MONTH);

        DatePickerDialog dialog = new DatePickerDialog(
                this,
                (view, selectedYear, selectedMonth, selectedDay) -> {
                    selectedDate = selectedDay + "/" + (selectedMonth + 1) + "/" + selectedYear;
                    btnChonNgay.setText("📅  " + selectedDate);
                },
                year,
                month,
                day
        );
        dialog.show();
    }
}