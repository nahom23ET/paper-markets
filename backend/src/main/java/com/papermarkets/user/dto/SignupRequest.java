package com.papermarkets.user.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record SignupRequest(
    @NotNull(message = "Choose a username.")
        @Pattern(
            regexp = "[A-Za-z0-9_]{3,20}",
            message = "Use 3 to 20 letters, digits or underscores.")
        String username,
    @NotNull(message = "Choose a password.")
        @Size(min = 10, max = 72, message = "Use 10 to 72 characters.")
        String password) {

  /** Records print their fields by default, and a password must never reach a log. */
  @Override
  public String toString() {
    return "SignupRequest[username=" + username + "]";
  }
}
