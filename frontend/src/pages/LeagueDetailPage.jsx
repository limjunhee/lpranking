import { Link, useParams } from 'react-router'

/**
 * 리그 상세 (명세 §9.3 /leagues/:leagueId, 로그인 필요). 랭킹 표·플레이어 등록·리그장 버튼은 T3-6에서 만든다.
 */
export default function LeagueDetailPage() {
  const { leagueId } = useParams()

  return (
    <section>
      <Link to="/" className="text-sm text-blue-600 hover:underline">
        ← 내 리그
      </Link>
      <h1 className="mt-2 mb-2 text-xl font-bold">리그 {leagueId}</h1>
      <p className="text-sm text-gray-500">리그 상세 화면은 T3-6에서 만듭니다.</p>
    </section>
  )
}
