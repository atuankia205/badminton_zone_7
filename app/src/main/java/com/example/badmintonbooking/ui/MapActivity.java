package com.example.badmintonbooking.ui;

import android.Manifest;
import android.annotation.SuppressLint;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.location.Location;
import android.os.Bundle;
import android.webkit.JavascriptInterface;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;

import com.example.badmintonbooking.R;
import com.example.badmintonbooking.viewmodel.BookingViewModel;
import com.google.android.gms.location.FusedLocationProviderClient;
import com.google.android.gms.location.LocationServices;
import com.google.android.material.bottomnavigation.BottomNavigationView;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.ValueEventListener;

import org.json.JSONArray;
import org.json.JSONObject;

import java.text.DecimalFormat;

public class MapActivity extends AppCompatActivity {

    private WebView mapWebView;
    private FusedLocationProviderClient fusedLocationClient;
    private double currentLat = 21.0538;  // Tọa độ mặc định: Khu vực ĐH Công Nghiệp Hà Nội
    private double currentLng = 105.7354;
    private boolean isMapLoaded = false;
    private String approvedCourtsJson = null;

    @SuppressLint("SetJavaScriptEnabled")
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.fragment_map);

        fusedLocationClient = LocationServices.getFusedLocationProviderClient(this);
        mapWebView = findViewById(R.id.mapWebView);

        if (mapWebView != null) {
            WebSettings webSettings = mapWebView.getSettings();
            webSettings.setJavaScriptEnabled(true);
            webSettings.setDomStorageEnabled(true);
            webSettings.setUserAgentString("Mozilla/5.0 (Linux; Android 10; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/119.0.0.0 Mobile Safari/537.36");

            mapWebView.setWebChromeClient(new WebChromeClient());
            mapWebView.setWebViewClient(new WebViewClient() {
                @Override
                public void onPageFinished(WebView view, String url) {
                    super.onPageFinished(view, url);
                    isMapLoaded = true;
                    // Khi web tải xong, nạp vị trí thực tế của thiết bị
                    requestDeviceLocation();
                }
            });

            mapWebView.addJavascriptInterface(new WebAppInterface(), "Android");
            loadMapHtml();
            loadApprovedCourtsFromFirebase();
        }

        // Nút My Location: bấm để định vị lại GPS máy thực tế
        findViewById(R.id.btnMyLocation).setOnClickListener(v -> requestDeviceLocation());

        // Thanh Bottom Navigation 4 tab
        BottomNavigationView bottomNav = findViewById(R.id.bottomNavigationView);
        if (bottomNav != null) {
            bottomNav.setSelectedItemId(R.id.nav_booking);
            bottomNav.setOnItemSelectedListener(item -> {
                int id = item.getItemId();
                if (id == R.id.nav_home) {
                    startActivity(new Intent(this, MainActivity.class));
                    finish(); overridePendingTransition(0, 0); return true;
                } else if (id == R.id.nav_match) {
                    startActivity(new Intent(this, MatchListActivity.class));
                    finish(); overridePendingTransition(0, 0); return true;
                } else if (id == R.id.nav_profile) {
                    startActivity(new Intent(this, ProfileActivity.class));
                    finish(); overridePendingTransition(0, 0); return true;
                }
                return id == R.id.nav_booking;
            });
        }
    }

    private void requestDeviceLocation() {
        if (ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED &&
                ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this, new String[]{Manifest.permission.ACCESS_FINE_LOCATION}, 101);
            return;
        }

        fusedLocationClient.getLastLocation()
                .addOnSuccessListener(this, location -> {
                    if (location != null) {
                        currentLat = location.getLatitude();
                        currentLng = location.getLongitude();
                    }
                    updateMapWithCourts(currentLat, currentLng);
                })
                .addOnFailureListener(this, e -> updateMapWithCourts(currentLat, currentLng));
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions, @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == 101 && grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
            requestDeviceLocation();
        } else {
            // Dùng vị trí mặc định nếu người dùng từ chối quyền
            updateMapWithCourts(currentLat, currentLng);
        }
    }

    private void updateMapWithCourts(double lat, double lng) {
        if (mapWebView != null && isMapLoaded) {
            if (approvedCourtsJson != null) {
                mapWebView.evaluateJavascript("window.setApprovedCourts && window.setApprovedCourts(" + approvedCourtsJson + ");", null);
            }
            mapWebView.loadUrl("javascript:renderCourtsAroundUser(" + lat + ", " + lng + ");");
        }
    }

    /**
     * Đồng bộ danh sách sân đã duyệt (approvalStatus == APPROVED hoặc sân cũ chưa có trường này)
     * từ Firebase sang bản đồ, ẩn hoàn toàn các sân PENDING / REJECTED.
     */
    private void loadApprovedCourtsFromFirebase() {
        FirebaseDatabase.getInstance(BookingViewModel.DATABASE_URL)
                .getReference("courts")
                .addListenerForSingleValueEvent(new ValueEventListener() {
                    @Override
                    public void onDataChange(@NonNull DataSnapshot snapshot) {
                        if (!snapshot.exists()) return;
                        try {
                            JSONArray arr = new JSONArray();
                            DecimalFormat df = new DecimalFormat("###,###,###");
                            int idx = 0;
                            for (DataSnapshot item : snapshot.getChildren()) {
                                String approvalStatus = item.child("approvalStatus").getValue(String.class);
                                if ("PENDING".equalsIgnoreCase(approvalStatus) || "REJECTED".equalsIgnoreCase(approvalStatus)) {
                                    continue;
                                }

                                String cId = item.getKey();
                                String cName = item.child("courtName").getValue(String.class);
                                if (cId == null || cName == null || cName.trim().isEmpty()) continue;

                                double priceVal = 80000;
                                Object nObj = item.child("normalPrice").getValue();
                                Object pObj = item.child("price").getValue();
                                if (nObj instanceof Number && ((Number) nObj).doubleValue() > 0) {
                                    priceVal = ((Number) nObj).doubleValue();
                                } else if (pObj instanceof Number && ((Number) pObj).doubleValue() > 0) {
                                    priceVal = ((Number) pObj).doubleValue();
                                }

                                double lat = 21.0538 + ((idx % 5) - 2) * 0.004;
                                double lng = 105.7354 + ((idx / 5) - 1) * 0.005;
                                Object latObj = item.child("latitude").getValue();
                                Object lngObj = item.child("longitude").getValue();
                                if (latObj instanceof Number && ((Number) latObj).doubleValue() != 0) {
                                    lat = ((Number) latObj).doubleValue();
                                }
                                if (lngObj instanceof Number && ((Number) lngObj).doubleValue() != 0) {
                                    lng = ((Number) lngObj).doubleValue();
                                }

                                JSONObject obj = new JSONObject();
                                obj.put("id", cId);
                                obj.put("name", cName.trim());
                                obj.put("lat", lat);
                                obj.put("lng", lng);
                                obj.put("price", df.format(priceVal) + "đ / giờ");
                                obj.put("pVal", priceVal);
                                arr.put(obj);
                                idx++;
                            }
                            if (arr.length() > 0) {
                                approvedCourtsJson = arr.toString();
                                updateMapWithCourts(currentLat, currentLng);
                            }
                        } catch (Exception ignored) {}
                    }

                    @Override
                    public void onCancelled(@NonNull DatabaseError error) {}
                });
    }

    private void loadMapHtml() {
        String html = "<!DOCTYPE html>" +
                "<html><head>" +
                "<meta charset='utf-8' />" +
                "<meta name='viewport' content='width=device-width, initial-scale=1.0, maximum-scale=1.0, user-scalable=no' />" +
                "<link rel='stylesheet' href='https://unpkg.com/leaflet@1.9.4/dist/leaflet.css' />" +
                "<script src='https://unpkg.com/leaflet@1.9.4/dist/leaflet.js'></script>" +
                "<style>" +
                "  * { box-sizing: border-box; }" +
                "  html, body, #map { margin: 0; padding: 0; width: 100%; height: 100vh; overflow: hidden; background: #e5e7eb; }" +
                // CHUYỂN NÚT ZOOM SANG GÓC DƯỚI BÊN TRÁI (CÁCH ĐÁY 75PX TRÁNH BOTTOM NAV)
                "  .leaflet-bottom.leaflet-left { margin-bottom: 75px; margin-left: 14px; }" +
                "  .court-popup { font-family: sans-serif; min-width: 175px; text-align: left; }" +
                "  .court-title { font-size: 15px; font-weight: bold; color: #0f172a; margin-bottom: 3px; }" +
                "  .court-dist { font-size: 12px; color: #0284c7; font-weight: bold; margin-bottom: 3px; }" +
                "  .court-price { font-size: 13px; color: #059669; font-weight: bold; margin-bottom: 8px; }" +
                "  .btn-book { background: #059669; color: #fff; border: none; padding: 8px 12px; border-radius: 8px; width: 100%; font-weight: bold; font-size: 13px; cursor: pointer; }" +
                "</style></head><body>" +
                "<div id='map'></div>" +
                "<script>" +
                "  var map;" +
                "  var markersLayer;" +
                // TỌA ĐỘ MẶC ĐỊNH FALLBACK (ĐH CÔNG NGHIỆP HÀ NỘI / LAI XÁ) KHI CHƯA CÓ GPS
                "  var userLat = 21.0538;" +
                "  var userLng = 105.7354;" +
                "" +
                "  var courts = [" +
                "    { id: 'court_01', name: 'Sân Cầu Lông TTBC Lai Xá', lat: 21.0560, lng: 105.7280, price: '80.000đ / giờ', pVal: 80000 }," +
                "    { id: 'court_02', name: 'Sân Cầu Lông ĐH Công Nghiệp', lat: 21.0538, lng: 105.7354, price: '80.000đ / giờ', pVal: 70000 }," +
                "    { id: 'court_03', name: 'Sân Cầu Lông Tây Tựu', lat: 21.0610, lng: 105.7250, price: '80.000đ / giờ', pVal: 80000 }," +
                "    { id: 'court_04', name: 'Sân Cầu Lông Phúc Diễn', lat: 21.0470, lng: 105.7500, price: '85.000đ / giờ', pVal: 85000 }," +
                "    { id: 'court_05', name: 'Sân Cầu Lông Thành Công', lat: 21.0510, lng: 105.7420, price: '80.000đ / giờ', pVal: 80000 }," +
                "    { id: 'court_06', name: 'Sân Cầu Lông Star Arena', lat: 21.0420, lng: 105.7650, price: '80.000đ / giờ', pVal: 80000 }" +
                "  ];" +
                "" +
                "  function calcDistanceKm(lat1, lon1, lat2, lon2) {" +
                "    var R = 6371;" +
                "    var dLat = (lat2 - lat1) * Math.PI / 180;" +
                "    var dLon = (lon2 - lon1) * Math.PI / 180;" +
                "    var a = Math.sin(dLat / 2) * Math.sin(dLat / 2) +" +
                "      Math.cos(lat1 * Math.PI / 180) * Math.cos(lat2 * Math.PI / 180) *" +
                "      Math.sin(dLon / 2) * Math.sin(dLon / 2);" +
                "    return R * 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));" +
                "  }" +
                "" +
                "  function formatDistance(km) {" +
                "    if (km < 1) return 'Cách bạn ' + Math.round(km * 1000) + 'm';" +
                "    return 'Cách bạn ' + km.toFixed(1) + ' km';" +
                "  }" +
                "" +
                "  window.onload = function() {" +
                "    map = L.map('map', { zoomControl: false }).setView([userLat, userLng], 14);" +
                "    L.control.zoom({ position: 'bottomleft' }).addTo(map);" +
                "    L.tileLayer('https://mt1.google.com/vt/lyrs=m&hl=vi&x={x}&y={y}&z={z}', { maxZoom: 20 }).addTo(map);" +
                "    markersLayer = L.layerGroup().addTo(map);" +
                "    renderCourtsAroundUser(userLat, userLng);" +
                "  };" +
                "" +
                "  function renderCourtsAroundUser(lat, lng) {" +
                "    if (typeof lat === 'number' && typeof lng === 'number' && isFinite(lat) && isFinite(lng) && (lat !== 0 || lng !== 0)) {" +
                "      userLat = lat;" +
                "      userLng = lng;" +
                "    }" +
                "    if (!map || !markersLayer) return;" +
                "    map.setView([userLat, userLng], 14);" +
                "    markersLayer.clearLayers();" +
                "" +
                // Chấm đỏ vị trí GPS hiện tại của người dùng
                "    L.circleMarker([userLat, userLng], {" +
                "      radius: 9, color: '#ffffff', weight: 2, fillColor: '#ef4444', fillOpacity: 1.0" +
                "    }).addTo(markersLayer).bindPopup('<b>📍 Vị trí hiện tại của bạn</b>');" +
                "" +
                // Tính khoảng cách GPS thực tế và sắp xếp sân gần nhất lên trước
                "    var sortedCourts = courts.map(function(c) {" +
                "      var km = calcDistanceKm(userLat, userLng, c.lat, c.lng);" +
                "      return { id: c.id, name: c.name, lat: c.lat, lng: c.lng, price: c.price, pVal: c.pVal, km: km };" +
                "    }).sort(function(a, b) { return a.km - b.km; });" +
                "" +
                "    sortedCourts.forEach(function(c) {" +
                "      var distLabel = formatDistance(c.km);" +
                "      var popup = '<div class=\"court-popup\">' +" +
                "        '<div class=\"court-title\">' + c.name + '</div>' +" +
                "        '<div class=\"court-dist\">' + distLabel + '</div>' +" +
                "        '<div class=\"court-price\">' + c.price + '</div>' +" +
                "        '<button class=\"btn-book\" onclick=\"Android.openCourt(\\'' + c.id + '\\', \\'' + c.name + '\\', ' + c.pVal + ')\">ĐẶT SÂN NGAY</button>' +" +
                "      '</div>';" +
                "      L.marker([c.lat, c.lng]).addTo(markersLayer).bindPopup(popup);" +
                "    });" +
                "  }" +
                "" +
                "  function setApprovedCourts(list) {" +
                "    if (Array.isArray(list) && list.length > 0) {" +
                "      courts = list;" +
                "    }" +
                "  }" +
                "" +
                "  function renderRealCourts() {" +
                "    renderCourtsAroundUser(userLat, userLng);" +
                "  }" +
                "" +
                "  function focusLocation(lat, lng) {" +
                "    renderCourtsAroundUser(lat, lng);" +
                "  }" +
                "</script></body></html>";

        mapWebView.loadDataWithBaseURL("https://google.com", html, "text/html", "UTF-8", null);
    }

    public class WebAppInterface {
        @JavascriptInterface
        public void openCourt(String courtId, String courtName, double price) {
            Intent intent = new Intent(MapActivity.this, CourtDetailActivity.class);
            intent.putExtra("COURT_ID", courtId);
            intent.putExtra("COURT_NAME", courtName);
            intent.putExtra("COURT_PRICE", price);
            startActivity(intent);
        }
    }
}