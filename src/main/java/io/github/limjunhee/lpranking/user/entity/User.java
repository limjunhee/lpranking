package io.github.limjunhee.lpranking.user.entity;

import io.github.limjunhee.lpranking.global.entity.BaseTimeEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * 회원 (명세 §6.1).
 * - 테이블 이름을 users로 둔 이유: user는 여러 DB에서 예약어라 충돌할 수 있다.
 * - 이메일 UNIQUE 제약에 이름(uk_users_email)을 붙여서, 에러 로그에서 어떤 제약이 걸렸는지 바로 알 수 있게 했다.
 */
@Entity
@Table(name = "users", uniqueConstraints = @UniqueConstraint(name = "uk_users_email", columnNames = "email"))
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class User extends BaseTimeEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 100)
    private String email;

    /** BCrypt 해시값. 평문 비밀번호는 절대 저장하지 않는다. BCrypt 결과는 항상 60자. */
    @Column(nullable = false, length = 60)
    private String password;

    @Column(nullable = false, length = 20)
    private String nickname;

    private User(String email, String encodedPassword, String nickname) {
        this.email = email;
        this.password = encodedPassword;
        this.nickname = nickname;
    }

    /**
     * 회원 생성. 파라미터 이름을 encodedPassword로 둬서 "해시된 비밀번호를 넣어야 한다"는 걸 드러낸다.
     */
    public static User create(String email, String encodedPassword, String nickname) {
        return new User(email, encodedPassword, nickname);
    }
}
