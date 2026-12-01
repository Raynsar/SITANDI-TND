package com.sitandi.service.impl;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sitandi.dto.GantiPasswordRequestDto;
import com.sitandi.dto.PenggunaDto;
import com.sitandi.dto.RegisterRequestDto;
import com.sitandi.dto.TndeLoginRequestDto;
import com.sitandi.dto.TndeLoginResponseDto;
import com.sitandi.dto.TndeUserDataDto;
import com.sitandi.exception.ResourceNotFoundException;
import com.sitandi.exception.TndeLoginException;
import com.sitandi.model.Pengguna;
import com.sitandi.model.Role;
import com.sitandi.repository.PenggunaRepository;
import com.sitandi.service.AuthService;

/**
 * Implementasi otentikasi dan pengelolaan akun.
 */
@Service
public class AuthServiceImpl implements AuthService {

    private final PenggunaRepository penggunaRepository;
    private final PasswordEncoder passwordEncoder;
    private final ObjectMapper objectMapper;
    private final String tndeLoginUrl;

    public AuthServiceImpl(
            PenggunaRepository penggunaRepository,
            PasswordEncoder passwordEncoder,
            ObjectMapper objectMapper,
            @Value("${tnde.login-url:http://192.168.1.131:1323/api/login}")
            String tndeLoginUrl) {

        this.penggunaRepository = penggunaRepository;
        this.passwordEncoder = passwordEncoder;
        this.objectMapper = objectMapper;
        this.tndeLoginUrl = tndeLoginUrl;
    }

    @Override
    public Pengguna getByUsername(String username) {
        return penggunaRepository.findByUsername(username)
                .orElseThrow(() ->
                        new UsernameNotFoundException(
                                "Pengguna tidak ditemukan: " + username
                        )
                );
    }

