package io.github.limjunhee.lpranking.global.entity;

import java.time.LocalDateTime;

import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

import jakarta.persistence.Column;
import jakarta.persistence.EntityListeners;
import jakarta.persistence.MappedSuperclass;
import lombok.Getter;

/**
 * 생성 시각(createdAt)을 공통으로 관리하는 부모 클래스.
 * - @MappedSuperclass: 자체 테이블 없이, 상속한 엔티티의 테이블에 컬럼만 추가된다.
 * - AuditingEntityListener: 엔티티가 처음 저장(persist)될 때 @CreatedDate 필드를 채운다.
 */
@Getter
@MappedSuperclass
@EntityListeners(AuditingEntityListener.class)
public abstract class BaseTimeEntity {

    @CreatedDate
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;
}
