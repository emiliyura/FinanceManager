package org.example.storage;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.example.model.Category;
import org.example.model.Transaction;
import org.example.model.User;
import org.example.model.Wallet;
import org.example.util.Money;

/** Преобразование пользователя и его кошелька в JSON-структуру и обратно. */
final class UserJsonMapper {

    private static final int SCHEMA_VERSION = 1;

    private UserJsonMapper() {
    }

    static Map<String, Object> toMap(User user) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("login", user.login());
        result.put("passwordHash", user.passwordHash());

        Wallet wallet = user.wallet();
        Map<String, Object> walletMap = new LinkedHashMap<>();
        walletMap.put("initialBalance", Money.format(wallet.initialBalance()));
        walletMap.put("categories", wallet.categories().stream().map(EntityJsonMapper::toMap).toList());
        walletMap.put("transactions", wallet.transactions().stream().map(EntityJsonMapper::toMap).toList());
        result.put("wallet", walletMap);
        return result;
    }

    static User fromMap(Map<String, Object> map) {
        String login = EntityJsonMapper.requiredString(map, "login");
        String passwordHash = EntityJsonMapper.requiredString(map, "passwordHash");
        Map<String, Object> walletMap = JsonCodec.object(map.get("wallet"));
        Wallet wallet = new Wallet(login);
        wallet.setInitialBalance(JsonCodec.decimal(walletMap.get("initialBalance")));
        for (Object item : JsonCodec.array(walletMap.get("categories"))) {
            wallet.addCategory(EntityJsonMapper.categoryFromMap(JsonCodec.object(item)));
        }
        for (Object item : JsonCodec.array(walletMap.get("transactions"))) {
            wallet.addRestoredTransaction(EntityJsonMapper.transactionFromMap(JsonCodec.object(item)));
        }
        return new User(login, passwordHash, wallet);
    }

    static Map<String, Object> rootMap(List<User> users) {
        Map<String, Object> root = new LinkedHashMap<>();
        root.put("schemaVersion", SCHEMA_VERSION);
        root.put("users", users.stream().map(UserJsonMapper::toMap).toList());
        return root;
    }

    static List<User> usersFromRoot(Map<String, Object> root) {
        return JsonCodec.array(root.get("users")).stream()
                .map(item -> fromMap(JsonCodec.object(item)))
                .toList();
    }
}
