
package com.sitandi.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.sitandi.model.Opd;

@Repository
public interface OpdRepository extends JpaRepository<Opd, Long> {

    /**
     * Mengambil seluruh OPD berdasarkan wilayah,
     * diurutkan berdasarkan nama OPD.
     */
    List<Opd> findByWilayahIdOrderByNamaOpd(Long wilayahId);

    /**
     * Mencari OPD berdasarkan kode OPD.
     */
    Optional<Opd> findByKodeOpd(String kodeOpd);

    /**
     * Menghitung jumlah OPD dalam suatu wilayah.
     */
    long countByWilayahId(Long wilayahId);

    /**
     * Mencari OPD berdasarkan sebagian nama,
     * tanpa membedakan huruf besar dan kecil.
     */
    List<Opd> findByNamaOpdContainingIgnoreCase(String namaOpd);

    /**
     * Mengambil seluruh OPD berdasarkan urutan nama.
     */
    List<Opd> findAllByOrderByNamaOpdAsc();

    /**
     * Memeriksa apakah OPD dengan nama yang sama
     * sudah ada dalam wilayah tertentu.
     */
    boolean existsByNamaOpdIgnoreCaseAndWilayahId(
            String namaOpd, Long wilayahId);

    /**
     * Mengambil OPD berdasarkan nama secara spesifik
     * dalam suatu wilayah.
     */
    Optional<Opd> findByNamaOpdIgnoreCaseAndWilayahId(
            String namaOpd, Long wilayahId);
}
