package com.example.hanzigongyi.server;

import java.util.Map;

public final class HanziServerData {

    private static volatile Map<String, String> clientNames = Map.of();

    private HanziServerData() {}

    public static void update(Map<String, String> names) {
        clientNames = names == null ? Map.of() : Map.copyOf(names);
    }

    public static String getName(String translationKey) {
        return clientNames.get(translationKey);
    }

    public static Map<String, String> getAll() {
        return clientNames;
    }
}