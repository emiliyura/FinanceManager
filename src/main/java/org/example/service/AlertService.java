package org.example.service;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/** Рассылка уведомлений пользователю (превышение бюджета, перерасход и т. д.). */
public final class AlertService {

    @FunctionalInterface
    public interface AlertListener {
        void onAlert(String message);
    }

    private final List<AlertListener> listeners = new ArrayList<>();

    public void addListener(AlertListener listener) {
        listeners.add(Objects.requireNonNull(listener, "listener"));
    }

    public void notifyUser(String message) {
        listeners.forEach(listener -> listener.onAlert(message));
    }
}
