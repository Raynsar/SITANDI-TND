
package com.sitandi.service;

import java.util.List;

import com.sitandi.dto.OrganisasiBreadcrumbDto;
import com.sitandi.dto.OrganisasiPersonalDto;
import com.sitandi.dto.OrganisasiPersonalRequestDto;
import com.sitandi.dto.OrganisasiSearchResultDto;
import com.sitandi.dto.OrganisasiSotkNodeDto;
import com.sitandi.dto.OrganisasiTreeNodeDto;

public interface OrganisasiService {

    List<OrganisasiTreeNodeDto> getTree();

    List<OrganisasiSotkNodeDto> getSotkTree();

    OrganisasiTreeNodeDto getWilayahWithChildren(Long wilayahId);

    List<OrganisasiPersonalDto> getPersonal(Long bidangId);

    OrganisasiBreadcrumbDto getBreadcrumb(String tipe, Long id);

    OrganisasiPersonalDto createPersonal(
            Long bidangId,
            OrganisasiPersonalRequestDto dto);

    OrganisasiPersonalDto updatePersonal(
            Long id,
            OrganisasiPersonalRequestDto dto);

    void deletePersonal(Long id);

    List<OrganisasiSearchResultDto> search(String keyword);
}
