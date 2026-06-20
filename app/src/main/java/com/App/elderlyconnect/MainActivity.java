package com.App.elderlyconnect;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.os.Bundle;
import android.speech.RecognizerIntent; // API Google Suara jadi Teks
import android.widget.Button;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

import com.google.android.gms.location.FusedLocationProviderClient;
import com.google.android.gms.location.LocationServices;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.ValueEventListener;

import java.util.ArrayList;
import java.util.Locale;

public class MainActivity extends AppCompatActivity implements SensorEventListener {

    private static final int REQ_CODE_SPEECH_INPUT = 100; // Kode unik perekaman suara

    private SharedPreferences sharedPreferences;
    private String role, nomorHPLansia, nomorHPAnak;

    // Lokasi & Firebase
    private FusedLocationProviderClient fusedLocationProviderClient;
    private DatabaseReference myRef;
    private double lastLatitude = 0.0;
    private double lastLongitude = 0.0;

    // UI
    private Button btnSOS, btnAman;
    private TextView tvResetData, tvStatusMonitor, tvResetDataAnak;

    // Sensor & Pemicu
    private SensorManager sensorManager;
    private Sensor accelerometer;
    private static final float AMBANG_BATAS_JATUH = 25.0f;
    private long waktuTerakhirGuncang = 0;
    private ValueEventListener anakListener;

    // Variabel penyimpan info pemicu sementara (apakah dari tombol atau sensor jatuh)
    private String jenisPemicuDarurat = "TOMBOL_SOS_MANUAL";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        sharedPreferences = getSharedPreferences("AmetraPrefs", Context.MODE_PRIVATE);
        role = sharedPreferences.getString("user_role", "Lansia");
        nomorHPLansia = sharedPreferences.getString("no_lansia", "");
        nomorHPAnak = sharedPreferences.getString("no_anak", "");

        fusedLocationProviderClient = LocationServices.getFusedLocationProviderClient(this);
        myRef = FirebaseDatabase.getInstance().getReference("Users");

