// 시나리오 A: 인기 공연 티켓 오픈
// 실행 예) k6 run -e RATE=300 loadtest/ticket-open.js
import http from 'k6/http';
import { sleep } from 'k6';
import { Counter } from 'k6/metrics';

const BASE_URL = __ENV.BASE_URL || 'http://localhost:8081';
const RATE = Number(__ENV.RATE || 25);      // 초당 도착하는 사용자 수 (이번 측정의 변수)
const USERS = Number(__ENV.USERS || 9000);  // 총 사용자 수 = 900석 x 10

const PERFORMANCE_ID = 900001;
const SESSION_WEIGHTS = [0.60, 0.25, 0.15]; // 회차 선호도
const MAX_HOLD_ATTEMPTS = 3;                // 409를 3번 받으면 포기
const VIP_PREFERENCE = 0.5;                 // 남은 VIP가 있으면 50% 확률로 VIP를 노림

// 워밍업: 본 측정에서 쓰는 5개 API를 모두 실행해서 JIT 컴파일을 미리 끝낸다
// 배경 공연(생성기가 만든 1~200번)만 사용하고, 인기 공연은 건드리지 않는다
const WARMUP_RATE = Number(__ENV.WARMUP_RATE || 50);              // 초당 워밍업 반복 수
const WARMUP_SECONDS = Number(__ENV.WARMUP_SECONDS || 60);        // 워밍업 시간
const WARMUP_PERFORMANCES = Number(__ENV.WARMUP_PERFORMANCES || 200);
const WARMUP_SEAT_MAP_CALLS = 3;                                  // 실제 사용자 1명당 좌석 조회 약 3.6회
const COOLDOWN_SECONDS = 10;                                      // 워밍업 후 남은 컴파일이 끝날 시간

const JSON_HEADERS = { 'Content-Type': 'application/json' };

// 409(이미 점유됨 등)는 정상적인 경쟁 결과 → 실패율에서 제외
http.setResponseCallback(http.expectedStatuses({ min: 200, max: 299 }, 409));

const holdSucceeded = new Counter('hold_succeeded');
const holdConflict = new Counter('hold_conflict');
const paymentSucceeded = new Counter('payment_succeeded');
const paymentNotSucceeded = new Counter('payment_not_succeeded');
const soldOut = new Counter('sold_out');
const gaveUp = new Counter('gave_up');

export const options = {
  scenarios: {
    // JIT, 커넥션 풀, Mock PG를 데우는 단계 (결과 판정에서 제외)
    warmup: {
      executor: 'constant-arrival-rate',
      exec: 'warmup',
      rate: WARMUP_RATE,
      timeUnit: '1s',
      duration: `${WARMUP_SECONDS}s`,
      preAllocatedVUs: 30,
      maxVUs: 100,
      gracefulStop: '5s',
    },
    // 9,000명이 초당 RATE명씩 도착
    // 측정된 동시 VU 최고점 ≈ RATE x 9.4 (RATE 25/50/100 기준) → x12로 미리 확보
    ticket_open: {
      executor: 'constant-arrival-rate',
      exec: 'ticketOpen',
      startTime: `${WARMUP_SECONDS + COOLDOWN_SECONDS}s`,
      rate: RATE,
      timeUnit: '1s',
      duration: `${Math.ceil(USERS / RATE)}s`,
      preAllocatedVUs: RATE * 12,
      maxVUs: RATE * 20,
      gracefulStop: '30s',
    },
  },
  thresholds: {
    'http_req_duration{scenario:ticket_open,name:performance}': ['p(95)<500'],
    'http_req_duration{scenario:ticket_open,name:sessions}': ['p(95)<500'],
    'http_req_duration{scenario:ticket_open,name:seat_map}': ['p(95)<500'],
    'http_req_duration{scenario:ticket_open,name:hold}': ['p(95)<500'],
    'http_req_duration{scenario:ticket_open,name:payment}': ['p(95)<900'], // PG 최대 400ms + 여유
    'http_req_failed{scenario:ticket_open}': ['rate<0.01'],                // 5xx, 타임아웃
    'dropped_iterations{scenario:ticket_open}': ['count==0'],              // k6가 부하를 다 못 걸었으면 무효
  },
  summaryTrendStats: ['avg', 'p(50)', 'p(95)', 'p(99)', 'max'],
};

// 배경 공연에서 실제 사용자와 같은 흐름을 한 번 실행한다
export function warmup() {
  const userId = uuidv4();
  const performanceId = 1 + Math.floor(Math.random() * WARMUP_PERFORMANCES);

  // 1. 공연 조회 → 회차 조회
  const performanceRes = http.get(
    `${BASE_URL}/api/v1/performances/${performanceId}`,
    { tags: { name: 'warmup_performance' } },
  );
  if (performanceRes.status !== 200) {
    return;
  }

  const sessionsRes = http.get(
    `${BASE_URL}/api/v1/performances/${performanceId}/sessions`,
    { tags: { name: 'warmup_sessions' } },
  );
  if (sessionsRes.status !== 200) {
    return;
  }
  const sessionIds = sessionsRes.json().map((s) => s.sessionId);
  if (sessionIds.length === 0) {
    return;
  }

  // 2. 좌석 조회 (실제 사용자처럼 여러 번)
  let available = [];
  for (let i = 0; i < WARMUP_SEAT_MAP_CALLS; i++) {
    const sessionId = sessionIds[Math.floor(Math.random() * sessionIds.length)];
    const seatRes = http.get(
      `${BASE_URL}/api/v1/session-seats/${sessionId}`,
      { tags: { name: 'warmup_seat_map' } },
    );
    if (seatRes.status === 200) {
      available = seatRes.json().filter((s) => s.status === 'AVAILABLE');
    }
  }
  if (available.length === 0) {
    return;
  }

  // 3. 점유
  const seatId = available[Math.floor(Math.random() * available.length)].seatId;
  const holdRes = http.post(
    `${BASE_URL}/api/v1/session-seats/${seatId}/holds`,
    JSON.stringify({ userId }),
    { headers: JSON_HEADERS, tags: { name: 'warmup_hold' } },
  );
  if (holdRes.status !== 200) {
    return;
  }

  // 4. 결제 (Mock PG까지 데운다)
  http.post(
    `${BASE_URL}/api/v1/payments`,
    JSON.stringify({ holdId: holdRes.json().holdId, userId }),
    { headers: JSON_HEADERS, tags: { name: 'warmup_payment' } },
  );
}

