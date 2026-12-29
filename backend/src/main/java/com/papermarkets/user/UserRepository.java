package com.papermarkets.user;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

interface UserRepository extends JpaRepository<User, Long> {

  @Query("select u from User u where lower(u.username) = lower(:username)")
  Optional<User> findByUsername(String username);
}
