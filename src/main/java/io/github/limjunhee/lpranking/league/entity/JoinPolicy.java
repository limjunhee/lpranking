package io.github.limjunhee.lpranking.league.entity;

/**
 * 공개 리그의 참가 방식 (T4-6). 비공개 리그에서는 쓰이지 않는다(초대 코드로만 들어옴).
 * - OPEN: "참가하기"로 바로 들어온다 (기본값, T4-5 방식)
 * - APPROVAL: "참가 신청" → 리그장이 승인해야 멤버가 된다
 * 어느 쪽이든 초대 코드로 들어오면 승인 없이 바로 들어온다 (리그장이 코드를 준 것 자체가 허락).
 */
public enum JoinPolicy {
    OPEN,
    APPROVAL
}
