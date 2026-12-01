package com.sitandi.config;

import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.authentication.AuthenticationProvider;
import org.springframework.security.authentication.AuthenticationServiceException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

import com.sitandi.dto.TndeLoginResponseDto;
import com.sitandi.dto.TndeUserDataDto;
import com.sitandi.exception.TndeLoginException;
import com.sitandi.model.Role;
import com.sitandi.service.AuthService;

/**
 * AuthenticationProvider untuk login menggunakan akun TNDE.
 */
public class TndeAuthenticationProvider implements AuthenticationProvider {

    private static final Logger log =
            LoggerFactory.getLogger(TndeAuthenticationProvider.class);

    private final AuthService authService;

    public TndeAuthenticationProvider(AuthService authService) {
        this.authService = authService;
    }

    @Override
    public Authentication authenticate(Authentication authentication)
            throws AuthenticationException {

        String username = authentication.getName();

        Object credentials = authentication.getCredentials();

        String password =
                credentials == null
                        ? ""
                        : credentials.toString();

        log.info(
                "[TNDE Provider] Mencoba login TNDE untuk user: '{}'",
                username
        );

        try {

            /*
             * Login ke server TNDE.
             */
            TndeLoginResponseDto response =
                    authService.loginTnde(
                            username,
                            password
                    );

            /*
             * Validasi response.
             */
            if (response == null) {
                throw new AuthenticationServiceException(
                        "Response login TNDE kosong"
                );
            }

            if (!response.isSuccess()) {
                throw new BadCredentialsException(
                        response.getMessage() != null
                                ? response.getMessage()
                                : "Login TNDE gagal"
                );
            }

            if (response.getData() == null
                    || response.getData().getUser() == null) {

                throw new AuthenticationServiceException(
                        "Data pengguna TNDE tidak ditemukan"
                );
            }

            /*
             * Ambil data user asli dari response TNDE.
             */
            TndeUserDataDto user =
                    response.getData().getUser();

            /*
             * DEBUG SEMENTARA:
             * Menampilkan level asli akun TNDE.
             *
             * Ini diperlukan untuk mengetahui mapping role yang tepat
             * karena /admin/** membutuhkan ROLE_ADMIN.
             */
            System.out.println();
            System.out.println("================================");
            System.out.println("=== DATA USER TNDE =============");
            System.out.println("USERNAME   : " + user.getUsername());
            System.out.println("NAMA       : " + user.getNama());
            System.out.println("LEVEL ID   : " + user.getLevelId());
            System.out.println("LEVEL NAME : " + user.getLevelName());
            System.out.println("================================");
            System.out.println();

            /*
             * Mapping level TNDE menjadi role SITANDI.
             */
            String levelName =
                    user.getLevelName();

            Role role =
                    mapLevelNameToRole(levelName);

            System.out.println(
                    "ROLE SITANDI: ROLE_" + role.name()
            );
            System.out.println(
                    "================================"
            );

            /*
             * Bentuk authority Spring Security.
             */
            GrantedAuthority authority =
                    new SimpleGrantedAuthority(
                            "ROLE_" + role.name()
                    );

            UsernamePasswordAuthenticationToken token =
                    new UsernamePasswordAuthenticationToken(
                            username,
                            null,
                            List.of(authority)
                    );

            /*
             * Simpan data login TNDE, termasuk JWT TNDE,
             * pada details Authentication.
             *
             * Data ini nantinya dibaca oleh
             * JwtLoginSuccessHandler.
             */
            token.setDetails(response.getData());

            log.info(
                    "[TNDE Provider] Login TNDE BERHASIL untuk user: '{}' dengan role '{}'",
                    username,
                    role.name()
            );

            return token;

        } 
catch (TndeLoginException ex) {

    log.warn(
            "[TNDE Provider] Login TNDE gagal untuk user '{}'. Mencoba autentikasi lokal: {}",
            username,
            ex.getMessage()
    );

    return null;
}

    }

    @Override
    public boolean supports(Class<?> authentication) {

        return UsernamePasswordAuthenticationToken.class
                .isAssignableFrom(authentication);
    }

    /**
     * Mapping level user TNDE ke role aplikasi SITANDI.
     *
     * Untuk sementara:
     * - level yang mengandung "admin" -> ADMIN
     * - selain itu -> USER
     *
     * Mapping final akan disesuaikan setelah level asli
     * dari akun TNDE diketahui.
     */
    private Role mapLevelNameToRole(String levelName) {

        if (levelName == null
                || levelName.isBlank()) {

            return Role.USER;
        }

        String lower =
                levelName
                        .trim()
                        .toLowerCase();

        if (lower.contains("admin")) {
            return Role.ADMIN;
        }

        return Role.USER;
    }
}