export function ticketOpen() {
  const userId = uuidv4();

  // 1. 공연 조회 → 회차 조회
  http.get(`${BASE_URL}/api/v1/performances/${PERFORMANCE_ID}`, { tags: { name: 'performance' } });

  const sessionsRes = http.get(
    `${BASE_URL}/api/v1/performances/${PERFORMANCE_ID}/sessions`,
    { tags: { name: 'sessions' } },
  );
  if (sessionsRes.status !== 200) {
    return;
  }
  const sessionIds = sessionsRes.json().map((s) => s.sessionId).sort((a, b) => a - b);

  let sessionIndex = pickWeighted(SESSION_WEIGHTS);

  for (let attempt = 1; attempt <= MAX_HOLD_ATTEMPTS; attempt++) {
    // 2. 좌석 조회 (409를 받으면 여기서부터 다시)
    const seat = findSeat(sessionIds, sessionIndex);
    if (seat.error) {
      return;
    }
    if (seat.soldOut) {
      soldOut.add(1);
      return;
    }
    sessionIndex = seat.sessionIndex;

    // 3. 고민
    sleep(randomBetween(2, 5));

    // 4. 점유
    const holdRes = http.post(
      `${BASE_URL}/api/v1/session-seats/${seat.seatId}/holds`,
      JSON.stringify({ userId }),
      { headers: JSON_HEADERS, tags: { name: 'hold' } },
    );

    if (holdRes.status === 409) {
      holdConflict.add(1);
      continue;
    }
    if (holdRes.status !== 200) {
      return; // 5xx 등은 http_req_failed에 집계됨
    }

    holdSucceeded.add(1);

    // 5. 결제
    pay(holdRes.json().holdId, userId);
    return;
  }

  gaveUp.add(1);
}

// 선호 회차부터 남은 좌석을 찾고, 매진이면 다음 회차로 넘어간다
function findSeat(sessionIds, startIndex) {
  for (let i = 0; i < sessionIds.length; i++) {
    const index = (startIndex + i) % sessionIds.length;

    const res = http.get(
      `${BASE_URL}/api/v1/session-seats/${sessionIds[index]}`,
      { tags: { name: 'seat_map' } },
    );
    if (res.status !== 200) {
      return { error: true };
    }

    const available = res.json().filter((s) => s.status === 'AVAILABLE');
    if (available.length === 0) {
      continue;
    }

    const vip = available.filter((s) => s.grade === 'VIP');
    const pool = vip.length > 0 && Math.random() < VIP_PREFERENCE ? vip : available;

    return { seatId: pool[Math.floor(Math.random() * pool.length)].seatId, sessionIndex: index };
  }

  return { soldOut: true };
}

// 결제 요청 → 202(PROCESSING)면 1초 간격으로 최대 5번 결과 조회
function pay(holdId, userId) {
  const res = http.post(
    `${BASE_URL}/api/v1/payments`,
    JSON.stringify({ holdId, userId }),
    { headers: JSON_HEADERS, tags: { name: 'payment' } },
  );

  if (res.status !== 200 && res.status !== 202) {
    paymentNotSucceeded.add(1);
    return;
  }

  let body = res.json();

  for (let i = 0; i < 5 && body.status === 'PROCESSING'; i++) {
    sleep(1);
    const poll = http.get(
      `${BASE_URL}/api/v1/payments/${body.paymentAttemptId}`,
      { headers: { 'X-User-Id': userId }, tags: { name: 'payment_poll' } },
    );
    if (poll.status !== 200) {
      break;
    }
    body = poll.json();
  }

  if (body.status === 'SUCCEEDED') {
    paymentSucceeded.add(1);
  } else {
    paymentNotSucceeded.add(1);
  }
}

function pickWeighted(weights) {
  let r = Math.random();
  for (let i = 0; i < weights.length; i++) {
    r -= weights[i];
    if (r < 0) {
      return i;
    }
  }
  return weights.length - 1;
}

function randomBetween(min, max) {
  return min + Math.random() * (max - min);
}

function uuidv4() {
  return 'xxxxxxxx-xxxx-4xxx-yxxx-xxxxxxxxxxxx'.replace(/[xy]/g, (c) => {
    const r = (Math.random() * 16) | 0;
    return (c === 'x' ? r : (r & 0x3) | 0x8).toString(16);
  });
}