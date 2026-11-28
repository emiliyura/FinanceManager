package org.example.storage;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.example.model.User;
import org.example.util.FileWriterUtil;

/** Хранилище пользователей в одном JSON-файле. */
public final class JsonFileUserRepository implements UserRepository {

    private final Path file;
    private final Map<String, User> users = new LinkedHashMap<>();
    private String loadError;

    public JsonFileUserRepository(Path file) {
        this.file = file;
        reload();
    }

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
        if (!Files.exists(file)) {
            loadError = null;
            return;
        }
        try {
            String content = Files.readString(file, StandardCharsets.UTF_8);
            Map<String, Object> root = JsonCodec.object(JsonCodec.parse(content));
            List<User> loaded = UserJsonMapper.usersFromRoot(root);
            Map<String, User> fresh = new LinkedHashMap<>();
            loaded.forEach(user -> fresh.put(user.login(), user));
            users.clear();
            users.putAll(fresh);
            loadError = null;
        } catch (IOException | IllegalArgumentException exception) {
            loadError = "Не удалось загрузить данные из " + file + ": " + exception.getMessage();
            backupBrokenFile();
        }
    }

    @Override
    public void save(User user) {
        users.put(user.login(), user);
        persist();
    }

    @Override
    public void saveAll(Collection<User> users) {
        this.users.clear();
        users.forEach(user -> this.users.put(user.login(), user));
        persist();
    }

    @Override
    public String loadError() {
        return loadError;
    }

    public Path file() {
        return file;
    }

    private void backupBrokenFile() {
        try {
            Files.copy(file, file.resolveSibling(file.getFileName() + ".broken"),
                    StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException ignored) {
            // Если бэкап не удался, продолжаем с предупреждением пользователю.
        }
    }

    private void persist() {
        FileWriterUtil.writeAtomic(file,
                JsonCodec.stringify(UserJsonMapper.rootMap(List.copyOf(users.values()))));
    }
}
