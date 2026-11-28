package org.example.support;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.example.model.User;
import org.example.storage.UserRepository;

/** Хранилище для unit-тестов сервиса. */
public final class InMemoryUserRepository implements UserRepository {

    private final Map<String, User> users = new LinkedHashMap<>();

    @Override
    public boolean existsByLogin(String login) {
        return users.containsKey(login);
    }

    @Override
    public Optional<User> findByLogin(String login) {
        return Optional.ofNullable(users.get(login));
    }

    @Override
    public List<User> findAll() {
        return List.copyOf(users.values());
    }

    @Override
    public void reload() {
        // Данные уже в памяти.
    }

    @Override
    public void save(User user) {
        users.put(user.login(), user);
    }

    @Override
    public void saveAll(Collection<User> users) {
        this.users.clear();
        users.forEach(user -> this.users.put(user.login(), user));
    }

    @Override
    public String loadError() {
        return null;
    }
}
