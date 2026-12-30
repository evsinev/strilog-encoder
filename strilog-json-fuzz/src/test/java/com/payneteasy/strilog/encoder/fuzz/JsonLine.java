package com.payneteasy.strilog.encoder.fuzz;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.json.JsonMapper;

import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * One line written by the encoder, parsed with a strict parser that knows nothing about dsl-json.
 */
final class JsonLine {

    private static final ObjectMapper MAPPER = JsonMapper.builder()
            .enable(JsonParser.Feature.STRICT_DUPLICATE_DETECTION)
            .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
            .build();

    private final JsonNode json;

    private JsonLine(JsonNode aJson) {
        json = aJson;
    }

    static JsonLine parse(byte[] aBytes, String aPrefix, String aSuffix) {
        String text;
        try {
            // a new decoder reports malformed bytes, new String() would hide them
            text = UTF_8.newDecoder().decode(ByteBuffer.wrap(aBytes)).toString();
        } catch (CharacterCodingException e) {
            throw new AssertionError("Not valid UTF-8", e);
        }

        assertTrue(text.startsWith(aPrefix), "Wrong prefix");
        assertTrue(text.endsWith("\n" + aSuffix), "Wrong suffix");
        String line = text.substring(aPrefix.length(), text.length() - aSuffix.length() - 1);
        assertEquals(-1, line.indexOf('\n'), "Event must stay on one line");

        try {
            JsonNode json = MAPPER.readTree(line);
            assertTrue(json.isObject(), "Not an object");
            return new JsonLine(json);
        } catch (Exception e) {
            throw new AssertionError("Not valid JSON: " + line, e);
        }
    }

    void assertText(String aName, String aExpected) {
        if (aExpected == null) {
            assertFalse(json.has(aName), aName + " must be omitted");
        } else {
            assertNode(aName, aExpected, json.get(aName));
        }
    }

    void assertNumber(String aName, long aExpected) {
        if (aExpected == 0) {
            assertFalse(json.has(aName), aName + " must be omitted");
        } else {
            assertTrue(json.path(aName).isIntegralNumber(), aName + " must be a number");
            assertEquals(aExpected, json.get(aName).longValue(), aName);
        }
    }

    void assertList(String aName, List<String> aExpected) {
        if (aExpected == null) {
            assertFalse(json.has(aName), aName + " must be omitted");
            return;
        }
        JsonNode array = json.path(aName);
        assertTrue(array.isArray(), aName + " must be an array");
        assertEquals(aExpected.size(), array.size(), aName);
        for (int i = 0; i < aExpected.size(); i++) {
            assertNode(aName + "[" + i + "]", aExpected.get(i), array.get(i));
        }
    }

    /**
     * The last value wins for equal keys. Different keys may become equal after broken characters are replaced,
     * then any of their values is correct.
     */
    void assertMap(String aName, List<Map.Entry<String, String>> aExpected) {
        if (aExpected == null) {
            assertFalse(json.has(aName), aName + " must be omitted");
            return;
        }
        JsonNode object = json.path(aName);
        assertTrue(object.isObject(), aName + " must be an object");

        Map<String, String> expected = new LinkedHashMap<>();
        for (Map.Entry<String, String> entry : aExpected) {
            expected.put(entry.getKey(), entry.getValue());
        }
        Set<String> expectedKeys = new HashSet<>();
        for (String key : expected.keySet()) {
            expectedKeys.add(validText(key));
        }
        Set<String> actualKeys = new HashSet<>();
        object.fieldNames().forEachRemaining(actualKeys::add);
        assertEquals(expectedKeys, actualKeys, aName);

        for (String key : actualKeys) {
            String actual = nullableText(aName, object.get(key));
            assertTrue(expected.entrySet().stream().anyMatch(entry ->
                    validText(entry.getKey()).equals(key) && equal(validText(entry.getValue()), actual))
                    , aName + " has a wrong value for " + key);
        }
    }

    private static boolean equal(String aLeft, String aRight) {
        return aLeft == null ? aRight == null : aLeft.equals(aRight);
    }

    private static void assertNode(String aName, String aExpected, JsonNode aActual) {
        assertTrue(aActual != null, aName + " is missing");
        assertEquals(validText(aExpected), nullableText(aName, aActual), aName);
    }

    private static String nullableText(String aName, JsonNode aNode) {
        assertTrue(aNode.isNull() || aNode.isTextual(), aName + " must be a text or null");
        return aNode.isNull() ? null : aNode.textValue();
    }

    String text(String aName) {
        assertTrue(json.path(aName).isTextual(), aName + " must be a text");
        return json.get(aName).textValue();
    }

    /**
     * Replaces every unpaired surrogate with '?'. Written separately from the encoder on purpose.
     */
    static String validText(String aText) {
        if (aText == null) {
            return null;
        }
        StringBuilder text = new StringBuilder(aText.length());
        aText.codePoints().forEach(code -> {
            boolean unpaired = code >= Character.MIN_SURROGATE && code <= Character.MAX_SURROGATE;
            text.appendCodePoint(unpaired ? '?' : code);
        });
        return text.toString();
    }
}
