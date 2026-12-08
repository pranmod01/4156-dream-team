package com.resourceallocator.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.junit.jupiter.MockitoExtension;


@ExtendWith(MockitoExtension.class)
class ApiKeyHasherTest {

    public static final String ORGANIZATION_ATTRIBUTE = "authenticatedOrganization";

    private static final String API_KEY = "job-api-key";

    private static final String OTHER_API_KEY = "other-job-api-key";

    @BeforeEach
    void setUp() {

    }

    @Test 
    void hashReturnsLowercaseHexadecimal() throws Exception {
        String hashed = ApiKeyHasher.hash(API_KEY);

        assertThat(hashed).matches("[0-9a-f]{64}");
    }
    
    @Test 
    void hashReturnsConsistentResult() throws Exception {
        String hashed1 = ApiKeyHasher.hash(API_KEY);
        String hashed2 = ApiKeyHasher.hash(API_KEY);

        assertThat(hashed1).isEqualTo(hashed2);
    }

    @Test 
    void hashDifferentFromRaw() throws Exception {
        String hashed = ApiKeyHasher.hash(API_KEY);

        assertThat(hashed).isNotEqualTo(API_KEY);
    }

    @Test 
    void hashDifferentWithDifferentKeys() throws Exception {
        String hashed = ApiKeyHasher.hash(API_KEY);
        String otherHashed = ApiKeyHasher.hash(OTHER_API_KEY);

        assertThat(hashed).isNotEqualTo(otherHashed);
    }

    @Test 
    void hashHandlesEmptyString() throws Exception {
        String hashed = ApiKeyHasher.hash("");

        assertThat(hashed).isNotEqualTo("");
        assertThat(hashed).matches("[0-9a-f]{64}");
    }

    @Test
    void hashRejectsNullString() throws Exception {
        assertThatThrownBy(() -> ApiKeyHasher.hash(null))
            .isInstanceOf(NullPointerException.class);
    }
}
