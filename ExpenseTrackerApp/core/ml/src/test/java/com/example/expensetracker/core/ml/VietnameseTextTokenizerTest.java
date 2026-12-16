package com.example.expensetracker.core.ml;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import com.google.gson.Gson;
import com.google.gson.annotations.SerializedName;
import com.google.gson.reflect.TypeToken;

import org.junit.Before;
import org.junit.Test;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.util.List;

public class VietnameseTextTokenizerTest {

    private VietnameseTextTokenizer tokenizer;
    private List<ParityCase> parityCases;

    @Before
    public void setUp() throws Exception {
        try (InputStream vocabStream = resource("intent_vocab.json")) {
            tokenizer = VietnameseTextTokenizer.fromReader(
                    new InputStreamReader(vocabStream, StandardCharsets.UTF_8)
            );
        }
        try (InputStream casesStream = resource("intent_parity_test_cases.json")) {
            Type listType = new TypeToken<List<ParityCase>>() {}.getType();
            parityCases = new Gson().fromJson(
                    new InputStreamReader(casesStream, StandardCharsets.UTF_8),
                    listType
            );
        }
    }

    @Test
    public void tokenizerMatchesAllKaggleParityVectorsExactly() {
        assertNotNull(parityCases);
        assertTrue("Expected at least 7 parity cases", parityCases.size() >= 7);

        for (ParityCase tc : parityCases) {
            assertEquals("Normalized mismatch for: " + tc.text, tc.normalizedText, tokenizer.normalize(tc.text));
            int[] actualIds = tokenizer.encode(tc.text);
            int[] expectedIds = new int[tc.tokenIds.size()];
            for (int i = 0; i < tc.tokenIds.size(); i++) {
                expectedIds[i] = tc.tokenIds.get(i);
            }
            assertArrayEquals("Token IDs mismatch for: " + tc.text, expectedIds, actualIds);
        }
    }

    @Test
    public void tokenizerHandlesNullEmptyOovAndTruncationSafely() {
        int[] blank = tokenizer.encode("   ");
        assertEquals(32, blank.length);
        assertEquals(0, blank[0]);

        int[] nulled = tokenizer.encode(null);
        assertEquals(32, nulled.length);

        StringBuilder longQuery = new StringBuilder();
        for (int i = 0; i < 50; i++) {
            longQuery.append("zxqv_unknown_token ");
        }
        int[] encoded = tokenizer.encode(longQuery.toString());
        assertEquals(32, encoded.length);
        for (int tokenId : encoded) {
            assertEquals(1, tokenId);
        }
    }

    private InputStream resource(String name) {
        InputStream is = getClass().getClassLoader().getResourceAsStream(name);
        assertNotNull("Missing test resource: " + name, is);
        return is;
    }

    private static class ParityCase {
        @SerializedName("text")
        String text;

        @SerializedName("normalized_text")
        String normalizedText;

        @SerializedName("token_ids")
        List<Integer> tokenIds;
    }
}
