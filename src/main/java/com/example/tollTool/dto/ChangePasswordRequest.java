package com.example.tollTool.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;
import lombok.ToString;

@Data
public class ChangePasswordRequest {
    @NotBlank @Size(max = 72)
    @ToString.Exclude @JsonProperty(access = JsonProperty.Access.WRITE_ONLY)
    private String currentPassword;
    @NotBlank @Size(min = 8, max = 72)
    @Pattern(regexp = "^(?=.*[a-z])(?=.*[A-Z])(?=.*\\d)(?=.*[@$!%*?&])[A-Za-z\\d@$!%*?&].*$")
    @ToString.Exclude @JsonProperty(access = JsonProperty.Access.WRITE_ONLY)
    private String newPassword;
}
