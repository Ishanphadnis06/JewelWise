package com.jewelwise.auth;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record BootstrapAdminRequest(
        @NotBlank(message = "Administrator name is required.")
        @Size(min = 2, max = 120, message = "Administrator name must be between 2 and 120 characters.")
        String fullName,

        @NotBlank(message = "Administrator email is required.")
        @Email(message = "Please enter a valid email address.")
        @Size(max = 160)
        String email,

        @NotBlank(message = "Administrator password is required.")
        @Size(min = 8, max = 128, message = "Password must be between 8 and 128 characters.")
        String password
) {}