        if (role.equals("Lansia")) {
            setContentView(R.layout.activity_main);
            btnSOS = findViewById(R.id.btnSOS);
            btnAman = findViewById(R.id.btnAman);
            tvResetData = findViewById(R.id.btnResetData);

            if (tvResetData != null) {
                tvResetData.setOnClickListener(v -> aksiResetDanKembali());
            }
            setupModeLansia();
        } else {
            setContentView(R.layout.activity_anak);
            tvStatusMonitor = findViewById(R.id.tvStatusMonitor);
            tvResetDataAnak = findViewById(R.id.tvResetDataAnak);

            if (tvResetDataAnak != null) {
                tvResetDataAnak.setOnClickListener(v -> aksiResetDanKembali());
            }
            setupModeAnakMonitoring();
        }
    }

    private void aksiResetDanKembali() {
        sharedPreferences.edit().clear().apply();
        Intent intent = new Intent(MainActivity.this, SetupActivity.class);
        startActivity(intent);
        finish();
    }

    private void setupModeLansia() {
        ambilKoordinatLokasiTerakhir();

        if (btnSOS != null) {
            btnSOS.setOnClickListener(v -> {
                jenisPemicuDarurat = "TOMBOL_SOS_MANUAL";
                mulaiMendengarSuaraLansia(); // Panggil mic perekam suara saat tombol diklik
            });
        }

        if (btnAman != null) {
            btnAman.setOnClickListener(v -> {
                updateStatusKeFirebase("AMAN");
                Toast.makeText(this, "Status kembali AMAN", Toast.LENGTH_SHORT).show();
            });
        }

        sensorManager = (SensorManager) getSystemService(Context.SENSOR_SERVICE);
        if (sensorManager != null) {
            accelerometer = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER);
        }
    }

    // ================= FITUR UTAMA: SPEECH TO TEXT GOOGLE =================
    private void mulaiMendengarSuaraLansia() {
        Intent intent = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault());
        intent.putExtra(RecognizerIntent.EXTRA_PROMPT, "Silakan ucapkan kondisi atau bantuan yang Anda butuhkan...");

        try {
            startActivityForResult(intent, REQ_CODE_SPEECH_INPUT);
        } catch (Exception e) {
            // Jika HP tidak mendukung Speech-to-text, langsung bypass kirim teks standar tanpa mic
            prosesKirimDataLengkap("Kondisi darurat, lansia butuh pertolongan segera!");
        }
    }

    // Tangkapan hasil ketika suara selesai diproses menjadi teks oleh Google
    @Override
    protected void onActivityResult(int requestCode, int resultCode, @Nullable Intent data) {
        super.onActivityResult(requestCode, resultCode, data);

        if (requestCode == REQ_CODE_SPEECH_INPUT) {
            if (resultCode == RESULT_OK && data != null) {
                ArrayList<String> result = data.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS);
                if (result != null && !result.isEmpty()) {
                    String hasilTeksSuara = result.get(0); // Teks dari ucapan lansia terkunci di sini
                    prosesKirimDataLengkap(hasilTeksSuara);
                    return;
                }
            }
            // Jika user membatalkan perekaman mic / tidak bersuara, kirim teks darurat default
            prosesKirimDataLengkap("Kondisi darurat, membutuhkan bantuan segera!");
        }
    }

    // Proses akhir penggabungan Teks Ucapan Suara + Lokasi Maps + Firebase
    private void prosesKirimDataLengkap(String ucapanLansiaTeks) {
        updateStatusKeFirebase("🚨 BAHAYA (" + jenisPemicuDarurat + ")");
        ambilKoordinatLokasiTerakhir();

        String linkMaps = "https://maps.google.com/?q=" + lastLatitude + "," + lastLongitude;

        // Teks dikemas rapi, menampilkan isi ucapan suara lansia asli yang dikonversi
        String isiTeksWhatsApp = "🚨 *EMERGENCY SYSTEM SOS* 🚨\n\n" +
                "Orang tua terdeteksi membutuhkan bantuan segera!\n" +
                "📌 *Pemicu:* " + jenisPemicuDarurat + "\n" +
                "🗣️ *Pesan Suara Lansia:* \"" + ucapanLansiaTeks + "\"\n\n" +
                "📍 *Lokasi Peta (Google Maps):*\n" + linkMaps;

        kirimPesanWhatsAppOtomatis(isiTeksWhatsApp);
    }

    private void ambilKoordinatLokasiTerakhir() {
        try {
            fusedLocationProviderClient.getLastLocation().addOnSuccessListener(this, location -> {
                if (location != null) {
                    lastLatitude = location.getLatitude();
                    lastLongitude = location.getLongitude();
                    if (!nomorHPLansia.isEmpty()) {
                        myRef.child(nomorHPLansia).child("Latitude").setValue(lastLatitude);
                        myRef.child(nomorHPLansia).child("Longitude").setValue(lastLongitude);
                    }
                }
            });
        } catch (SecurityException e) {
            e.printStackTrace();
        }
    }

    private void kirimPesanWhatsAppOtomatis(String pesanTeks) {
        if (nomorHPAnak.isEmpty()) return;
        try {
            String nomorClean = nomorHPAnak.replaceAll("[^0-9]", "");
            String url = "https://api.whatsapp.com/send?phone=" + nomorClean + "&text=" + android.net.Uri.encode(pesanTeks);
            Intent intent = new Intent(Intent.ACTION_VIEW);
            intent.setData(android.net.Uri.parse(url));
            intent.setPackage("com.whatsapp");
            startActivity(intent);
        } catch (Exception e) {
            try {
                String nomorClean = nomorHPAnak.replaceAll("[^0-9]", "");
                String url = "https://api.whatsapp.com/send?phone=" + nomorClean + "&text=" + android.net.Uri.encode(pesanTeks);
                Intent intent = new Intent(Intent.ACTION_VIEW, android.net.Uri.parse(url));
                startActivity(intent);
            } catch (Exception ex) {
                Toast.makeText(this, "Aplikasi WhatsApp tidak ditemukan!", Toast.LENGTH_SHORT).show();
            }
        }
    }

    private void updateStatusKeFirebase(String status) {
        if (!nomorHPLansia.isEmpty()) {
            myRef.child(nomorHPLansia).child("Status_Darurat").setValue(status);
        }
    }

    private void setupModeAnakMonitoring() {
        if (nomorHPLansia.isEmpty()) return;

        anakListener = new ValueEventListener() {
            @Override
            public void onDataChange(DataSnapshot snapshot) {
                if (snapshot.exists()) {
                    String status = snapshot.getValue(String.class);
                    perbaruiTampilanLayarAnak(status);
                }
            }
            @Override
            public void onCancelled(DatabaseError error) {}
        };
        myRef.child(nomorHPLansia).child("Status_Darurat").addValueEventListener(anakListener);
    }

    private void perbaruiTampilanLayarAnak(String status) {
        if (status == null || tvStatusMonitor == null) return;

        tvStatusMonitor.setText(status);

        if (status.contains("BAHAYA")) {
            tvStatusMonitor.setBackgroundColor(Color.RED);
            tvStatusMonitor.setTextColor(Color.WHITE);

            new AlertDialog.Builder(this)
                    .setTitle("🚨 PERINGATAN DARURAT! 🚨")
                    .setMessage("Orang tua mendesak membutuhkan bantuan! Periksa pesan WhatsApp Anda sekarang!")
                    .setPositiveButton("SAYA MENGERTI", null)
                    .setCancelable(false)
                    .show();
        } else {
            tvStatusMonitor.setBackgroundColor(Color.parseColor("#4CAF50"));
            tvStatusMonitor.setTextColor(Color.WHITE);
        }
    }

    @Override
    public void onSensorChanged(SensorEvent event) {
        if (role != null && role.equals("Lansia") && event.sensor.getType() == Sensor.TYPE_ACCELEROMETER) {
            float x = event.values[0];
            float y = event.values[1];
            float z = event.values[2];

            double totalGayaG = Math.sqrt(x * x + y * y + z * z);

            if (totalGayaG > AMBANG_BATAS_JATUH) {
                long waktuSekarang = System.currentTimeMillis();
                if (waktuSekarang - waktuTerakhirGuncang > 3000) {
                    waktuTerakhirGuncang = waktuSekarang;

                    jenisPemicuDarurat = "LANSIA_TERJATUH_DETEKSI_SENSOR";
                    mulaiMendengarSuaraLansia(); // Sensor mendeteksi jatuh -> langsung nyalakan mic rekam keluhan suara
                }
            }
        }
    }

    @Override
    public void onAccuracyChanged(Sensor sensor, int accuracy) {}

    @Override
    protected void onResume() {
        super.onResume();
        if (role != null && role.equals("Lansia") && sensorManager != null && accelerometer != null) {
            sensorManager.registerListener(this, accelerometer, SensorManager.SENSOR_DELAY_NORMAL);
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (role != null && role.equals("Lansia") && sensorManager != null) {
            sensorManager.unregisterListener(this);
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (role != null && role.equals("Anak") && myRef != null && anakListener != null) {
            myRef.child(nomorHPLansia).child("Status_Darurat").removeEventListener(anakListener);
        }
    }
}