package com.bazaarflipper.orders;

import com.bazaarflipper.config.ModConfig;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import java.io.IOException;
import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Thread-safe persistent JSON store for tracked personal Bazaar orders
 * under config/bazaarflipper/orders.json.
 */
public class OrderStore {
    private static final Logger LOGGER = LoggerFactory.getLogger("bazaarflipper");
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Type LIST_TYPE = new TypeToken<List<TrackedOrder>>() {}.getType();

    private final Path ordersFile;
    private final List<TrackedOrder> orders = new ArrayList<>();

    public OrderStore() {
        this(ModConfig.getConfigDir().resolve("orders.json"));
    }

    public OrderStore(Path ordersFile) {
        this.ordersFile = ordersFile;
        load();
    }

    public synchronized List<TrackedOrder> list() {
        return List.copyOf(orders);
    }

    public synchronized void add(TrackedOrder order) {
        if (order == null || order.productId().isBlank()) {
            return;
        }
        orders.add(order);
        save();
    }

    public synchronized void update(TrackedOrder updated) {
        if (updated == null || updated.id() == null) {
            return;
        }
        for (int i = 0; i < orders.size(); i++) {
            if (updated.id().equals(orders.get(i).id())) {
                orders.set(i, updated);
                save();
                return;
            }
        }
    }

    public synchronized void remove(String orderId) {
        if (orderId == null) {
            return;
        }
        if (orders.removeIf(o -> orderId.equals(o.id()))) {
            save();
        }
    }

    private void load() {
        orders.clear();
        if (!Files.exists(ordersFile)) {
            return;
        }
        try {
            String json = Files.readString(ordersFile, StandardCharsets.UTF_8);
            List<TrackedOrder> parsed = GSON.fromJson(json, LIST_TYPE);
            if (parsed != null) {
                for (TrackedOrder o : parsed) {
                    if (o != null && o.id() != null && o.productId() != null && o.orderType() != null) {
                        orders.add(o);
                    }
                }
            }
        } catch (IOException | RuntimeException e) {
            LOGGER.warn("Failed to load orders.json", e);
        }
    }

    private void save() {
        try {
            Files.createDirectories(ordersFile.getParent());
            Files.writeString(ordersFile, GSON.toJson(orders), StandardCharsets.UTF_8);
        } catch (IOException e) {
            LOGGER.error("Failed to save orders.json", e);
        }
    }
}
