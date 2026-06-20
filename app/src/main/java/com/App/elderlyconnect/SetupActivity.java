package com.App.elderlyconnect;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.RadioButton;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.textfield.TextInputLayout;

public class SetupActivity extends AppCompatActivity {

    private SharedPreferences sharedPreferences;
    private TextInputLayout tilNoLansia, tilNoAnak;
    private EditText etNoLansia, etNoAnak;
    private RadioButton rbLansia, rbAnak;
    private Button btnSimpan;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_setup);

        sharedPreferences = getSharedPreferences("AmetraPrefs", Context.MODE_PRIVATE);

        // PENCEGAT: Kalau sudah pernah isi data, langsung lempar ke MainActivity
        String cekNomor = sharedPreferences.getString("no_lansia", "");
        if (!cekNomor.isEmpty()) {
            pindahKeMainActivity();
            return;
        }

        // Inisialisasi Komponen View XML
        tilNoLansia = findViewById(R.id.tilNoLansia);
        tilNoAnak = findViewById(R.id.tilNoAnak);
        etNoLansia = findViewById(R.id.etNoLansia);
        etNoAnak = findViewById(R.id.etNoAnak);
        btnSimpan = findViewById(R.id.btnSimpan);

        // Inisialisasi RadioButton Pilihan Peran
        rbLansia = findViewById(R.id.rbLansia);
        rbAnak = findViewById(R.id.rbAnak);

        // Validasi Ketikan Real-time Nomor Lansia
        if (etNoLansia != null && tilNoLansia != null) {
            etNoLansia.addTextChangedListener(new TextWatcher() {
                @Override
                public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
                @Override
                public void onTextChanged(CharSequence s, int start, int before, int count) {
                    String input = s.toString().trim();
                    if (input.isEmpty()) {
                        tilNoLansia.setError("Nomor HP Lansia tidak boleh kosong!");
                    } else if (input.length() < 10 || input.length() > 13) {
                        tilNoLansia.setError("Nomor HP harus di antara 10 - 13 digit!");
                    } else {
                        tilNoLansia.setError(null);
                    }
                }
                @Override
                public void afterTextChanged(Editable s) {}
            });
        }

        // Validasi Ketikan Real-time Nomor WA Anak
        if (etNoAnak != null && tilNoAnak != null) {
            etNoAnak.addTextChangedListener(new TextWatcher() {
                @Override
                public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
                @Override
                public void onTextChanged(CharSequence s, int start, int before, int count) {
                    String input = s.toString().trim();
                    if (input.isEmpty()) {
                        tilNoAnak.setError("Nomor WhatsApp Anak tidak boleh kosong!");
                    } else if (input.length() < 10 || input.length() > 13) {
                        tilNoAnak.setError("Nomor WhatsApp harus di antara 10 - 13 digit!");
                    } else {
                        tilNoAnak.setError(null);
                    }
                }
                @Override
                public void afterTextChanged(Editable s) {}
            });
        }

        // AKSI SAAT TOMBOL SIMPAN DATA DIKLIK
        if (btnSimpan != null) {
            btnSimpan.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    String noLansia = etNoLansia.getText().toString().trim();
                    String noAnak = etNoAnak.getText().toString().trim();

                    // Cek validasi form kosong atau error merah
                    if (noLansia.isEmpty() || noAnak.isEmpty() ||
                            (tilNoLansia != null && tilNoLansia.getError() != null) ||
                            (tilNoAnak != null && tilNoAnak.getError() != null)) {
                        Toast.makeText(SetupActivity.this, "Silakan lengkapi nomor dengan benar!", Toast.LENGTH_SHORT).show();
                        return;
                    }

                    // Format standar WA internasional (62)
                    String nomorAnakFix = noAnak;
                    if (noAnak.startsWith("0")) {
                        nomorAnakFix = "62" + noAnak.substring(1);
                    } else if (!noAnak.startsWith("62")) {
                        nomorAnakFix = "62" + noAnak;
                    }

                    // Logika mendeteksi peran mana yang sedang dicentang user
                    String dipilihSebagaiRole = "Lansia"; // Default awal
                    if (rbAnak != null && rbAnak.isChecked()) {
                        dipilihSebagaiRole = "Anak";
                    }

                    // Membuka memori editor HP dan menyimpan semua data
                    SharedPreferences.Editor editor = sharedPreferences.edit();
                    editor.putString("no_lansia", noLansia);
                    editor.putString("no_anak", nomorAnakFix);
                    editor.putString("user_role", dipilihSebagaiRole); // Simpan string peran ("Lansia" / "Anak")
                    editor.apply();

                    Toast.makeText(SetupActivity.this, "Data dikonfigurasi sebagai: " + dipilihSebagaiRole, Toast.LENGTH_SHORT).show();
                    pindahKeMainActivity();
                }
            });
        }
    }

    private void pindahKeMainActivity() {
        Intent intent = new Intent(SetupActivity.this, MainActivity.class);
        startActivity(intent);
        finish();
    }
}