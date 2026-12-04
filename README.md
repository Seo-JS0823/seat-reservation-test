# 좌석 예약 시스템에서 발생하는 문제 해결 및 개선

## 테스트 진행 현황
1. [좌석 엔티티에 대한 인덱스 성능 확인 실험](./docs/performance/session-seat-index-test.md)
2. [스케줄러 vs 재점유 vs 취소 경합 테스트](https://app.notion.com/p/vs-vs-4236248a20758008a911c8ab3029b614)
3. [Testcontainer 재점유vs취소 데드락](./docs/performance/seat-hold-race-test.md)

## 부하 테스트 진행 현황

Scenario A: 인기 공연 티켓 오픈 상황 가정

### Scenario A 사용자 흐름
``` plaintext
공연 조회 ──> 회차 조회 ──> 좌석 조회 ──> 고민 2~5초 ──> 점유 ──> 결제

결제 요청에 202 응답을 받았다면 클라이언트 폴링 방식을 흉내 내어
1초 간격으로 최대 5번 결제 결과 조회

- 선택한 회차가 매진인 경우 다음 회차의 좌석을 조회함
- 모든 회차가 매진이면 "매진" 처리 후 종료
```

| 회차 | 링크 | 결과 |
| --- | --- | --- |
| 1회차 | [1회차 테스트 문서](./docs/pref-tuning/scenarioA_b61568c/티켓오픈%20scenario.md) | ❌ 무효 |
| 2회차 | [2회차 테스트 문서](./docs/pref-tuning/scenarioA_b45f012/티켓오픈%20ScenarioA_b45f012.md) | ✅ |