package io.github.limjunhee.lpranking.global.exception;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.HttpRequestMethodNotSupportedException;

/**
 * 예상하지 못한 예외 처리 테스트 (명세 §3, 결정 D1).
 * Spring·DB 없이 처리기 메서드를 직접 호출해서 빠르게 확인한다.
 */
class GlobalExceptionHandlerTest {

    private final GlobalExceptionHandler handler = new GlobalExceptionHandler();

    @Test
    @DisplayName("예상하지 못한 예외는 500 INTERNAL_ERROR 공통 형식으로 응답하고, 내부 메시지는 응답에 넣지 않는다")
    void unexpectedException_returnsInternalError() throws Exception {
        ResponseEntity<ErrorResponse> response =
                handler.handleUnexpected(new IllegalStateException("내부 정보가 담긴 메시지"));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.INTERNAL_SERVER_ERROR);
        assertThat(response.getBody())
                .isEqualTo(new ErrorResponse("INTERNAL_ERROR", "서버 오류가 발생했습니다."));
    }

    @Test
    @DisplayName("405처럼 Spring MVC가 상태 코드를 정해 둔 예외는 500으로 바꾸지 않고 다시 던진다")
    void springMvcException_isRethrown() {
        HttpRequestMethodNotSupportedException e = new HttpRequestMethodNotSupportedException("DELETE");

        assertThatThrownBy(() -> handler.handleUnexpected(e)).isSameAs(e);
    }
}
