package com.App.elderlyconnect;

import android.Manifest;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.location.Location;
import android.media.AudioManager;
import android.media.ToneGenerator;
import android.net.Uri;
import android.os.Bundle;
import android.os.Vibrator;
import android.speech.RecognizerIntent;
import android.view.View;
import android.widget.Button;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;

import com.google.android.gms.location.FusedLocationProviderClient;
import com.google.android.gms.location.LocationServices;
import com.google.android.gms.tasks.OnSuccessListener;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;

import java.net.URLEncoder;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.Locale;

public class MainActivity extends AppCompatActivity {

    private FusedLocationProviderClient fusedLocationClient;
    private DatabaseReference myRef;
    private double lastLatitude = 0.0;
    private double lastLongitude = 0.0;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        // Inisialisasi Firebase & Lokasi
        FirebaseDatabase database = FirebaseDatabase.getInstance("https://elderlyconnect-c8a09-default-rtdb.asia-southeast1.firebasedatabase.app/");
        myRef = database.getReference("status_darurat");
        fusedLocationClient = LocationServices.getFusedLocationProviderClient(this);

        Button btnDarurat = findViewById(R.id.btnDarurat);
        Button btnAman = findViewById(R.id.btnAman);

        btnDarurat.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startVoiceToText(); // BARIS INI WAJIB ADA BIAR MIC NYALA
                kirimSinyalSOS(); // Mengambil lokasi terbaru sebelum mengirim pesan
            }
        });

        btnAman.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                myRef.setValue("Kondisi Ibu Sudah aman, Terima Kasih");
                Toast.makeText(MainActivity.this, "Status Berhasil Direset", Toast.LENGTH_SHORT).show();
            }
        });
    }

    private void kirimSinyalSOS() {
        // Cek Izin Lokasi
        if (ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this, new String[]{Manifest.permission.ACCESS_FINE_LOCATION}, 1);
            return;
        }

        // Ambil Lokasi Terakhir
        fusedLocationClient.getLastLocation().addOnSuccessListener(this, new OnSuccessListener<Location>() {
            @Override
            public void onSuccess(Location location) {
                String waktu = new SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(new Date());

                if (location != null) {
                    lastLatitude = location.getLatitude();
                    lastLongitude = location.getLongitude();
                }

                // 1. Buat Pesan Final (Hanya untuk Firebase)
                String pesanFirebase = "Tolong IBU butuh Bantuan! (Jam: " + waktu + ")";
                if (location != null) {
                    pesanFirebase += "\nLokasi: https://www.google.com/maps?q=" + lastLatitude + "," + lastLongitude;
                } else {
                    pesanFirebase += "\n(GPS tidak ditemukan)";
                }

                // 2. Kirim ke Firebase
                myRef.setValue(pesanFirebase);

                // 3. Jalankan Alarm & Getar
                aktifkanAlarm();
            }
        });
    }

    private void kirimPesanKeWA(String ucapanEyang) {
        try {
            // 1. Siapkan teks pesan yang dinamis
            String pesanFinal = "Tolong IBU butuh Bantuan! \n" +
                    "Pesan Suara: " + ucapanEyang + "\n" +
                    "Lokasi: https://www.google.com/maps?q=" + lastLatitude + "," + lastLongitude;

            // 2. Kirim ke WhatsApp
            Intent intent = new Intent(Intent.ACTION_VIEW);
            String url = "https://api.whatsapp.com/send?phone=62895706855454&text=" + URLEncoder.encode(pesanFinal, "UTF-8");
            intent.setData(Uri.parse(url));
            startActivity(intent);

            // 3. Update juga ke Realtime Database agar muncul di dashboard
            myRef.setValue(pesanFinal);
        } catch (Exception e) {
            e.printStackTrace();
            Toast.makeText(this, "Gagal mengirim ke WhatsApp", Toast.LENGTH_SHORT).show();
        }
    }

    private void aktifkanAlarm() {
        ToneGenerator toneGen = new ToneGenerator(AudioManager.STREAM_ALARM, 100);
        toneGen.startTone(ToneGenerator.TONE_CDMA_ALERT_CALL_GUARD, 2000);

        Vibrator vibrator = (Vibrator) getSystemService(Context.VIBRATOR_SERVICE);
        if (vibrator != null) {
            vibrator.vibrate(1000);
        }
    }

    private void startVoiceToText() {
        Intent intent = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "id-ID"); // Biar Eyang bisa pakai Bahasa Indonesia
        intent.putExtra(RecognizerIntent.EXTRA_PROMPT, "IBU, silakan bicara...");

        try {
            startActivityForResult(intent, 101);
        } catch (Exception e) {
            Toast.makeText(this, "HP tidak mendukung Voice-to-Text", Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == 101 && resultCode == RESULT_OK && data != null) {
            ArrayList<String> hasil = data.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS);
            if (hasil != null && !hasil.isEmpty()) {
                String ucapanEyang = hasil.get(0);
                // Panggil fungsi kirim pesan WA dengan menyertakan ucapan tadi
                kirimPesanKeWA(ucapanEyang);
            }
        }
    }
}
