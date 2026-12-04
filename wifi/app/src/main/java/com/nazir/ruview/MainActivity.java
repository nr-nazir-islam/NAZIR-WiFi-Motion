package com.nazir.ruview;

import android.Manifest;
import android.app.Activity;
import android.os.Bundle;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.wifi.WifiInfo;
import android.net.wifi.WifiManager;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.json.JSONArray;
import org.json.JSONObject;

public class MainActivity extends Activity {
    private static final int REQ_PERMS = 77;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private WifiManager wifiManager;
    private ConnectivityManager connectivityManager;
    private TextView rssiText, linkText, networkText, latencyText, zoneText, hintText;
    private RoomMapView roomMap;
    private Button sampleButton, routerButton, clearButton;
    private SharedPreferences prefs;
    private int selectedZone = 0;
    private boolean placingRouter = false;
    private int currentRssi = -127;
    private int currentLink = -1;
    private String currentNetwork = "Checking…";
    private long lastLatency = -1;
    private boolean latencyBusy = false;

    private final Runnable ticker = new Runnable() {
        @Override public void run() {
            refreshWifi();
            handler.postDelayed(this, 3000);
        }
    };

    @Override public void onCreate(Bundle saved) {
        super.onCreate(saved);
        wifiManager = (WifiManager)getApplicationContext().getSystemService(Context.WIFI_SERVICE);
        connectivityManager = (ConnectivityManager)getSystemService(Context.CONNECTIVITY_SERVICE);
        prefs = getSharedPreferences("ruview_room", MODE_PRIVATE);
        buildUi();
        loadMapData();
        requestNeededPermissions();
        handler.post(ticker);
    }

    private int dp(float v) { return (int)(v * getResources().getDisplayMetrics().density + 0.5f); }

    private TextView text(String value, int size, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(value); t.setTextSize(size); t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        return t;
    }

    private LinearLayout vertical() {
        LinearLayout l = new LinearLayout(this); l.setOrientation(LinearLayout.VERTICAL);
        l.setPadding(dp(16), dp(12), dp(16), dp(16)); return l;
    }