    /**
     * Login menggunakan akun TNDE.
     *
     * Request TNDE menggunakan Java HttpClient.
     * Tidak lagi menggunakan RestTemplate karena request RestTemplate
     * sebelumnya mendapatkan response 403 dari Sophos, sedangkan
     * Java HttpClient berhasil mengakses endpoint TNDE.
     */
    @Override
    @Transactional
    public TndeLoginResponseDto loginTnde(
            String username,
            String password) {

        if (!StringUtils.hasText(username)) {
            throw new TndeLoginException(
                    "Username TNDE wajib diisi"
            );
        }

        if (!StringUtils.hasText(password)) {
            throw new TndeLoginException(
                    "Password TNDE wajib diisi"
            );
        }

        try {

            /*
             * Bentuk request body:
             *
             * {
             *   "username": "...",
             *   "password": "..."
             * }
             */
            TndeLoginRequestDto requestDto =
                    TndeLoginRequestDto.builder()
                            .username(username)
                            .password(password)
                            .build();

            String requestBody =
                    objectMapper.writeValueAsString(requestDto);

            /*
             * HttpClient ini menggunakan mekanisme yang sama
             * dengan TestTnde.java yang berhasil mengakses
             * endpoint TNDE.
             */
            HttpClient client =
                    HttpClient.newBuilder()
                            .connectTimeout(
                                    Duration.ofSeconds(30)
                            )
                            .build();

            HttpRequest request =
                    HttpRequest.newBuilder()
                            .uri(URI.create(tndeLoginUrl))
                            .timeout(Duration.ofSeconds(30))
                            .header(
                                    "Content-Type",
                                    "application/json"
                            )
                            .header(
                                    "Accept",
                                    "application/json"
                            )
                            .POST(
                                    HttpRequest.BodyPublishers
                                            .ofString(requestBody)
                            )
                            .build();

            System.out.println(
                    "=== REQUEST LOGIN TNDE ==="
            );
            System.out.println(
                    "URL      : " + tndeLoginUrl
            );
            System.out.println(
                    "USERNAME : " + username
            );

            /*
             * Kirim request ke TNDE.
             */
            HttpResponse<String> rawResponse =
                    client.send(
                            request,
                            HttpResponse.BodyHandlers.ofString()
                    );

            System.out.println(
                    "=== RESPONSE TNDE ==="
            );
            System.out.println(
                    "STATUS : " + rawResponse.statusCode()
            );
            System.out.println(
                    "BODY   : " + rawResponse.body()
            );
            System.out.println(
                    "====================="
            );

            /*
             * Pastikan HTTP status sukses.
             */
            if (rawResponse.statusCode() < 200
                    || rawResponse.statusCode() >= 300) {

                TndeLoginResponseDto errorResponse =
                        parseTndeResponse(
                                rawResponse.body()
                        );

                if (errorResponse != null
                        && StringUtils.hasText(
                                errorResponse.getMessage()
                        )) {

                    throw new TndeLoginException(
                            errorResponse.getMessage()
                    );
                }

                throw new TndeLoginException(
                        "TNDE HTTP "
                                + rawResponse.statusCode()
                                + ": "
                                + rawResponse.body()
                );
            }

            /*
             * Pastikan server memberikan body.
             */
            if (!StringUtils.hasText(
                    rawResponse.body()
            )) {

                throw new TndeLoginException(
                        "Server TNDE memberikan respons kosong"
                );
            }

            /*
             * Mapping JSON response TNDE ke DTO.
             */
            TndeLoginResponseDto response =
                    objectMapper.readValue(
                            rawResponse.body(),
                            TndeLoginResponseDto.class
                    );

            if (response == null) {
                throw new TndeLoginException(
                        "Server TNDE tidak memberikan respons"
                );
            }

            System.out.println(
                    "=== TNDE RESPONSE BERHASIL ==="
            );
            System.out.println(
                    "SUCCESS  : " + response.isSuccess()
            );
            System.out.println(
                    "MESSAGE  : " + response.getMessage()
            );

            /*
             * Cek status bisnis dari response TNDE.
             */
            if (!response.isSuccess()) {

                String message =
                        StringUtils.hasText(
                                response.getMessage()
                        )
                                ? response.getMessage()
                                : "Login TNDE gagal";

                throw new TndeLoginException(message);
            }

            /*
             * Pastikan data login tersedia.
             */
            if (response.getData() == null) {

                throw new TndeLoginException(
                        "Data login TNDE tidak ditemukan"
                );
            }

            /*
             * Pastikan token tersedia.
             */
            if (!StringUtils.hasText(
                    response.getData().getToken()
            )) {

                throw new TndeLoginException(
                        "Token TNDE tidak ditemukan"
                );
            }

            /*
             * Pastikan data user tersedia.
             */
            if (response.getData().getUser() == null) {

                throw new TndeLoginException(
                        "Data pengguna TNDE tidak ditemukan"
                );
            }

            TndeUserDataDto user =
                    response.getData().getUser();

            System.out.println(
                    "USERNAME : " + user.getUsername()
            );

            /*
             * Login TNDE berhasil.
             *
             * Sinkronkan pengguna TNDE ke database lokal
             * supaya pengguna tersebut juga dikenal SITANDI.
             */
            sinkronkanPengguna(user);

            System.out.println(
                    "=== LOGIN TNDE BERHASIL ==="
            );
            System.out.println(
                    "USERNAME : " + user.getUsername()
            );

            return response;

        } catch (TndeLoginException ex) {

            /*
             * Exception bisnis TNDE diteruskan apa adanya.
             */
            throw ex;

        } catch (java.net.http.HttpTimeoutException ex) {

            System.err.println(
                    "=== TNDE TIMEOUT ==="
            );
            System.err.println(
                    ex.getMessage()
            );

            throw new TndeLoginException(
                    "Koneksi ke server TNDE timeout",
                    ex
            );

        } catch (JsonProcessingException ex) {

            System.err.println(
                    "=== GAGAL MEMPROSES JSON TNDE ==="
            );
            System.err.println(
                    ex.getMessage()
            );

            throw new TndeLoginException(
                    "Gagal memproses JSON TNDE: "
                            + ex.getMessage(),
                    ex
            );

        } catch (IOException ex) {

            System.err.println(
                    "=== GAGAL MENGHUBUNGI TNDE ==="
            );
            System.err.println(
                    ex.getMessage()
            );

            throw new TndeLoginException(
                    "Gagal menghubungi server TNDE: "
                            + ex.getMessage(),
                    ex
            );

        } catch (InterruptedException ex) {

            Thread.currentThread().interrupt();

            System.err.println(
                    "=== REQUEST TNDE TERHENTI ==="
            );

            throw new TndeLoginException(
                    "Request ke server TNDE terhenti",
                    ex
            );
        }
    }

    /**
     * Membaca response TNDE apabila server mengembalikan
     * JSON dengan struktur TndeLoginResponseDto.
     */
    private TndeLoginResponseDto parseTndeResponse(
            String responseBody) {

        if (!StringUtils.hasText(responseBody)) {
            return null;
        }

        try {

            return objectMapper.readValue(
                    responseBody,
                    TndeLoginResponseDto.class
            );

        } catch (JsonProcessingException ex) {

            return null;
        }
    }

