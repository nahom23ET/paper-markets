package com.papermarkets.user;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

@Entity
@Table(name = "users")
public class User {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  private String username;

  /** Null for accounts nobody can log in to. */
  private String passwordHash;

  @Enumerated(EnumType.STRING)
  private UserKind kind;

  private Instant createdAt;

  protected User() {}

  User(UserKind kind, String username, String passwordHash, Instant createdAt) {
    this.kind = kind;
    this.username = username;
    this.passwordHash = passwordHash;
    this.createdAt = createdAt;
  }

  public Long getId() {
    return id;
  }

  public String getUsername() {
    return username;
  }

  UserKind getKind() {
    return kind;
  }

  String getPasswordHash() {
    return passwordHash;
  }
}