    private void buildUi() {
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(Color.rgb(7, 21, 34));
        LinearLayout page = vertical();
        TextView title = text("NR RuView", 27, Color.WHITE, true);
        page.addView(title);
        TextView subtitle = text("ROOM WI-FI DIAGNOSTICS  •  ANDROID", 11, Color.rgb(80,190,185), true);
        page.addView(subtitle);
        TextView intro = text("ঘরের বিভিন্ন জায়গায় গিয়ে মাপ নাও, তারপর সিগন্যাল ম্যাপে তুলনা করো।", 13, Color.rgb(190,205,218), false);
        LinearLayout.LayoutParams ip = new LinearLayout.LayoutParams(-1, -2); ip.topMargin = dp(8); ip.bottomMargin = dp(14);
        page.addView(intro, ip);

        LinearLayout metrics = new LinearLayout(this);
        metrics.setOrientation(LinearLayout.VERTICAL);
        metrics.setBackground(roundBg(Color.rgb(17,39,57), dp(14)));
        metrics.setPadding(dp(14), dp(12), dp(14), dp(12));
        rssiText = text("Wi-Fi signal: -- dBm", 20, Color.WHITE, true);
        linkText = text("Link speed: --", 14, Color.rgb(190,205,218), false);
        networkText = text("Network: checking…", 14, Color.rgb(190,205,218), false);
        latencyText = text("Internet latency: checking…", 14, Color.rgb(190,205,218), false);
        metrics.addView(rssiText); metrics.addView(linkText); metrics.addView(networkText); metrics.addView(latencyText);
        page.addView(metrics);

        LinearLayout mapHead = new LinearLayout(this); mapHead.setGravity(Gravity.CENTER_VERTICAL);
        TextView mapTitle = text("ROOM MAP", 15, Color.WHITE, true);
        mapHead.addView(mapTitle, new LinearLayout.LayoutParams(0, -2, 1));
        TextView legend = text("Good  •  Fair  •  Weak", 11, Color.rgb(170,190,205), false);
        mapHead.addView(legend);
        LinearLayout.LayoutParams mh = new LinearLayout.LayoutParams(-1, -2); mh.topMargin = dp(18); mh.bottomMargin = dp(8);
        page.addView(mapHead, mh);

        roomMap = new RoomMapView(this);
        LinearLayout.LayoutParams mp = new LinearLayout.LayoutParams(-1, dp(290));
        page.addView(roomMap, mp);
        zoneText = text("Selected zone: A1", 14, Color.WHITE, true);
        LinearLayout.LayoutParams zlp = new LinearLayout.LayoutParams(-1, -2); zlp.topMargin = dp(8);
        page.addView(zoneText, zlp);
        hintText = text("ম্যাপের একটি ঘর ট্যাপ করে অঞ্চল নির্বাচন করো।", 12, Color.rgb(165,185,200), false);
        page.addView(hintText);

        LinearLayout row1 = new LinearLayout(this); row1.setOrientation(LinearLayout.HORIZONTAL);
        sampleButton = button("SAVE MEASUREMENT");
        routerButton = button("SET ROUTER");
        row1.addView(sampleButton, new LinearLayout.LayoutParams(0, dp(48), 1));
        LinearLayout.LayoutParams rbp = new LinearLayout.LayoutParams(0, dp(48), 1); rbp.leftMargin = dp(8);
        row1.addView(routerButton, rbp);
        LinearLayout.LayoutParams r1p = new LinearLayout.LayoutParams(-1, -2); r1p.topMargin = dp(12);
        page.addView(row1, r1p);

        clearButton = button("CLEAR ROOM MEASUREMENTS");
        LinearLayout.LayoutParams cbp = new LinearLayout.LayoutParams(-1, dp(44)); cbp.topMargin = dp(8);
        page.addView(clearButton, cbp);

        TextView note = text("কীভাবে ব্যবহার করবে\n1. ম্যাপে SET ROUTER চাপ দিয়ে রাউটারের ঘর নির্বাচন করো।\n2. ফোন নিয়ে ঘরের একটি অঞ্চলে দাঁড়াও এবং সেই ঘরটি ম্যাপে ট্যাপ করো।\n3. SAVE MEASUREMENT চাপো। অন্য অঞ্চলগুলোর জন্য একইভাবে করো।\n\nসতর্কতা: সাধারণ Android Wi-Fi API থেকে RSSI ও লিংক তথ্য পাওয়া যায়; CSI পাওয়া যায় না। তাই এই অ্যাপ মানুষ/বস্তু শনাক্ত করে না। দেয়াল, দূরত্ব, রাউটারের দিক, interference—সবই সিগন্যাল কমার কারণ হতে পারে।", 12, Color.rgb(180,198,211), false);
        LinearLayout.LayoutParams np = new LinearLayout.LayoutParams(-1, -2); np.topMargin = dp(16);
        page.addView(note, np);

        sampleButton.setOnClickListener(v -> saveMeasurement());
        routerButton.setOnClickListener(v -> {
            placingRouter = !placingRouter;
            routerButton.setText(placingRouter ? "TAP MAP TO PLACE" : "SET ROUTER");
            hintText.setText(placingRouter ? "এখন ম্যাপে রাউটার যে ঘরে আছে সেখানে ট্যাপ করো।" : "ম্যাপের একটি ঘর ট্যাপ করে অঞ্চল নির্বাচন করো।");
        });
        clearButton.setOnClickListener(v -> {
            new android.app.AlertDialog.Builder(this).setTitle("Clear measurements?")
                .setMessage("সব সংরক্ষিত zone measurement মুছে যাবে।")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Clear", (d,w) -> { roomMap.clearMeasurements(); saveMapData(); })
                .show();
        });
        scroll.addView(page);
        setContentView(scroll);
    }

    private android.graphics.drawable.GradientDrawable roundBg(int color, int radius) {
        android.graphics.drawable.GradientDrawable d = new android.graphics.drawable.GradientDrawable();
        d.setColor(color); d.setCornerRadius(radius); return d;
    }

    private Button button(String label) {
        Button b = new Button(this); b.setText(label); b.setTextSize(11); b.setTextColor(Color.WHITE);
        b.setAllCaps(false); b.setBackground(roundBg(Color.rgb(18,126,128), dp(10)));
        return b;
    }

    private void requestNeededPermissions() {
        if (Build.VERSION.SDK_INT >= 23 && checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            if (Build.VERSION.SDK_INT >= 33) {
                requestPermissions(new String[]{Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.NEARBY_WIFI_DEVICES}, REQ_PERMS);
            } else requestPermissions(new String[]{Manifest.permission.ACCESS_FINE_LOCATION}, REQ_PERMS);
        }
    }

