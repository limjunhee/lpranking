/**
 * Riot 법적 고지 (T4-16). Riot 개발자 정책은 Riot API·게임 자료(티어 엠블럼 등)를 쓰는 서비스가
 * 이 문구를 "사용자가 쉽게 볼 수 있는 곳"에 두도록 한다. 문구는 정책에 적힌 영어 그대로 쓴다(README 맨 아래와 같음).
 * 로그인한 화면(AppLayout)과 로그인·회원가입 화면(AuthCard) 맨 아래에 작은 회색 글씨로 둔다.
 */
export default function RiotNotice({ className = '' }) {
  return (
    <p className={`text-center text-[11px] leading-relaxed text-subtle ${className}`}>
      LPRanking isn&apos;t endorsed by Riot Games and doesn&apos;t reflect the views or opinions of Riot Games or anyone
      officially involved in producing or managing Riot Games properties. Riot Games, and all associated properties are
      trademarks or registered trademarks of Riot Games, Inc.
    </p>
  )
}
