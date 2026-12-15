package com.orelse.evmobility.modules.auth.dto.request;

import jakarta.validation.constraints.NotBlank;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class CreateOrganizationRequest {

    @NotBlank(message = "orgCode is required")
    private String orgCode;

    @NotBlank(message = "name is required")
    private String name;

    private String description;

    /** Optional; defaults to CPO. */
    @jakarta.validation.constraints.Pattern(regexp = "PLATFORM|CPO|HOST_BUSINESS|DISCOM|FLEET",
            message = "orgType must be one of PLATFORM, CPO, HOST_BUSINESS, DISCOM, FLEET")
    private String orgType;
}
