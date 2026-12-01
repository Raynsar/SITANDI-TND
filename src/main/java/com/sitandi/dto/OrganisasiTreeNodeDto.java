
package com.sitandi.dto;

import java.util.ArrayList;
import java.util.List;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class OrganisasiTreeNodeDto {

    private String id;
    private String nama;
    private String tipe;

    @Builder.Default
    private List<OrganisasiTreeNodeDto> children = new ArrayList<>();
}
