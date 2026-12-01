package com.gathercart.dto;

import com.gathercart.exception.BusinessException;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.security.SecureRandom;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SubmitUtrRequest {

    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    @NotBlank(message = "UTR reference is required")
    @Pattern(regexp = "^\\d{12}$", message = "UTR reference must be a valid 12-digit number")
    private String utrReference;

    public static String normalizeAndValidate(String utrReference) {
        String cleaned = utrReference != null ? utrReference.trim() : "";
        if (!cleaned.matches("^\\d{12}$")) {
            throw new BusinessException("Please enter a valid 12-digit UTR reference number");
        }
        return cleaned;
    }

    public static String generatePickupPin() {
        return "PKP-" + (1000 + SECURE_RANDOM.nextInt(9000));
    }
}
