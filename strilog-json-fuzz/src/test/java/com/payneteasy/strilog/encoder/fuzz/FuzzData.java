package com.payneteasy.strilog.encoder.fuzz;

import com.code_intelligence.jazzer.api.FuzzedDataProvider;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Builds random values from the fuzzer input.
 */
final class FuzzData {

    private static final int MAX_ITEMS = 5;

    private final FuzzedDataProvider data;

    FuzzData(FuzzedDataProvider aData) {
        data = aData;
    }

    boolean bool() {
        return data.consumeBoolean();
    }

    int number(int aMin, int aMax) {
        return data.consumeInt(aMin, aMax);
    }

    long number(long aMin, long aMax) {
        return data.consumeLong(aMin, aMax);
    }

    int itemsCount() {
        return data.consumeInt(0, MAX_ITEMS);
    }

    String nullableText() {
        return data.consumeBoolean() ? null : text();
    }

    String text() {
        switch (data.consumeInt(0, 3)) {
            case 0:
                return data.consumeString(100);

            case 1: // any UTF-16 units, so unpaired surrogates are common
                int length = data.consumeInt(0, 20);
                StringBuilder text = new StringBuilder(length);
                for (int i = 0; i < length; i++) {
                    text.append(data.consumeChar());
                }
                return text.toString();

            case 2: // surrogates only, valid and broken pairs
                int pairs = data.consumeInt(0, 10);
                StringBuilder surrogates = new StringBuilder(pairs);
                for (int i = 0; i < pairs; i++) {
                    surrogates.append((char) data.consumeInt(Character.MIN_SURROGATE, Character.MAX_SURROGATE));
                }
                return surrogates.toString();

            default: // long text crosses the buffer borders of the JSON writer
                return data.consumeString(20).repeat(data.consumeInt(0, 2_000));
        }
    }

    List<String> nullableList() {
        if (data.consumeBoolean()) {
            return null;
        }
        int count = itemsCount();
        List<String> list = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            list.add(nullableText());
        }
        return list;
    }

    Map<String, String> nullableMap() {
        if (data.consumeBoolean()) {
            return null;
        }
        int count = itemsCount();
        Map<String, String> map = new LinkedHashMap<>();
        for (int i = 0; i < count; i++) {
            map.put(text(), nullableText());
        }
        return map;
    }
}
