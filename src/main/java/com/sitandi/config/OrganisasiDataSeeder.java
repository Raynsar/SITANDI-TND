
package com.sitandi.config;

import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;

/**
 * Seeder organisasi dinonaktifkan sementara.
 *
 * Tujuan:
 * 1. Mencegah penghapusan data organisasi secara otomatis.
 * 2. Mempertahankan data OPD, bidang, dan jabatan yang sudah ada.
 * 3. Mencegah terputusnya relasi dengan tabel penggunaan_tnde.
 *
 * Inisialisasi data organisasi selanjutnya harus dilakukan
 * melalui mekanisme migrasi atau proses penambahan data yang aman.
 */
@Component
public class OrganisasiDataSeeder implements CommandLineRunner {

    @Override
    public void run(String... args) {
        System.out.println(
            "[OrganisasiDataSeeder] Seeder dinonaktifkan."
        );

        System.out.println(
            "[OrganisasiDataSeeder] Data organisasi yang sudah ada dipertahankan."
        );

        System.out.println(
            "[OrganisasiDataSeeder] Tidak ada proses DELETE atau TRUNCATE."
        );
    }
    
}
