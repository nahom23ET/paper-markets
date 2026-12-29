package com.papermarkets.user.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record LoginRequest(
    @NotBlank(message = "Enter your username.") @Size(max = 20, message = "That is too long.")
        String username,
    @NotBlank(message = "Enter your password.") @Size(max = 72, message = "That is too long.")
        String password) {

  @Override
  public String toString() {
    return "LoginRequest[username=" + username + "]";
  }
}
