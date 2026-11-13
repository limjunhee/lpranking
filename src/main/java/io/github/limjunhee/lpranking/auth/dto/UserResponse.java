package io.github.limjunhee.lpranking.auth.dto;

import io.github.limjunhee.lpranking.user.entity.User;

/**
 * 회원 정보 응답 (명세 §8.1). 회원가입·로그인·내 정보 API가 같은 형식을 쓴다.
 * 엔티티를 그대로 반환하지 않고 필요한 필드만 담아서, 비밀번호 해시 같은 값이 응답에 섞이지 않게 한다.
 */
public record UserResponse(Long id, String email, String nickname) {

    public static UserResponse from(User user) {
        return new UserResponse(user.getId(), user.getEmail(), user.getNickname());
    }
}
