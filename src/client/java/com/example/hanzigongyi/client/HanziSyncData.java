package com.example.hanzigongyi.client;

import java.util.Map;

public final class HanziSyncData {

    private static volatile Map<String, String> vanillaToHanzi = Map.of();

    private HanziSyncData() {}

    public static void update(Map<String, String> data) {
        vanillaToHanzi = data == null ? Map.of() : Map.copyOf(data);
    }

    public static String getHanzi(String translationKey) {
        return vanillaToHanzi.get(translationKey);
    }

    public static Map<String, String> getAll() {
        return vanillaToHanzi;
    }
}