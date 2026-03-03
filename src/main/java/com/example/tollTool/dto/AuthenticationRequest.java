package com.example.tollTool.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Request DTO for user authentication.
 * Contains credentials for login.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AuthenticationRequest {

    @NotBlank(message = "Email or username is required")
    @Size(max = 100, message = "Email or username cannot exceed 100 characters")
    private String emailOrUsername;

    @NotBlank(message = "Password is required")
    @Size(min = 6, max = 100, message = "Password must be between 6 and 100 characters")
    private String password;

    /**
     * Check if the input is an email address
     * @return true if input contains @ symbol
     */
    public boolean isEmail() {
        return emailOrUsername != null && emailOrUsername.contains("@");
    }

    /**
     * Get the email if input is email, otherwise return null
     * @return email or null
     */
    public String getEmail() {
        return isEmail() ? emailOrUsername : null;
    }

    /**
     * Get the username if input is not email, otherwise return null
     * @return username or null
     */
    public String getUsername() {
        return !isEmail() ? emailOrUsername : null;
    }
}