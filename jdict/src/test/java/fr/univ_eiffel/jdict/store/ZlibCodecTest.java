package fr.univ_eiffel.jdict.store;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class ZlibCodecTest {
    private final ZlibCodec codec = new ZlibCodec();

    @Test
    void roundTripsUtf8LargeAndEmptyEntries() {
        for (String line : List.of("{\"title\":\"plage\"}", "{\"title\":\"\u00e9t\u00e9 \u2019\"}",
                "a".repeat(100_000), "")) {
            byte[] plain = line.getBytes(StandardCharsets.UTF_8);
            byte[] stored = codec.encode(plain);
            assertEquals(0x78, stored[0] & 0xFF);
            assertArrayEquals(plain, codec.decode(stored));
        }
    }

    @Test
    void compressesRepetitionsWithoutAddingLf() {
        byte[] plain = "a".repeat(2000).getBytes(StandardCharsets.UTF_8);
        byte[] stored = codec.encode(plain);
        assertTrue(stored.length < plain.length / 2);
        assertNotEquals((byte) '\n', stored[stored.length - 1]);
    }

    @Test
    void rejectsInvalidTruncatedAndEmptyStreams() {
        byte[] valid = codec.encode("plage".getBytes(StandardCharsets.UTF_8));
        for (byte[] invalid : List.of(new byte[]{1, 2, 3}, Arrays.copyOf(valid, valid.length - 3), new byte[0])) {
            IllegalStateException error = assertThrows(IllegalStateException.class, () -> codec.decode(invalid));
            assertEquals("Entree zlib invalide", error.getMessage());
        }
    }
}
