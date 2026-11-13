package io.github.limjunhee.lpranking.league.entity;

/**
 * 리그 안에서 회원의 역할 (명세 §6.3, §6.7).
 * DB에는 이름 그대로(OWNER, MEMBER) 저장한다 (@Enumerated(EnumType.STRING)).
 */
public enum LeagueRole {
    /** 리그장: 리그를 만든 사람. 리그 삭제·플레이어 삭제 가능 */
    OWNER,
    /** 일반 멤버: 초대 코드로 참가한 사람 */
    MEMBER
}
