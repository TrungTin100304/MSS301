package com.bryan.account.repository;

import com.bryan.account.entity.Account;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface AccountRepository extends JpaRepository<Account, Integer> {
    Optional<Account> findByEmail(String email);

    Optional<Account> findByAccountName(String accountName);

    List<Account> findByRoleRoleId(Integer roleId);

    List<Account> findByEmailContaining(String emailPattern);

    boolean existsByEmail(String email);
}
