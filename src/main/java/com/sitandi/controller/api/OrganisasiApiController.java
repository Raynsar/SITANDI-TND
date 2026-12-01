
package com.sitandi.controller.api;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.sitandi.dto.OrganisasiBreadcrumbDto;
import com.sitandi.dto.OrganisasiPersonalDto;
import com.sitandi.dto.OrganisasiPersonalRequestDto;
import com.sitandi.dto.OrganisasiSearchResultDto;
import com.sitandi.dto.OrganisasiSotkNodeDto;
import com.sitandi.dto.OrganisasiTreeNodeDto;
import com.sitandi.service.ExportService;
import com.sitandi.service.OrganisasiService;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/v1/organisasi")
@RequiredArgsConstructor
public class OrganisasiApiController {

    private final OrganisasiService organisasiService;

    // =========================================================
    // TREE ORGANISASI LOKAL
    // =========================================================

    @GetMapping("/tree")
    public ResponseEntity<List<OrganisasiTreeNodeDto>> getTree() {

        return ResponseEntity.ok(
                organisasiService.getTree());
    }

    // =========================================================
    // TREE ORGANISASI SOTK
    // =========================================================

    @GetMapping("/sotk-tree")
    public ResponseEntity<List<OrganisasiSotkNodeDto>> getSotkTree() {

        return ResponseEntity.ok(
                organisasiService.getSotkTree());
    }

    // =========================================================
    // DETAIL WILAYAH
    // =========================================================

    @GetMapping("/wilayah/{id}")
    public ResponseEntity<OrganisasiTreeNodeDto> getWilayah(
            @PathVariable Long id) {

        OrganisasiTreeNodeDto result =
                organisasiService.getWilayahWithChildren(id);

        if (result == null) {
            return ResponseEntity.notFound().build();
        }

        return ResponseEntity.ok(result);
    }

    // =========================================================
    // PERSONAL BERDASARKAN BIDANG
    // =========================================================

    @GetMapping("/bidang/{id}/personal")
    public ResponseEntity<List<OrganisasiPersonalDto>> getPersonal(
            @PathVariable Long id) {

        return ResponseEntity.ok(
                organisasiService.getPersonal(id));
    }

    // =========================================================
    // BREADCRUMB
    // =========================================================

    @GetMapping("/breadcrumb/{tipe}/{id}")
    public ResponseEntity<OrganisasiBreadcrumbDto> getBreadcrumb(
            @PathVariable String tipe,
            @PathVariable Long id) {

        OrganisasiBreadcrumbDto result =
                organisasiService.getBreadcrumb(tipe, id);

        if (result == null) {
            return ResponseEntity.notFound().build();
        }

        return ResponseEntity.ok(result);
    }

    // =========================================================
    // CREATE PERSONAL
    // =========================================================

    @PostMapping("/bidang/{id}/personal")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<?> createPersonal(@PathVariable Long id, @Valid @RequestBody OrganisasiPersonalRequestDto requestDto) {
        try {
            OrganisasiPersonalDto result = organisasiService.createPersonal(id, requestDto);
            catat("CRUD_PERSONAL", "Tambah personal: " + result.getNama());
            return ResponseEntity.ok(result);
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(e.getMessage());
        }
    }

    @PutMapping("/personal/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<?> updatePersonal(@PathVariable Long id, @Valid @RequestBody OrganisasiPersonalRequestDto requestDto) {
        try {
            OrganisasiPersonalDto result = organisasiService.updatePersonal(id, requestDto);
            catat("CRUD_PERSONAL", "Ubah personal id=" + id + ": " + result.getNama());
            return ResponseEntity.ok(result);
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(e.getMessage());
        }
    }

    @DeleteMapping("/personal/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Void> deletePersonal(
            @PathVariable Long id) {

        organisasiService.deletePersonal(id);
        catat("CRUD_PERSONAL", "Hapus personal id=" + id);

        return ResponseEntity.noContent().build();
    }

    @GetMapping("/export/excel")
    public ResponseEntity<byte[]> exportExcel(@org.springframework.web.bind.annotation.RequestParam Long bidangId) {
        byte[] excel = exportService.personalKeExcel(organisasiService.getPersonal(bidangId));
        return ResponseEntity.ok()
                .header("Content-Disposition", "attachment; filename=\"struktur-organisasi.xlsx\"")
                .contentType(org.springframework.http.MediaType.parseMediaType(
                        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .body(excel);
    }

    @GetMapping("/export/pdf")
    public ResponseEntity<byte[]> exportPdf(@org.springframework.web.bind.annotation.RequestParam Long bidangId) {
        byte[] pdf = exportService.personalKePdf(organisasiService.getPersonal(bidangId),
                "Daftar Personal Struktur Organisasi");
        return ResponseEntity.ok()
                .header("Content-Disposition", "attachment; filename=\"struktur-organisasi.pdf\"")
                .contentType(org.springframework.http.MediaType.APPLICATION_PDF)
                .body(pdf);
    }

    @GetMapping("/search")
    public ResponseEntity<List<OrganisasiSearchResultDto>> search(
            @RequestParam String keyword) {

        return ResponseEntity.ok(
                organisasiService.search(keyword));
    }
}
