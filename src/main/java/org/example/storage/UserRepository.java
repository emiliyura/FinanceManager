package org.example.storage;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.example.model.User;

/** Хранилище пользователей и их кошельков. */
public interface UserRepository {

    boolean existsByLogin(String login);

    Optional<User> findByLogin(String login);

    List<User> findAll();

    /** Перечитывает данные из файла, например при авторизации пользователя. */
    void reload();

    /** Сохраняет или обновляет пользователя. */
    void save(User user);

    /** Записывает все данные (используется при выходе из приложения). */
    void saveAll(Collection<User> users);

    /** Ошибка загрузки файла, если она была. */
    String loadError();
}
