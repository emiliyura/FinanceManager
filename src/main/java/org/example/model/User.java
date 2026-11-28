package org.example.model;

import java.util.Objects;

/** Пользователь приложения с привязанным кошельком. */
public final class User {

    private final String login;
    private final String passwordHash;
    private final Wallet wallet;

    public User(String login, String passwordHash, Wallet wallet) {
        if (login == null || login.isBlank()) {
            throw new IllegalArgumentException("логин не может быть пустым");
        }
        this.login = login.trim();
        this.passwordHash = Objects.requireNonNull(passwordHash, "passwordHash");
        this.wallet = Objects.requireNonNull(wallet, "wallet");
    }

    public String login() {
        return login;
    }

    public String passwordHash() {
        return passwordHash;
    }

    public Wallet wallet() {
        return wallet;
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof User user && login.equals(user.login);
    }

    @Override
    public int hashCode() {
        return login.hashCode();
    }
}
