package com.example.badmintonbooking.ui;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.text.InputType;
import android.view.Gravity;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.core.content.ContextCompat;

import com.example.badmintonbooking.R;
import com.example.badmintonbooking.viewmodel.BookingViewModel;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;

import java.util.HashMap;
import java.util.Map;

/**
 * Hộp thoại gửi báo cáo vi phạm dùng chung cho Bài đăng ghép sân ("POST") và Cụm sân ("COURT").
 * Lưu trực tiếp lên Firebase node: violationReports/{reportId} với status = "PENDING".
 */
public final class ViolationReportDialogHelper {

    public static final String TARGET_TYPE_POST = "POST";
    public static final String TARGET_TYPE_COURT = "COURT";

    private ViolationReportDialogHelper() {}

    public static void show(Context context, String targetType, String targetId, String targetName) {
        FirebaseUser currentUser = FirebaseAuth.getInstance().getCurrentUser();
        if (currentUser == null) {
            Toast.makeText(context, "Vui lòng đăng nhập để gửi báo cáo vi phạm!", Toast.LENGTH_SHORT).show();
            return;
        }

        float density = context.getResources().getDisplayMetrics().density;
        int padH = (int) (20 * density);
        int padV = (int) (10 * density);
        int fieldPad = (int) (12 * density);

        ScrollView scrollView = new ScrollView(context);
        LinearLayout container = new LinearLayout(context);
        container.setOrientation(LinearLayout.VERTICAL);
        container.setPadding(padH, padV, padH, padV);
        scrollView.addView(container);

        TextView tvTarget = new TextView(context);
        String prefix = TARGET_TYPE_COURT.equals(targetType) ? "Cụm sân: " : "Bài đăng: ";
        tvTarget.setText(prefix + (targetName != null ? targetName : targetId));
        tvTarget.setTextColor(Color.parseColor("#0F172A"));
        tvTarget.setTextSize(14);
        tvTarget.setTypeface(null, android.graphics.Typeface.BOLD);
        container.addView(tvTarget);

        TextView tvReasonLabel = new TextView(context);
        tvReasonLabel.setText("Chọn lý do vi phạm:");
        tvReasonLabel.setTextColor(Color.parseColor("#475569"));
        tvReasonLabel.setTextSize(13);
        LinearLayout.LayoutParams lblParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lblParams.topMargin = (int) (12 * density);
        lblParams.bottomMargin = (int) (4 * density);
        tvReasonLabel.setLayoutParams(lblParams);
        container.addView(tvReasonLabel);

        String[] reasons = TARGET_TYPE_COURT.equals(targetType)
                ? new String[]{
                        "Thông tin sân hoặc giá thuê không đúng thực tế",
                        "Chất lượng sân / ánh sáng kém",
                        "Thái độ phục vụ không phù hợp",
                        "Nghi ngờ lừa đảo / đặt cọc bất thường",
                        "Lý do khác"
                }
                : new String[]{
                        "Thông tin kèo sai sự thật",
                        "Ngôn từ không phù hợp / xúc phạm",
                        "Hủy kèo đột ngột / bom kèo",
                        "Spam hoặc quảng cáo",
                        "Lý do khác"
                };

        RadioGroup radioGroup = new RadioGroup(context);
        radioGroup.setOrientation(RadioGroup.VERTICAL);
        ColorStateList brandTint = ColorStateList.valueOf(ContextCompat.getColor(context, R.color.brand_primary));

        for (int i = 0; i < reasons.length; i++) {
            RadioButton rb = new RadioButton(context);
            rb.setId(1000 + i);
            rb.setText(reasons[i]);
            rb.setTextColor(Color.parseColor("#0F172A"));
            rb.setTextSize(14);
            rb.setButtonTintList(brandTint);
            radioGroup.addView(rb);
        }
        radioGroup.check(1000);
        container.addView(radioGroup);

        EditText etDescription = new EditText(context);
        etDescription.setHint("Mô tả chi tiết nội dung vi phạm...");
        etDescription.setTextColor(Color.parseColor("#0F172A"));
        etDescription.setHintTextColor(Color.parseColor("#64748B"));
        etDescription.setTextSize(14);
        etDescription.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        etDescription.setMinLines(3);
        etDescription.setGravity(Gravity.TOP | Gravity.START);
        etDescription.setBackgroundResource(R.drawable.bg_input_field);
        etDescription.setPadding(fieldPad, fieldPad, fieldPad, fieldPad);
        LinearLayout.LayoutParams descParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        descParams.topMargin = (int) (12 * density);
        etDescription.setLayoutParams(descParams);
        container.addView(etDescription);

        AlertDialog dialog = new AlertDialog.Builder(context)
                .setTitle("Báo cáo vi phạm")
                .setView(scrollView)
                .setPositiveButton("Gửi báo cáo", null)
                .setNegativeButton("Hủy", null)
                .create();

        dialog.setOnShowListener(d -> {
            Button btnSend = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
            btnSend.setOnClickListener(v -> {
                int checkedId = radioGroup.getCheckedRadioButtonId();
                int idx = checkedId - 1000;
                String selectedReason = (idx >= 0 && idx < reasons.length) ? reasons[idx] : reasons[0];
                String description = etDescription.getText().toString().trim();

                if ("Lý do khác".equals(selectedReason) && description.isEmpty()) {
                    Toast.makeText(context, "Vui lòng nhập mô tả chi tiết cho lý do vi phạm!", Toast.LENGTH_SHORT).show();
                    return;
                }

                btnSend.setEnabled(false);
                btnSend.setText("Đang gửi...");

                DatabaseReference reportsRef = FirebaseDatabase.getInstance(BookingViewModel.DATABASE_URL)
                        .getReference("violationReports");
                String reportId = reportsRef.push().getKey();
                if (reportId == null) {
                    btnSend.setEnabled(true);
                    btnSend.setText("Gửi báo cáo");
                    Toast.makeText(context, "Không tạo được mã báo cáo!", Toast.LENGTH_SHORT).show();
                    return;
                }

                Map<String, Object> reportMap = new HashMap<>();
                reportMap.put("reportId", reportId);
                reportMap.put("reporterId", currentUser.getUid());
                reportMap.put("reporterEmail", currentUser.getEmail() != null ? currentUser.getEmail() : "");
                reportMap.put("targetType", targetType);
                reportMap.put("targetId", targetId != null ? targetId : "");
                reportMap.put("targetName", targetName != null ? targetName : "");
                reportMap.put("reason", selectedReason);
                reportMap.put("description", description);
                reportMap.put("status", "PENDING");
                reportMap.put("createdAt", System.currentTimeMillis());

                reportsRef.child(reportId).setValue(reportMap)
                        .addOnSuccessListener(aVoid -> {
                            Toast.makeText(context,
                                    "Đã gửi báo cáo vi phạm! Quản trị viên sẽ sớm kiểm tra.",
                                    Toast.LENGTH_LONG).show();
                            dialog.dismiss();
                        })
                        .addOnFailureListener(e -> {
                            btnSend.setEnabled(true);
                            btnSend.setText("Gửi báo cáo");
                            Toast.makeText(context,
                                    "Lỗi gửi báo cáo: " + e.getMessage(),
                                    Toast.LENGTH_LONG).show();
                        });
            });
        });

        dialog.show();
    }
}
