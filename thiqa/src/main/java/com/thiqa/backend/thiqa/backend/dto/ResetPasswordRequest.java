package com.thiqa.backend.thiqa.backend.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record ResetPasswordRequest(
    @NotBlank(message = "Email is required") @Email(message = "Enter a valid email address") String email,
    @NotBlank(message = "Code is required") @Pattern(regexp = "^\\d{4}$", message = "Enter the 4-digit code") String code,
    @NotBlank(message = "Password is required") @Size(min = 6, message = "Password must be at least 6 characters") String password) {
}
