package com.sitandi.dto;

import java.util.List;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Response body dari API TNDE GET /api/inbox.
 *
 * Struktur response asli:
 * <pre>
 * {
 *   "success": true,
 *   "message": "OK",
 *   "data": {
 *     "items": [ ... daftar surat ... ]
 *   }
 * }
 * </pre>
 *
 * Field "data" adalah OBJECT (bukan array langsung), berisi field "items"
 * yang merupakan array daftar surat.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SuratMasukResponseDto {

    private boolean success;

    private String message;

    /** Data wrapper object — bukan array langsung. */
    private SuratMasukDataDto data;

    /**
     * Wrapper untuk field "data" yang berisi array "items".
     */
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class SuratMasukDataDto {

        /** Array daftar surat masuk. */
        private List<SuratDto> items;
    }

    /**
     * Data surat masuk / disposisi dari TNDE.
     * Field menggunakan @JsonProperty untuk mapping field snake_case dari API TNDE.
     */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public static class SuratDto {

    private String id;

    private String tanggal;

    private String nomorSurat;

    private String perihal;

    private String instansi;

    private String kodeInstansi;

    private String statusSurat;

    private String statusSuratB;

    private boolean dibaca;

    private boolean diteruskan;

    private int jumlahDisposisi;

    private String namaFile;

    private boolean lampiran;
}
}

