package com.librarydesk.security;

import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

/**
 * CLI helper to generate BCrypt password hashes for application.properties.
 * Usage: mvn -q exec:java -Dexec.mainClass=com.librarydesk.security.PasswordHashGenerator -Dexec.args="yourPassword"
 */
public class PasswordHashGenerator {

    public static void main(String[] args) {
        if (args.length == 0) {
            System.out.println("Usage: PasswordHashGenerator <password>");
            return;
        }
        BCryptPasswordEncoder encoder = new BCryptPasswordEncoder();
        for (String raw : args) {
            System.out.println(encoder.encode(raw));
        }
    }
}
