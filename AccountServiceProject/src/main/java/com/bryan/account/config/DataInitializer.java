package com.bryan.account.config;

import com.bryan.account.entity.Account;
import com.bryan.account.entity.Role;
import com.bryan.account.repository.AccountRepository;
import com.bryan.account.repository.RoleRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.CommandLineRunner;
import org.springframework.lang.NonNull;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Component;

@Component
public class DataInitializer implements CommandLineRunner {

    @Autowired
    private AccountRepository accountRepository;

    @Autowired
    private RoleRepository roleRepository;

    @Override
    public void run(@NonNull String... args) {
        // Skip if data exists
        if (roleRepository.count() > 0 || accountRepository.count() > 0) {
            System.out.println("Data already exists, skipping initialization");
            return;
        }

        // Create roles
        Role adminRole = new Role();
        adminRole.setRoleName("ADMIN");
        roleRepository.save(adminRole);

        Role userRole = new Role();
        userRole.setRoleName("USER");
        roleRepository.save(userRole);

        // Password encoder
        BCryptPasswordEncoder encoder = new BCryptPasswordEncoder();

        // Create accounts with encoded passwords
        Account admin = new Account();
        admin.setAccountName("admin");
        admin.setEmail("admin@example.com");
        admin.setPassword(encoder.encode("admin123"));
        admin.setRole(adminRole);
        accountRepository.save(admin);

        Account user = new Account();
        user.setAccountName("user");
        user.setEmail("user@example.com");
        user.setPassword(encoder.encode("user123"));
        user.setRole(userRole);
        accountRepository.save(user);

        System.out.println("Data initialized successfully");
    }
}
