package io.github.limjunhee.lpranking.user.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import io.github.limjunhee.lpranking.user.entity.User;

public interface UserRepository extends JpaRepository<User, Long> {

    /**
     * 이메일 중복 확인. 엔티티 전체를 가져오지 않고 존재 여부만 묻는 쿼리로 실행된다.
     * DB 콜레이션(utf8mb4_unicode_ci)이 대소문자를 구분하지 않아서 User@Example.com과 user@example.com도 같은 이메일로 본다.
     */
    boolean existsByEmail(String email);

    /** 로그인할 때 이메일로 회원 조회 */
    Optional<User> findByEmail(String email);
}
