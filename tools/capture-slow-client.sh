#!/bin/bash
COUNT="${1:-30}"
OUT="experiments/slow-client-$(date +%m%d-%H%M)"
mkdir -p "$OUT/dumps"

PID=$(jps -l | grep -i tradeserver | awk '{print $1}' | head -1)
if [ -z "$PID" ]; then
  echo "Trade 서버 프로세스를 찾지 못했어요. jps -l 결과:"
  jps -l
  exit 1
fi
echo "Trade PID = $PID"

dump() {
  jstack "$PID" > "$1" 2>&1
  if ! grep -q "Full thread dump" "$1"; then
    jcmd "$PID" Thread.print > "$1" 2>&1
  fi
}

dump "$OUT/dumps/check.txt"
if ! grep -q "Full thread dump" "$OUT/dumps/check.txt"; then
  echo "스레드 덤프를 뜨지 못했어요:"
  head -5 "$OUT/dumps/check.txt"
  exit 1
fi
echo "스레드 덤프 확인 완료"

(while true; do dump "$OUT/dumps/dump-$(date +%H%M%S).txt"; sleep 5; done) &
DUMP_LOOP=$!
(while true; do echo "== $(date +%H:%M:%S)"; netstat -an -p tcp | grep -E 'Proto|\.8080 ' | head -8; sleep 60; done) > "$OUT/netstat.txt" &
NETSTAT_LOOP=$!

finish() {
  kill "$DUMP_LOOP" "$NETSTAT_LOOP" 2>/dev/null
  echo
  echo "저장 위치: $OUT"
  echo "막힌 순간 덤프 (broker 스레드가 큐 대기가 아닌 파일):"
  for f in "$OUT"/dumps/dump-*.txt; do
    if grep -A 12 '"broker-1"' "$f" | grep -q 'broker-1' && ! grep -A 12 '"broker-1"' "$f" | grep -q 'LinkedBlockingQueue.take'; then
      echo "  $f"
    fi
  done
  exit 0
}
trap finish INT TERM

echo "안 읽는 고객 ${COUNT}명 연결 시작. 복구될 때까지 기다렸다가 Ctrl+C 를 누르세요."
java tools/SlowQuoteClient.java --count "$COUNT"
finish
