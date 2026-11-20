package io.github.limjunhee.lpranking.player.entity;

/**
 * 랭크 큐 종류 (명세 §6.7). 이 서비스는 솔로랭크만 다룬다.
 * 이름은 Riot API의 queueType 값과 같다. 자유랭크(RANKED_FLEX_SR) 등 다른 큐는 수집할 때 버린다.
 */
public enum QueueType {
    RANKED_SOLO_5x5
}