    private void refreshWifi() {
        try {
            if (wifiManager == null || !wifiManager.isWifiEnabled()) {
                currentRssi = -127; currentLink = -1; currentNetwork = "Wi-Fi is OFF";
            } else {
                WifiInfo info = wifiManager.getConnectionInfo();
                if (info != null && info.getNetworkId() != -1) {
                    currentRssi = info.getRssi();
                    currentLink = info.getLinkSpeed();
                    String ssid = info.getSSID();
                    currentNetwork = (ssid == null ? "Connected" : ssid.replace("\"","")) + " • " + info.getFrequency() + " MHz";
                } else {
                    currentRssi = -127; currentLink = -1; currentNetwork = "Not connected to Wi-Fi";
                }
            }
        } catch (SecurityException e) {
            currentNetwork = "Permission needed for Wi-Fi details";
        } catch (Exception e) {
            currentNetwork = "Wi-Fi information unavailable";
        }
        boolean validated = false;
        try {
            Network n = connectivityManager.getActiveNetwork();
            NetworkCapabilities c = n == null ? null : connectivityManager.getNetworkCapabilities(n);
            validated = c != null && c.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                    && c.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED);
        } catch (Exception ignored) {}
        rssiText.setText(currentRssi <= -127 ? "Wi-Fi signal: unavailable" : "Wi-Fi signal: " + currentRssi + " dBm  •  " + signalLabel(currentRssi));
        linkText.setText(currentLink < 0 ? "Link speed: unavailable" : "Link speed: " + currentLink + " Mbps");
        networkText.setText("Network: " + currentNetwork + "  |  Internet: " + (validated ? "validated" : "not validated"));
        latencyText.setText(lastLatency < 0 ? "Internet latency: measuring…" : "Internet latency: " + lastLatency + " ms (HTTPS check)");
        roomMap.setLiveRssi(currentRssi);
        if (!latencyBusy) measureLatency();
    }

    private String signalLabel(int rssi) {
        if (rssi >= -55) return "Strong";
        if (rssi >= -67) return "Good";
        if (rssi >= -75) return "Fair";
        return "Weak";
    }

    private void measureLatency() {
        latencyBusy = true;
        executor.execute(() -> {
            long ms = -1;
            HttpURLConnection conn = null;
            try {
                long start = System.nanoTime();
                conn = (HttpURLConnection)new URL("https://connectivitycheck.gstatic.com/generate_204").openConnection();
                conn.setConnectTimeout(2500); conn.setReadTimeout(2500); conn.setRequestMethod("GET");
                conn.getResponseCode();
                ms = (System.nanoTime() - start) / 1000000L;
            } catch (Exception ignored) {
            } finally { if (conn != null) conn.disconnect(); }
            final long result = ms;
            handler.post(() -> { lastLatency = result; latencyBusy = false;
                latencyText.setText(result < 0 ? "Internet latency: check unavailable" : "Internet latency: " + result + " ms (HTTPS check)");
            });
        });
    }

    private void saveMeasurement() {
        if (currentRssi <= -127) {
            Toast.makeText(this, "Wi-Fi signal data is unavailable. Connect to Wi-Fi first.", Toast.LENGTH_LONG).show(); return;
        }
        roomMap.saveMeasurement(selectedZone, currentRssi);
        saveMapData();
        Toast.makeText(this, "Saved " + roomMap.zoneName(selectedZone) + ": " + currentRssi + " dBm", Toast.LENGTH_SHORT).show();
    }

    private void loadMapData() {
        try {
            String raw = prefs.getString("map", null);
            if (raw != null) roomMap.loadJson(new JSONObject(raw));
        } catch (Exception ignored) {}
        roomMap.invalidate();
    }

    private void saveMapData() {
        prefs.edit().putString("map", roomMap.toJson().toString()).apply();
        roomMap.invalidate();
    }

    @Override public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(requestCode, permissions, results);
        if (requestCode == REQ_PERMS) {
            Toast.makeText(this, results.length > 0 && results[0] == PackageManager.PERMISSION_GRANTED
                    ? "Wi-Fi permission granted" : "Permission denied; Wi-Fi details may be limited", Toast.LENGTH_LONG).show();
            refreshWifi();
        }
    }

    @Override protected void onDestroy() {
        handler.removeCallbacks(ticker);
        executor.shutdownNow();
        super.onDestroy();
    }

    private class RoomMapView extends View {
        private final Paint p = new Paint(3);
        private final int cols = 5, rows = 4;
        private final int[] values = new int[20];
        private final int[] counts = new int[20];
        private int routerZone = 2;
        private int liveRssi = -127;
        private float left, top, cellW, cellH;
        private float downX, downY;

        RoomMapView(Context c) { super(c); setLayerType(View.LAYER_TYPE_SOFTWARE, null); }
        void setLiveRssi(int v) { liveRssi = v; }
        String zoneName(int i) { return "" + (char)('A' + i / cols) + (i % cols + 1); }
        void saveMeasurement(int i, int rssi) {
            if (counts[i] == 0) values[i] = rssi;
            else values[i] = Math.round((values[i] * counts[i] + rssi) / (float)(counts[i] + 1));
            counts[i]++;
            invalidate();
        }
        void clearMeasurements() { for(int i=0;i<20;i++){values[i]=0;counts[i]=0;} invalidate(); }
        JSONObject toJson() {
            JSONObject o = new JSONObject();
            try {
                JSONArray v = new JSONArray(), c = new JSONArray();
                for(int i=0;i<20;i++){v.put(values[i]);c.put(counts[i]);}
                o.put("values",v); o.put("counts",c); o.put("router",routerZone);
            } catch(Exception ignored) {}
            return o;
        }
        void loadJson(JSONObject o) {
            try {
                JSONArray v=o.optJSONArray("values"), c=o.optJSONArray("counts");
                if(v!=null && c!=null) for(int i=0;i<20;i++){values[i]=v.optInt(i,0);counts[i]=c.optInt(i,0);}
                routerZone=Math.max(0,Math.min(19,o.optInt("router",2)));
            } catch(Exception ignored) {}
        }
        @Override protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float pad = dp(8);
            left=pad; top=pad; cellW=(getWidth()-pad*2)/cols; cellH=(getHeight()-pad*2)/rows;
            p.setStyle(Paint.Style.FILL); p.setColor(Color.rgb(13,31,47)); canvas.drawRoundRect(new RectF(0,0,getWidth(),getHeight()),dp(14),dp(14),p);
            for(int r=0;r<rows;r++) for(int c=0;c<cols;c++) {
                int i=r*cols+c; float x=left+c*cellW, y=top+r*cellH;
                int color = counts[i] == 0 ? Color.rgb(37,58,73) : heat(values[i]);
                p.setColor(color); p.setStyle(Paint.Style.FILL);
                RectF rect=new RectF(x+dp(3),y+dp(3),x+cellW-dp(3),y+cellH-dp(3));
                canvas.drawRoundRect(rect,dp(7),dp(7),p);
                p.setColor(Color.argb(120,220,235,245)); p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(dp(1));
                canvas.drawRoundRect(rect,dp(7),dp(7),p); p.setStyle(Paint.Style.FILL);
                p.setColor(Color.WHITE); p.setTextSize(dp(11)); p.setTypeface(Typeface.DEFAULT_BOLD);
                canvas.drawText(zoneName(i),x+dp(9),y+dp(18),p);
                p.setTextSize(dp(10)); p.setTypeface(Typeface.DEFAULT);
                String val = counts[i]==0 ? "No data" : values[i]+" dBm";
                canvas.drawText(val,x+dp(9),y+cellH/2+dp(5),p);
                if(i==selectedZone) {
                    p.setColor(Color.WHITE); p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(dp(2));
                    canvas.drawRoundRect(new RectF(x+dp(2),y+dp(2),x+cellW-dp(2),y+cellH-dp(2)),dp(8),dp(8),p);
                    p.setStyle(Paint.Style.FILL);
                }
                if(i==routerZone) {
                    p.setColor(Color.WHITE); p.setTextSize(dp(9)); p.setTypeface(Typeface.DEFAULT_BOLD);
                    canvas.drawText("ROUTER",x+dp(9),y+cellH-dp(8),p);
                }
            }
            p.setColor(Color.rgb(220,240,250)); p.setTextSize(dp(9)); p.setTypeface(Typeface.DEFAULT);
            canvas.drawText("Tap a cell to select • Router: " + zoneName(routerZone), dp(8), getHeight()-dp(2), p);
        }
        private int heat(int rssi) {
            if(rssi>=-55) return Color.rgb(20,120,92);
            if(rssi>=-67) return Color.rgb(94,119,54);
            if(rssi>=-75) return Color.rgb(150,103,39);
            return Color.rgb(139,62,64);
        }
        @Override public boolean onTouchEvent(android.view.MotionEvent e) {
            if(e.getAction()==android.view.MotionEvent.ACTION_UP) {
                float x=e.getX()-left, y=e.getY()-top;
                int c=(int)(x/cellW), r=(int)(y/cellH);
                if(c>=0&&c<cols&&r>=0&&r<rows) {
                    int i=r*cols+c;
                    if(placingRouter) { routerZone=i; placingRouter=false; routerButton.setText("SET ROUTER"); hintText.setText("Router location saved as "+zoneName(i)+"."); saveMapData(); }
                    else { selectedZone=i; zoneText.setText("Selected zone: "+zoneName(i)+(counts[i]>0?" • average "+values[i]+" dBm • "+counts[i]+" samples":" • no measurement yet")); }
                    invalidate();
                }
                return true;
            }
            return true;
        }
    }
}