    /**
     * Sinkronisasi pengguna TNDE dengan database lokal SITANDI.
     *
     * Jika username sudah ada:
     * - nama diperbarui
     * - role diperbarui
     * - akun diaktifkan
     *
     * Jika belum ada:
     * - dibuat akun lokal baru
     * - password lokal dibuat random karena autentikasi
     *   menggunakan TNDE
     */
    private void sinkronkanPengguna(
            TndeUserDataDto user) {

        if (user == null
                || !StringUtils.hasText(
                        user.getUsername()
                )) {

            throw new TndeLoginException(
                    "Data pengguna TNDE tidak valid"
            );
        }

        Role role =
                mapLevelNameToRole(
                        user.getLevelName()
                );

        penggunaRepository
                .findByUsername(
                        user.getUsername()
                )
                .map(existing -> {

                    existing.setNama(
                            user.getNama()
                    );

                    existing.setRole(role);

                    /*
                     * Karena pengguna berhasil login
                     * melalui TNDE, akun lokal dianggap aktif.
                     */
                    existing.setAktif(true);

                    return penggunaRepository.save(
                            existing
                    );

                })
                .orElseGet(() ->

                        penggunaRepository.save(

                                Pengguna.builder()

                                        .nama(
                                                user.getNama()
                                        )

                                        .username(
                                                user.getUsername()
                                        )

                                        /*
                                         * Password lokal tidak digunakan
                                         * untuk autentikasi TNDE.
                                         */
                                        .password(
                                                passwordEncoder.encode(
                                                        UUID.randomUUID()
                                                                .toString()
                                                )
                                        )

                                        .role(role)

                                        .aktif(true)

                                        .build()
                        )
                );
    }

    /**
     * Mapping level pengguna dari TNDE ke role SITANDI.
     */
    private Role mapLevelNameToRole(
            String levelName) {

        if (!StringUtils.hasText(levelName)) {
            return Role.USER;
        }

        String normalized =
                levelName.trim()
                        .toLowerCase();

        if (normalized.contains("admin")) {
            return Role.ADMIN;
        }

        return Role.USER;
    }

    /**
     * Registrasi akun lokal SITANDI.
     */
    @Override
    @Transactional
    public PenggunaDto register(
            RegisterRequestDto request) {

        if (request == null) {

            throw new IllegalArgumentException(
                    "Data registrasi tidak boleh kosong"
            );
        }

        if (!StringUtils.hasText(
                request.getNama()
        )) {

            throw new IllegalArgumentException(
                    "Nama wajib diisi"
            );
        }

        if (!StringUtils.hasText(
                request.getUsername()
        )) {

            throw new IllegalArgumentException(
                    "Username wajib diisi"
            );
        }

        if (!StringUtils.hasText(
                request.getEmail()
        )) {

            throw new IllegalArgumentException(
                    "Email wajib diisi"
            );
        }

        if (!StringUtils.hasText(
                request.getPassword()
        )) {

            throw new IllegalArgumentException(
                    "Password wajib diisi"
            );
        }

        if (!request.getPassword().equals(
                request.getKonfirmasiPassword()
        )) {

            throw new IllegalArgumentException(
                    "Konfirmasi password tidak cocok"
            );
        }

        String username =
                request.getUsername().trim();

        if (penggunaRepository
                .existsByUsername(username)) {

            throw new IllegalArgumentException(
                    "Username sudah dipakai, "
                            + "silakan pilih yang lain"
            );
        }

        Pengguna pengguna =
                penggunaRepository.save(

                        Pengguna.builder()

                                .nama(
                                        request.getNama()
                                                .trim()
                                )

                                .username(username)

                                .email(
                                        request.getEmail()
                                                .trim()
                                )

                                .password(
                                        passwordEncoder.encode(
                                                request.getPassword()
                                        )
                                )

                                /*
                                 * Registrasi mandiri selalu USER.
                                 * Akun menunggu aktivasi admin.
                                 */
                                .role(Role.USER)

                                .aktif(false)

                                .build()
                );

        return toDto(pengguna);
    }

    /**
     * Mengubah password akun lokal.
     */
    @Override
    @Transactional
    public void gantiPassword(
            GantiPasswordRequestDto request,
            String username) {

        if (request == null) {

            throw new IllegalArgumentException(
                    "Data password tidak boleh kosong"
            );
        }

        if (!StringUtils.hasText(
                request.getPasswordLama()
        )) {

            throw new IllegalArgumentException(
                    "Password lama wajib diisi"
            );
        }

        if (!StringUtils.hasText(
                request.getPasswordBaru()
        )) {

            throw new IllegalArgumentException(
                    "Password baru wajib diisi"
            );
        }

        if (!request.getPasswordBaru().equals(
                request.getKonfirmasiPasswordBaru()
        )) {

            throw new IllegalArgumentException(
                    "Konfirmasi password baru tidak cocok"
            );
        }

        Pengguna pengguna =
                getByUsername(username);

        if (!passwordEncoder.matches(
                request.getPasswordLama(),
                pengguna.getPassword()
        )) {

            throw new IllegalArgumentException(
                    "Password lama salah"
            );
        }

        if (passwordEncoder.matches(
                request.getPasswordBaru(),
                pengguna.getPassword()
        )) {

            throw new IllegalArgumentException(
                    "Password baru tidak boleh sama "
                            + "dengan password lama"
            );
        }

        pengguna.setPassword(
                passwordEncoder.encode(
                        request.getPasswordBaru()
                )
        );

        penggunaRepository.save(pengguna);
    }

