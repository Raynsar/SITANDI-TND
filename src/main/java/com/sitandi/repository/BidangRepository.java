
package com.sitandi.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.sitandi.model.Bidang;

@Repository
public interface BidangRepository extends JpaRepository<Bidang, Long> {

    /**
     * Mengambil seluruh bidang berdasarkan ID OPD,
     * diurutkan berdasarkan nama bidang.
     */
    List<Bidang> findByOpdIdOrderByNamaBidang(Long opdId);

    /**
     * Menghitung jumlah bidang dalam suatu OPD.
     */
    long countByOpdId(Long opdId);

    /**
     * Mencari bidang berdasarkan sebagian nama,
     * tanpa membedakan huruf besar dan kecil.
     */
    List<Bidang> findByNamaBidangContainingIgnoreCase(String namaBidang);

    /**
     * Mencari bidang berdasarkan OPD dan sebagian nama bidang.
     * Digunakan untuk mencocokkan struktur SOTK dengan
     * data bidang yang tersimpan di database SITANDI.
     */
    List<Bidang> findByOpdIdAndNamaBidangContainingIgnoreCase(
            Long opdId, String namaBidang);
}
