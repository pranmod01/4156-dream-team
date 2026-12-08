package com.resourceallocator.exception;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.core.MethodParameter;
import org.springframework.http.ProblemDetail;
import org.springframework.validation.BeanPropertyBindingResult;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;

@ExtendWith(MockitoExtension.class)
class ApiExceptionHandlerTest {

    private ApiExceptionHandler handler;

    @BeforeEach
    void setUp() {
        handler = new ApiExceptionHandler();
    }

    @Test 
    void unauthorizedReturns401() throws Exception {
        UnauthorizedException ex = new UnauthorizedException("Invalid API key");

        ProblemDetail result = handler.handleUnauthorized(ex);

        assertThat(result.getStatus()).isEqualTo(401);
    }
    
    @Test 
    void unauthorizedReturnsMessage() throws Exception {
        UnauthorizedException ex = new UnauthorizedException("Invalid API key");

        ProblemDetail result = handler.handleUnauthorized(ex);

        assertThat(result.getStatus()).isEqualTo(401);
        assertThat(result.getDetail()).isEqualTo("Invalid API key");
    }

    @Test 
    void unauthorizedNullMessageNotSet() throws Exception {
        UnauthorizedException ex = new UnauthorizedException(null);

        ProblemDetail result = handler.handleUnauthorized(ex);

        assertThat(result.getStatus()).isEqualTo(401);
        assertThat(result.getDetail()).isNull();
    }

    @Test 
    void invalidReturns400() throws Exception {
        InvalidRequestException ex = new InvalidRequestException("Incorrect data type");

        ProblemDetail result = handler.handleInvalidRequest(ex);

        assertThat(result.getStatus()).isEqualTo(400);
    }
    
    @Test 
    void invalidReturnsMessage() throws Exception {
        InvalidRequestException ex = new InvalidRequestException("Incorrect data type");

        ProblemDetail result = handler.handleInvalidRequest(ex);

        assertThat(result.getDetail()).isEqualTo("Incorrect data type");
    }

    @Test 
    void invalidNullMessageNotSet() throws Exception {
        InvalidRequestException ex = new InvalidRequestException(null);

        ProblemDetail result = handler.handleInvalidRequest(ex);

        assertThat(result.getDetail()).isNull();
    }

    @Test 
    void conflictReturns409() throws Exception {
        ConflictException ex = new ConflictException("Organization name already exists");

        ProblemDetail result = handler.handleConflict(ex);

        assertThat(result.getStatus()).isEqualTo(409);
    }
    
    @Test 
    void conflictReturnsMessage() throws Exception {
        ConflictException ex = new ConflictException("Organization name already exists");

        ProblemDetail result = handler.handleConflict(ex);

        assertThat(result.getDetail()).isEqualTo("Organization name already exists");
    }

    @Test 
    void conflictNullMessageNotSet() throws Exception {
        ConflictException ex = new ConflictException(null);

        ProblemDetail result = handler.handleConflict(ex);

        assertThat(result.getDetail()).isNull();
    }

    @Test 
    void notFoundReturns404() throws Exception {
        NotFoundException ex = new NotFoundException("Resource not found");

        ProblemDetail result = handler.handleNotFound(ex);

        assertThat(result.getStatus()).isEqualTo(404);
    }
    
    @Test 
    void notFoundReturnsMessage() throws Exception {
        NotFoundException ex = new NotFoundException("Resource not found");

        ProblemDetail result = handler.handleNotFound(ex);

        assertThat(result.getDetail()).isEqualTo("Resource not found");
    }

    @Test 
    void notFoundNullMessageNotSet() throws Exception {
        NotFoundException ex = new NotFoundException(null);

        ProblemDetail result = handler.handleNotFound(ex);

        assertThat(result.getDetail()).isNull();
    }

    // BEGIN AI-generated (Claude Code, Claude Opus 5.5)
    @Test
    void invalidBodyReturns400WithFixedDetail() throws Exception {
        ProblemDetail result = handler.handleInvalidBody(
                invalidBody(fieldError("orgName", "must not be blank")));

        assertThat(result.getStatus()).isEqualTo(400);
        assertThat(result.getDetail())
                .isEqualTo("Request body failed validation.");
    }

    @Test
    void invalidBodyListsOneFieldError() throws Exception {
        ProblemDetail result = handler.handleInvalidBody(
                invalidBody(fieldError("orgName", "must not be blank")));

        assertThat(result.getProperties())
                .containsEntry("errors", List.of("orgName: must not be blank"));
    }

    @Test
    void invalidBodyListsEveryFieldErrorInOrder() throws Exception {
        ProblemDetail result = handler.handleInvalidBody(invalidBody(
                fieldError("maxCpus", "must be greater than or equal to 0"),
                fieldError("maxGpus", "must be greater than or equal to 0")));

        assertThat(result.getProperties()).containsEntry("errors", List.of(
                "maxCpus: must be greater than or equal to 0",
                "maxGpus: must be greater than or equal to 0"));
    }

    @Test
    void invalidBodyWithNoFieldErrorsListsNone() throws Exception {
        ProblemDetail result = handler.handleInvalidBody(invalidBody());

        assertThat(result.getStatus()).isEqualTo(400);
        assertThat(result.getProperties()).containsEntry("errors", List.of());
    }

    private static FieldError fieldError(final String field,
            final String message) {
        return new FieldError("request", field, message);
    }

    // Builds the exception Spring throws when a @Valid body fails, with
    // the given field errors.
    private static MethodArgumentNotValidException invalidBody(
            final FieldError... errors) throws Exception {
        BeanPropertyBindingResult result =
                new BeanPropertyBindingResult(new Object(), "request");
        for (FieldError error : errors) {
            result.addError(error);
        }
        MethodParameter parameter = new MethodParameter(
                ApiExceptionHandlerTest.class.getDeclaredMethod(
                        "sampleEndpoint", Object.class), 0);
        return new MethodArgumentNotValidException(parameter, result);
    }

    @SuppressWarnings("unused")
    private static void sampleEndpoint(final Object body) {
    }
    // END AI-generated
}
