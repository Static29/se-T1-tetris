package tetris.board;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/**
 * 비기능 요구사항 검증: 최소 사양 RAM 1GB 환경에서도 플레이할 수 있어야 한다(Requirements 1 p15).
 * 보드 부분이 메모리를 아주 적게 쓰고, 오래 플레이해도 메모리가 계속 늘지 않는지(누수 없음) 확인한다.
 *
 * <p>측정: GC를 여러 번 요청한 뒤 사용 중인 힙(total - free)의 가장 작은 값을 쓴다.
 * GC 시점에 따라 값이 흔들리므로, 기준은 실제 사용량보다 훨씬 크게 잡아 느린 PC나 CI에서도 흔들리지 않게 한다.
 */
class BoardMemoryTest {
    private static final long MB = 1024 * 1024;
    /** 최소 사양 RAM. */
    private static final long MIN_SPEC_RAM = 1024 * MB;
    private static final int BOARD_COUNT = 1_000;
    /** 보드 1,000개 전체 기준. 보드 하나당 10KB, 최소 사양 RAM의 1% 미만. */
    private static final long THOUSAND_BOARDS_LIMIT = 10 * MB;
    private static final int PLAY_COUNT = 100_000;
    /** 오래 플레이한 뒤 남아 있어도 되는 증가량. 누수가 있으면 10만 번 반복으로 이 기준을 크게 넘는다. */
    private static final long LONG_PLAY_GROWTH_LIMIT = 2 * MB;

    /** GC를 여러 번 요청하고 사용 중인 힙의 가장 작은 값(바이트). */
    private static long usedHeapAfterGc() {
        Runtime runtime = Runtime.getRuntime();
        long smallest = Long.MAX_VALUE;
        for (int i = 0; i < 5; i++) {
            System.gc();
            try {
                Thread.sleep(20);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            smallest = Math.min(smallest, runtime.totalMemory() - runtime.freeMemory());
        }
        return smallest;
    }

    /** 위 18줄을 비우고 아래 20줄을 블록·공격 줄·2배 표시로 채운 보드. 실제 게임에서 가장 꽉 찬 상태에 가깝다. */
    private static Board crowdedBoard() {
        Board board = new Board();
        for (int row = 4; row < board.getTotalRows(); row++) {
            for (int col = 0; col < board.getColumns() - 1; col++) {
                board.lock(List.of(new Position(row, col)), row % 2 == 0 ? Cell.GARBAGE : Cell.T);
            }
            board.markMultiplier(new Position(row, 0));
        }
        return board;
    }

    @Test
    void thousandCrowdedBoardsUseLessThanTenMegabytes() {
        assertTrue(THOUSAND_BOARDS_LIMIT * 100 <= MIN_SPEC_RAM, "기준은 최소 사양 RAM의 1% 이하");
        long before = usedHeapAfterGc();
        List<Board> boards = new ArrayList<>(BOARD_COUNT);
        for (int i = 0; i < BOARD_COUNT; i++) {
            boards.add(i % 2 == 0 ? crowdedBoard() : crowdedBoard().copy());
        }
        long used = usedHeapAfterGc() - before;
        System.out.printf("[메모리] 보드 1,000개: %dKB (보드당 약 %dB)%n", used / 1024, used / BOARD_COUNT);
        // 측정이 끝날 때까지 보드가 살아 있어야 실제 사용량이 잡힌다.
        assertEquals(BOARD_COUNT, boards.size());
        assertEquals(Cell.T, boards.get(BOARD_COUNT - 1).getCell(21, 0));
        assertTrue(used < THOUSAND_BOARDS_LIMIT,
                "보드 1,000개 " + used / 1024 + "KB (보드당 약 " + used / BOARD_COUNT + "B), 기준 " + THOUSAND_BOARDS_LIMIT / MB + "MB");
    }

    /**
     * 한 보드에서 공격 줄 받기 → 구멍 채우기 → 줄 삭제를 10만 번 반복한다(대전 수십 판 분량).
     * 끝나면 보드는 다시 비어 있어야 하고, 남는 메모리 증가량은 2MB 미만이어야 한다.
     */
    @Test
    void hundredThousandAttacksAndClearsDoNotGrowMemory() {
        Board board = new Board();
        int bottom = board.getTotalRows() - 1;
        playAttacksAndClears(board, 1_000, bottom); // JIT·클래스 로딩을 먼저 끝내 측정에서 뺀다.
        long before = usedHeapAfterGc();
        int cleared = playAttacksAndClears(board, PLAY_COUNT, bottom);
        long growth = usedHeapAfterGc() - before;
        System.out.printf("[메모리] 공격·삭제 %d번 반복 후 증가: %dKB%n", PLAY_COUNT, growth / 1024);
        assertEquals(PLAY_COUNT, cleared, "매번 1줄씩 지워져야 함");
        for (int row = 0; row < board.getTotalRows(); row++) {
            for (int col = 0; col < board.getColumns(); col++) {
                assertTrue(board.isEmpty(row, col), "반복 후 보드는 비어 있어야 함: " + row + "," + col);
            }
        }
        assertTrue(growth < LONG_PLAY_GROWTH_LIMIT,
                PLAY_COUNT + "번 반복 후 증가 " + growth / 1024 + "KB, 기준 " + LONG_PLAY_GROWTH_LIMIT / MB + "MB");
    }

    /** 구멍이 하나인 공격 줄을 맨 아래에 올리고, 그 구멍을 채워 지운다. 지운 줄 수를 돌려준다. */
    private static int playAttacksAndClears(Board board, int count, int bottom) {
        int cleared = 0;
        for (int i = 0; i < count; i++) {
            int hole = i % board.getColumns();
            assertFalse(board.pushUpGarbage(List.of(GarbageRow.withHoles(board.getColumns(), List.of(hole)))));
            board.lock(List.of(new Position(bottom, hole)), Cell.I);
            cleared += board.clearFullRows().size();
        }
        return cleared;
    }
}