    /**
     * Daftar pengguna yang belum diaktifkan.
     */
    @Override
    @Transactional(readOnly = true)
    public List<PenggunaDto>
            daftarMenungguAktivasi() {

        return penggunaRepository
                .findByAktifFalseOrderByIdDesc()
                .stream()
                .map(this::toDto)
                .toList();
    }

    /**
     * Daftar seluruh pengguna.
     */
    @Override
    @Transactional(readOnly = true)
    public List<PenggunaDto>
            daftarSemuaPengguna() {

        return penggunaRepository
                .findAllByOrderByIdDesc()
                .stream()
                .map(this::toDto)
                .toList();
    }

    /**
     * Mengaktifkan pengguna.
     */
    @Override
    @Transactional
    public PenggunaDto aktifkan(
            Long penggunaId) {

        Pengguna pengguna =
                penggunaRepository
                        .findById(penggunaId)
                        .orElseThrow(() ->
                                new ResourceNotFoundException(
                                        "Pengguna tidak ditemukan: "
                                                + penggunaId
                                )
                        );

        pengguna.setAktif(true);

        return toDto(
                penggunaRepository.save(pengguna)
        );
    }

    /**
     * Menonaktifkan pengguna.
     */
    @Override
    @Transactional
    public PenggunaDto nonaktifkan(
            Long penggunaId,
            String usernamePelaku) {

        Pengguna pengguna =
                penggunaRepository
                        .findById(penggunaId)
                        .orElseThrow(() ->
                                new ResourceNotFoundException(
                                        "Pengguna tidak ditemukan: "
                                                + penggunaId
                                )
                        );

        /*
         * Pengguna tidak boleh menonaktifkan
         * akun miliknya sendiri.
         */
        if (pengguna.getUsername()
                .equals(usernamePelaku)) {

            throw new IllegalArgumentException(
                    "Anda tidak bisa menonaktifkan "
                            + "akun Anda sendiri"
            );
        }

        /*
         * Admin aktif terakhir tidak boleh dinonaktifkan.
         */
        if (pengguna.getRole() == Role.ADMIN
                && penggunaRepository
                        .countByRoleAndAktifTrue(
                                Role.ADMIN
                        ) <= 1) {

            throw new IllegalStateException(
                    "Tidak bisa menonaktifkan "
                            + "admin aktif terakhir"
            );
        }

        pengguna.setAktif(false);

        return toDto(
                penggunaRepository.save(pengguna)
        );
    }

    /**
     * Menghapus pengguna.
     */
    @Override
    @Transactional
    public void hapusPengguna(
            Long penggunaId,
            String usernamePelaku) {

        Pengguna pengguna =
                penggunaRepository
                        .findById(penggunaId)
                        .orElseThrow(() ->
                                new ResourceNotFoundException(
                                        "Pengguna tidak ditemukan: "
                                                + penggunaId
                                )
                        );

        /*
         * Pengguna tidak boleh menghapus
         * akun miliknya sendiri.
         */
        if (pengguna.getUsername()
                .equals(usernamePelaku)) {

            throw new IllegalArgumentException(
                    "Anda tidak bisa menghapus "
                            + "akun Anda sendiri"
            );
        }

        /*
         * Admin aktif terakhir tidak boleh dihapus.
         */
        if (pengguna.getRole() == Role.ADMIN
                && penggunaRepository
                        .countByRoleAndAktifTrue(
                                Role.ADMIN
                        ) <= 1) {

            throw new IllegalStateException(
                    "Tidak bisa menghapus "
                            + "admin aktif terakhir"
            );
        }

        penggunaRepository.delete(pengguna);
    }

    /**
     * Mengubah entity Pengguna menjadi PenggunaDto.
     */
    private PenggunaDto toDto(
            Pengguna pengguna) {

        return PenggunaDto.builder()

                .id(
                        pengguna.getId()
                )

                .nama(
                        pengguna.getNama()
                )

                .username(
                        pengguna.getUsername()
                )

                .email(
                        pengguna.getEmail()
                )

                .role(
                        pengguna.getRole() != null
                                ? pengguna.getRole().name()
                                : null
                )

                .aktif(
                        pengguna.isAktif()
                )

                .build();
    }
}