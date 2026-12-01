package com.sitandi.service.impl;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

import com.fasterxml.jackson.databind.JsonNode;
import com.sitandi.client.SotkApiClient;
import com.sitandi.dto.OrganisasiBreadcrumbDto;
import com.sitandi.dto.OrganisasiPersonalDto;
import com.sitandi.dto.OrganisasiPersonalRequestDto;
import com.sitandi.dto.OrganisasiSearchResultDto;
import com.sitandi.dto.OrganisasiSotkNodeDto;
import com.sitandi.dto.OrganisasiTreeNodeDto;
import com.sitandi.exception.ResourceNotFoundException;
import com.sitandi.model.Bidang;
import com.sitandi.model.Jabatan;
import com.sitandi.model.JabatanStruktur;
import com.sitandi.model.Opd;
import com.sitandi.model.Wilayah;
import com.sitandi.repository.BidangRepository;
import com.sitandi.repository.JabatanStrukturRepository;
import com.sitandi.repository.OpdRepository;
import com.sitandi.repository.WilayahRepository;
import com.sitandi.service.OrganisasiService;

import lombok.RequiredArgsConstructor;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class OrganisasiServiceImpl implements OrganisasiService {

    private final WilayahRepository wilayahRepository;
    private final OpdRepository opdRepository;
    private final BidangRepository bidangRepository;
    private final JabatanStrukturRepository jabatanStrukturRepository;
    private final SotkApiClient sotkApiClient;

    // =========================================================
    // 1. TREE ORGANISASI LOKAL
    // =========================================================

    @Override
    @Transactional(readOnly = true)
    public List<OrganisasiTreeNodeDto> getTree() {

        List<Wilayah> roots =
                wilayahRepository.findByParentIsNullOrderByNama();

        return roots.stream()
                .map(this::buildWilayahNode)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public OrganisasiTreeNodeDto getWilayahWithChildren(Long wilayahId) {

        Wilayah wilayah = wilayahRepository.findById(wilayahId)
                .orElse(null);

        if (wilayah == null) {
            return null;
        }

        return buildWilayahNode(wilayah);
    }

    // =========================================================
    // 2. TREE ORGANISASI DARI API SOTK
    // =========================================================

    @Override
    @Transactional(readOnly = true)
    public List<OrganisasiSotkNodeDto> getSotkTree() {

        JsonNode rootData = sotkApiClient.getSotkData();

        if (rootData == null || rootData.isNull()) {
            return List.of();
        }

        List<Opd> seluruhOpd =
                opdRepository.findAllByOrderByNamaOpdAsc();

        List<Bidang> seluruhBidang =
                bidangRepository.findAll();

        Map<String, List<Opd>> opdMap = seluruhOpd.stream()
                .collect(Collectors.groupingBy(
                        opd -> normalisasiNama(opd.getNamaOpd())
                ));

        Map<String, List<Bidang>> bidangMap = seluruhBidang.stream()
                .collect(Collectors.groupingBy(
                        bidang -> bidang.getOpd().getId()
                                + "::"
                                + normalisasiNama(bidang.getNamaBidang())
                ));

        List<OrganisasiSotkNodeDto> hasil = new ArrayList<>();

        if (rootData.isArray()) {

            for (JsonNode node : rootData) {

                OrganisasiSotkNodeDto dto = buildSotkNode(
                        node,
                        null,
                        opdMap,
                        bidangMap
                );

                if (dto != null) {
                    hasil.add(dto);
                }
            }

        } else if (rootData.isObject()) {

            OrganisasiSotkNodeDto dto = buildSotkNode(
                    rootData,
                    null,
                    opdMap,
                    bidangMap
            );

            if (dto != null) {
                hasil.add(dto);
            }
        }

        return hasil;
    }

    private OrganisasiSotkNodeDto buildSotkNode(
            JsonNode source,
            Opd currentOpd,
            Map<String, List<Opd>> opdMap,
            Map<String, List<Bidang>> bidangMap) {

        if (source == null || source.isNull()) {
            return null;
        }

        String kode = getText(source, "kode");
        String nama = getText(source, "nama");
        String tipeApi = getText(source, "tipe");

        if (nama == null || nama.isBlank()) {
            return null;
        }

        String tipe = tipeApi == null
                ? "UNIT"
                : tipeApi.trim().toUpperCase(Locale.ROOT);

        Opd opdAktif = currentOpd;
        Long bidangId = null;

        if ("INSTANSI".equals(tipe)) {

            List<Opd> kandidatOpd =
                    opdMap.getOrDefault(normalisasiNama(nama), List.of());

            if (kandidatOpd.size() == 1) {
                opdAktif = kandidatOpd.get(0);
                tipe = "OPD";
            } else {
                opdAktif = null;
            }
        }

        if ("UNIT".equals(tipe) && opdAktif != null) {

            String key = opdAktif.getId()
                    + "::"
                    + normalisasiNama(nama);

            List<Bidang> kandidatBidang =
                    bidangMap.getOrDefault(key, List.of());

            if (kandidatBidang.size() == 1) {
                bidangId = kandidatBidang.get(0).getId();
                tipe = "BIDANG";
            }
        }

        OrganisasiSotkNodeDto dto = OrganisasiSotkNodeDto.builder()
                .id(kode)
                .nama(nama)
                .tipe(tipe)
                .bidangId(bidangId)
                .children(new ArrayList<>())
                .build();

        JsonNode children = source.get("children");

        if (children != null && children.isArray()) {

            for (JsonNode child : children) {

                OrganisasiSotkNodeDto childDto = buildSotkNode(
                        child,
                        opdAktif,
                        opdMap,
                        bidangMap
                );

                if (childDto != null) {
                    dto.getChildren().add(childDto);
                }
            }
        }

        return dto;
    }

    private String normalisasiNama(String nama) {

        if (nama == null) {
            return "";
        }

        String hasil = Normalizer.normalize(
                nama,
                Normalizer.Form.NFD
        );

        hasil = hasil.replaceAll("\\p{M}", "");

        return hasil.toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9]", "");
    }

    private String getText(JsonNode node, String field) {

        JsonNode value = node.get(field);

        if (value == null || value.isNull()) {
            return null;
        }

        return value.asText();
    }

    // =========================================================
    // 3. DATA PERSONAL
    // =========================================================

    @Override
    @Transactional(readOnly = true)
    public List<OrganisasiPersonalDto> getPersonal(Long bidangId) {

        return jabatanStrukturRepository
                .findByBidangIdOrderByJabatan(bidangId)
                .stream()
                .map(this::toPersonalDto)
                .toList();
    }

    private OrganisasiPersonalDto toPersonalDto(JabatanStruktur js) {

        return OrganisasiPersonalDto.builder()
                .id(js.getId())
                .nama(js.getNamaDummy())
                .jabatan(js.getJabatan().name())
                .username(js.getUsername())
                .nip(js.getNip())
                .email(js.getEmail())
                .noHp(js.getNoHp())
                .build();
    }

    // =========================================================
    // 4. BREADCRUMB
    // =========================================================

    @Override
    @Transactional(readOnly = true)
    public OrganisasiBreadcrumbDto getBreadcrumb(String tipe, Long id) {

        if (tipe == null || id == null) {
            return null;
        }

        String t = tipe.trim().toUpperCase(Locale.ROOT);

        switch (t) {

            case "PROVINSI":
            case "KABUPATEN":
            case "KOTA": {

                Wilayah wilayah = wilayahRepository.findById(id)
                        .orElse(null);

                if (wilayah == null) {
                    return null;
                }

                List<String> path = new ArrayList<>();
                Wilayah cursor = wilayah;

                while (cursor != null) {
                    path.add(0, cursor.getNama());
                    cursor = cursor.getParent();
                }

                return buildBreadcrumbDto(path);
            }

            case "OPD": {

                Opd opd = opdRepository.findById(id)
                        .orElse(null);

                if (opd == null) {
                    return null;
                }

                List<String> path = new ArrayList<>();
                path.add(opd.getNamaOpd());

                Wilayah cursor = opd.getWilayah();

                while (cursor != null) {
                    path.add(0, cursor.getNama());
                    cursor = cursor.getParent();
                }

                return buildBreadcrumbDto(path);
            }

            case "BIDANG": {

                Bidang bidang = bidangRepository.findById(id)
                        .orElse(null);

                if (bidang == null) {
                    return null;
                }

                List<String> path = new ArrayList<>();
                path.add(bidang.getNamaBidang());

                Opd opd = bidang.getOpd();
                path.add(0, opd.getNamaOpd());

                Wilayah cursor = opd.getWilayah();

                while (cursor != null) {
                    path.add(0, cursor.getNama());
                    cursor = cursor.getParent();
                }

                return buildBreadcrumbDto(path);
            }

            default:
                return null;
        }
    }

    private OrganisasiBreadcrumbDto buildBreadcrumbDto(
            List<String> path) {

        String display = String.join(" › ", path);

        return OrganisasiBreadcrumbDto.builder()
                .path(path)
                .display(display)
                .build();
    }

    // =========================================================
    // 5. MEMBANGUN TREE WILAYAH LOKAL
    // =========================================================

    private OrganisasiTreeNodeDto buildWilayahNode(Wilayah wilayah) {

        OrganisasiTreeNodeDto node =
                new OrganisasiTreeNodeDto();

        node.setId(wilayah.getId().toString());
        node.setNama(wilayah.getNama());
        node.setTipe(wilayah.getTipe().name());

        List<Wilayah> childWilayah =
                wilayahRepository.findByParentIdOrderByNama(
                        wilayah.getId()
                );

        List<OrganisasiTreeNodeDto> children =
                childWilayah.stream()
                        .map(this::buildWilayahNode)
                        .toList();

        List<Opd> opds =
                opdRepository.findByWilayahIdOrderByNamaOpd(
                        wilayah.getId()
                );

        List<OrganisasiTreeNodeDto> opdNodes =
                opds.stream()
                        .map(this::buildOpdNode)
                        .toList();

        node.setChildren(mergeLists(children, opdNodes));

        return node;
    }

    private OrganisasiTreeNodeDto buildOpdNode(Opd opd) {

        OrganisasiTreeNodeDto node =
                new OrganisasiTreeNodeDto();

        node.setId(opd.getId().toString());
        node.setNama(opd.getNamaOpd());
        node.setTipe("OPD");

        List<Bidang> bidangList =
                bidangRepository.findByOpdIdOrderByNamaBidang(
                        opd.getId()
                );

        List<OrganisasiTreeNodeDto> bidangNodes =
                bidangList.stream()
                        .map(this::buildBidangNode)
                        .toList();

        node.setChildren(bidangNodes);

        return node;
    }

    private OrganisasiTreeNodeDto buildBidangNode(Bidang bidang) {

        OrganisasiTreeNodeDto node =
                new OrganisasiTreeNodeDto();

        node.setId(bidang.getId().toString());
        node.setNama(bidang.getNamaBidang());
        node.setTipe("BIDANG");
        node.setChildren(List.of());

        return node;
    }

    private List<OrganisasiTreeNodeDto> mergeLists(
            List<OrganisasiTreeNodeDto> a,
            List<OrganisasiTreeNodeDto> b) {

        return java.util.stream.Stream
                .concat(a.stream(), b.stream())
                .toList();
    }

    // =========================================================
    // 6. CREATE PERSONAL
    // =========================================================

    @Override
    @Transactional
    public OrganisasiPersonalDto createPersonal(
            Long bidangId,
            OrganisasiPersonalRequestDto dto) {

        Bidang bidang = bidangRepository.findById(bidangId)
                .orElseThrow(() ->
                        new ResourceNotFoundException(
                                "Bidang tidak ditemukan dengan id: "
                                        + bidangId
                        )
                );

        if (jabatanStrukturRepository.existsByUsername(
                dto.getUsername())) {

            throw new IllegalArgumentException(
                    "Username sudah digunakan: "
                            + dto.getUsername()
            );
        }

        Jabatan jabatanEnum;

        try {
            jabatanEnum = Jabatan.valueOf(
                    dto.getJabatan().toUpperCase(Locale.ROOT)
            );
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException(
                    "Jabatan tidak valid: " + dto.getJabatan()
            );
        }

        JabatanStruktur js = JabatanStruktur.builder()
                .bidang(bidang)
                .namaDummy(dto.getNama())
                .jabatan(jabatanEnum)
                .username(dto.getUsername())
                .nip(dto.getNip())
                .email(dto.getEmail())
                .noHp(dto.getNoHp())
                .build();

        js = jabatanStrukturRepository.save(js);

        return toPersonalDto(js);
    }

    // =========================================================
    // 7. UPDATE PERSONAL
    // =========================================================

    @Override
    @Transactional
    public OrganisasiPersonalDto updatePersonal(
            Long id,
            OrganisasiPersonalRequestDto dto) {

        JabatanStruktur js = jabatanStrukturRepository.findById(id)
                .orElseThrow(() ->
                        new ResourceNotFoundException(
                                "Personel tidak ditemukan dengan id: "
                                        + id
                        )
                );

        if (jabatanStrukturRepository
                .existsByUsernameAndIdNot(dto.getUsername(), id)) {

            throw new IllegalArgumentException(
                    "Username sudah digunakan: "
                            + dto.getUsername()
            );
        }

        Jabatan jabatanEnum;

        try {
            jabatanEnum = Jabatan.valueOf(
                    dto.getJabatan().toUpperCase(Locale.ROOT)
            );
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException(
                    "Jabatan tidak valid: " + dto.getJabatan()
            );
        }

        js.setNamaDummy(dto.getNama());
        js.setJabatan(jabatanEnum);
        js.setUsername(dto.getUsername());
        js.setNip(dto.getNip());
        js.setEmail(dto.getEmail());
        js.setNoHp(dto.getNoHp());

        js = jabatanStrukturRepository.save(js);

        return toPersonalDto(js);
    }

    // =========================================================
    // 8. DELETE PERSONAL
    // =========================================================

    @Override
    @Transactional
    public void deletePersonal(Long id) {

        if (!jabatanStrukturRepository.existsById(id)) {

            throw new ResourceNotFoundException(
                    "Personel tidak ditemukan dengan id: " + id
            );
        }

        jabatanStrukturRepository.deleteById(id);
    }

    // =========================================================
    // 9. SEARCH ORGANISASI DAN PERSONAL
    // =========================================================

    @Override
    @Transactional(readOnly = true)
    public List<OrganisasiSearchResultDto> search(String keyword) {

        if (keyword == null || keyword.trim().length() < 2) {
            return List.of();
        }

        List<OrganisasiSearchResultDto> results =
                new ArrayList<>();

        String searchKw = keyword.trim();

        // Search wilayah
        List<Wilayah> wilayahList =
                wilayahRepository.findByNamaContainingIgnoreCase(
                        searchKw
                );

        for (Wilayah w : wilayahList) {

            OrganisasiBreadcrumbDto breadcrumb =
                    getBreadcrumb(
                            w.getTipe().name(),
                            w.getId()
                    );

            results.add(
                    OrganisasiSearchResultDto.builder()
                            .id(w.getId())
                            .nama(w.getNama())
                            .tipe(w.getTipe().name())
                            .path(
                                    breadcrumb != null
                                            ? breadcrumb.getDisplay()
                                            : w.getNama()
                            )
                            .build()
            );
        }

        // Search OPD
        List<Opd> opdList =
                opdRepository.findByNamaOpdContainingIgnoreCase(
                        searchKw
                );

        for (Opd o : opdList) {

            OrganisasiBreadcrumbDto breadcrumb =
                    getBreadcrumb("OPD", o.getId());

            results.add(
                    OrganisasiSearchResultDto.builder()
                            .id(o.getId())
                            .nama(o.getNamaOpd())
                            .tipe("OPD")
                            .path(
                                    breadcrumb != null
                                            ? breadcrumb.getDisplay()
                                            : o.getNamaOpd()
                            )
                            .build()
            );
        }

        // Search Bidang
        List<Bidang> bidangList =
                bidangRepository.findByNamaBidangContainingIgnoreCase(
                        searchKw
                );

        for (Bidang b : bidangList) {

            OrganisasiBreadcrumbDto breadcrumb =
                    getBreadcrumb("BIDANG", b.getId());

            results.add(
                    OrganisasiSearchResultDto.builder()
                            .id(b.getId())
                            .nama(b.getNamaBidang())
                            .tipe("BIDANG")
                            .path(
                                    breadcrumb != null
                                            ? breadcrumb.getDisplay()
                                            : b.getNamaBidang()
                            )
                            .bidangId(b.getId())
                            .build()
            );
        }

        // Search Personal
        List<Jabatan> matchingJabatans =
                new ArrayList<>();

        for (Jabatan j : Jabatan.values()) {

            if (j.name()
                    .toLowerCase(Locale.ROOT)
                    .replace("_", " ")
                    .contains(searchKw.toLowerCase(Locale.ROOT))) {

                matchingJabatans.add(j);
            }
        }

        List<JabatanStruktur> personalList =
                jabatanStrukturRepository
                        .findByNamaDummyContainingIgnoreCaseOrNipContainingIgnoreCaseOrJabatanIn(
                                searchKw,
                                searchKw,
                                matchingJabatans.isEmpty()
                                        ? null
                                        : matchingJabatans
                        );

        for (JabatanStruktur p : personalList) {

            Bidang b = p.getBidang();

            OrganisasiBreadcrumbDto breadcrumb =
                    getBreadcrumb("BIDANG", b.getId());

            results.add(
                    OrganisasiSearchResultDto.builder()
                            .id(p.getId())
                            .nama(p.getNamaDummy())
                            .tipe("PERSONAL")
                            .path(
                                    breadcrumb != null
                                            ? breadcrumb.getDisplay()
                                            : b.getNamaBidang()
                            )
                            .bidangId(b.getId())
                            .jabatan(p.getJabatan().name())
                            .nip(p.getNip())
                            .build()
            );
        }

        // Maksimal 50 hasil pencarian
        if (results.size() > 50) {
            return results.subList(0, 50);
        }

        return results;
    }
}