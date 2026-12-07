package com.resourceallocator.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import com.resourceallocator.exception.UnauthorizedException;
import com.resourceallocator.model.Organization;
import com.resourceallocator.repository.OrganizationRepository;

@ExtendWith(MockitoExtension.class)
class ApiKeyAuthInterceptorTest {

    @Mock
    private OrganizationRepository organizationRepository;

    private ApiKeyAuthInterceptor authInterceptor;
    
    private MockHttpServletRequest request;
    
    private MockHttpServletResponse response;
    
    private Object handler;

    private static final String API_KEY = "job-api-key";

    private static final String OTHER_API_KEY = "other-job-api-key";

    private Organization organization;

    @BeforeEach
    void setUp() {
        authInterceptor = new ApiKeyAuthInterceptor(organizationRepository);
        organization = new Organization("acme", API_KEY, 10, 10);

        request = new MockHttpServletRequest();
        response = new MockHttpServletResponse();
        handler = new Object();
    }

    @Test 
    void preHandleAuthenticatesValidKey() throws Exception {
        request.addHeader(ApiKeyAuthInterceptor.API_KEY_HEADER, API_KEY);

        when(organizationRepository.findByApiKeyHash(ApiKeyHasher.hash(API_KEY)))
            .thenReturn(Optional.of(organization));

        boolean result = authInterceptor.preHandle(request, response, handler);

        assertThat(result).isTrue();
        verify(organizationRepository).findByApiKeyHash(ApiKeyHasher.hash(API_KEY));
        assertThat(request.getAttribute(ApiKeyAuthInterceptor.ORGANIZATION_ATTRIBUTE)).isEqualTo(organization);
    }

    @Test 
    void preHandleRejectsUnrecognizedKey() throws Exception {
        request.addHeader(ApiKeyAuthInterceptor.API_KEY_HEADER, OTHER_API_KEY);

        when(organizationRepository.findByApiKeyHash(ApiKeyHasher.hash(OTHER_API_KEY)))
            .thenReturn(Optional.empty());

        assertThatThrownBy(() -> authInterceptor.preHandle(request, response, handler))
            .isInstanceOf(UnauthorizedException.class)
            .hasMessage("Invalid API key.");

        verify(organizationRepository).findByApiKeyHash(ApiKeyHasher.hash(OTHER_API_KEY));
        assertThat(request.getAttribute(ApiKeyAuthInterceptor.ORGANIZATION_ATTRIBUTE)).isNull();
    }

    @Test 
    void preHandleRejectsEmptyString() throws Exception {
        request.addHeader(ApiKeyAuthInterceptor.API_KEY_HEADER, "");

        assertThatThrownBy(() -> authInterceptor.preHandle(request, response, handler))
            .isInstanceOf(UnauthorizedException.class)
            .hasMessage("Missing " + ApiKeyAuthInterceptor.API_KEY_HEADER + " header.");

        verify(organizationRepository, never()).findByApiKeyHash(anyString());
        assertThat(request.getAttribute(ApiKeyAuthInterceptor.ORGANIZATION_ATTRIBUTE)).isNull();
    }

    @Test 
    void preHandleRejectsWhitespaceString() throws Exception {
        request.addHeader(ApiKeyAuthInterceptor.API_KEY_HEADER, "     ");

        assertThatThrownBy(() -> authInterceptor.preHandle(request, response, handler))
            .isInstanceOf(UnauthorizedException.class)
            .hasMessage("Missing " + ApiKeyAuthInterceptor.API_KEY_HEADER + " header.");

        verify(organizationRepository, never()).findByApiKeyHash(anyString());
        assertThat(request.getAttribute(ApiKeyAuthInterceptor.ORGANIZATION_ATTRIBUTE)).isNull();
    }

    @Test 
    void preHandleRejectsNullKey() throws Exception {
        // No X-API-Key header added

        assertThatThrownBy(() -> authInterceptor.preHandle(request, response, handler))
            .isInstanceOf(UnauthorizedException.class)
            .hasMessage("Missing " + ApiKeyAuthInterceptor.API_KEY_HEADER + " header.");

        verify(organizationRepository, never()).findByApiKeyHash(anyString());
        assertThat(request.getAttribute(ApiKeyAuthInterceptor.ORGANIZATION_ATTRIBUTE)).isNull();
    }
}
