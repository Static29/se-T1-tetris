package tetris.ai;

import java.util.ArrayDeque;
import java.util.List;
import java.util.Optional;
import java.util.Random;
import org.junit.jupiter.api.Test;
import tetris.block.Block;
import tetris.block.ItemBlockFactory;
import tetris.block.ItemType;
import tetris.block.TetrominoType;
import tetris.board.Board;
import tetris.board.BlockSpawner;
import tetris.board.Cell;
import tetris.board.Position;
import tetris.games.BattleMatch;
import tetris.games.Game;
import tetris.games.GameAction;
import tetris.games.GameSettings;
import tetris.score.DeletionScorePolicy;
import static org.junit.jupiter.api.Assertions.*;

class ComputerPlayerTest {
    private final ComputerPlayer player = new ComputerPlayer();

    /** 맨 아래 rows줄을 wellColumn만 비우고 채운다. */
    private static Board wellBoard(int rows, int wellColumn) {
        Board board = new Board();
        for (int r = board.getTotalRows() - rows; r < board.getTotalRows(); r++) {
            for (int c = 0; c < board.getColumns(); c++) {
                if (c != wellColumn) board.lock(List.of(new Position(r, c)), Cell.J);
            }
        }
        return board;
    }

    private static Game game(Board board, TetrominoType... types) {
        var queue = new ArrayDeque<>(List.of(types));
        return new Game(board, () -> new Block(queue.isEmpty() ? TetrominoType.O : queue.poll()),
                GameSettings.DEFAULT, new DeletionScorePolicy(), new Random(1));
    }

    /** AI가 누르는 키를 블록 하나가 고정될 때까지 그대로 적용한다. */
    private void playOnePiece(Game game) {
        int before = game.getClearedLines();
        Block first = game.getCurrentBlock();
        for (int i = 0; i < 40; i++) {
            GameAction action = player.nextAction(AiInput.of(game)).orElseThrow();
            BattleMatch.apply(game, action);
            if (action == GameAction.HARD_DROP) return;
        }
        fail("40번 안에 블록을 놓지 않음: " + first.getType() + ", 지운 줄 " + before);
    }

    @Test void putsVerticalIIntoTheWellAndClearsFourLines() {
        Game game = game(wellBoard(4, 9), TetrominoType.I);
        game.start();
        playOnePiece(game);
        assertEquals(4, game.getClearedLines());
    }

    @Test void easyFillsTheWellOnTheLeftSideToo() {
        ComputerPlayer easy = new ComputerPlayer(AiDifficulty.EASY, new Random(1) {
            @Override public double nextDouble() { return 1; } // 실수하지 않음
        });
        Game game = game(wellBoard(1, 0), TetrominoType.I);
        game.start();
        for (int i = 0; i < 40; i++) {
            GameAction action = easy.nextAction(AiInput.of(game)).orElseThrow();
            BattleMatch.apply(game, action);
            if (action == GameAction.HARD_DROP) break;
        }
        assertEquals(1, game.getClearedLines(), "쉬움은 1줄이라도 바로 지움");
    }

    @Test void easyNeverHolds() {
        Board board = wellBoard(4, 0);
        Block o = new Block(TetrominoType.O);
        o.move((board.getColumns() - o.getFrameSize()) / 2, BlockSpawner.SPAWN_Y);
        var input = new AiInput(board, o, new Block(TetrominoType.I), new Block(TetrominoType.O), true);
        assertNotEquals(Optional.of(GameAction.HOLD),
                new ComputerPlayer(AiDifficulty.EASY, new Random(1)).nextAction(input));
    }

    @Test void difficultyFlagsDifferInJudgement() {
        assertFalse(AiDifficulty.EASY.usesHold());
        assertFalse(AiDifficulty.EASY.aimsForAttack());
        assertTrue(AiDifficulty.EASY.mistakeRate() > 0);
        assertTrue(AiDifficulty.NORMAL.usesHold() && AiDifficulty.NORMAL.aimsForAttack());
        assertFalse(AiDifficulty.NORMAL.looksAhead());
        assertTrue(AiDifficulty.HARD.looksAhead());
        assertEquals(0, AiDifficulty.HARD.mistakeRate());
        assertEquals(AiDifficulty.NORMAL, player.difficulty());
    }

    @Test void attackScoringPrefersTwoLinesAndSurvivesWhenHigh() {
        assertTrue(BoardEvaluator.lineScore(2, 0, true, false) > BoardEvaluator.lineScore(1, 0, true, false) + 10);
        assertTrue(BoardEvaluator.lineScore(1, 0, true, false) < 0, "공격 노리기에서 1줄은 감점");
        assertEquals(BoardEvaluator.LINES_WEIGHT * 2, BoardEvaluator.lineScore(0, 2, true, false), 1e-9,
                "받은 줄은 공격이 안 나가므로 기본 점수만");
        assertEquals(BoardEvaluator.LINES_WEIGHT, BoardEvaluator.lineScore(1, 0, true, true), 1e-9,
                "위험하면 1줄도 기본 점수");
        assertEquals(BoardEvaluator.LINES_WEIGHT, BoardEvaluator.lineScore(1, 0, false, false), 1e-9);
        assertFalse(BoardEvaluator.isDanger(wellBoard(BoardEvaluator.DANGER_HEIGHT - 1, 9)));
        assertTrue(BoardEvaluator.isDanger(wellBoard(BoardEvaluator.DANGER_HEIGHT, 9)));
    }

    @Test void wellColumnIsKeptOpenWhenAiming() {
        Board open = wellBoard(2, 9);
        Board blocked = wellBoard(2, 9);
        blocked.lock(List.of(new Position(21, 9)), Cell.J);
        blocked.removeCells(List.of(new Position(21, 0)));
        assertTrue(BoardEvaluator.shapeScore(open, true, false) > BoardEvaluator.shapeScore(blocked, true, false));
    }

    @Test void receivedRowsAreCountedSeparately() {
        Board board = new Board();
        for (int c = 0; c < 10; c++) {
            board.lock(List.of(new Position(21, c)), c == 0 ? Cell.GARBAGE : Cell.J);
            board.lock(List.of(new Position(20, c)), Cell.J);
        }
        assertTrue(BoardEvaluator.isReceivedRow(board, 21));
        assertFalse(BoardEvaluator.isReceivedRow(board, 20));
        var placements = ComputerPlayer.placements(wellBoard(2, 9), new Block(TetrominoType.I, 3, 0));
        assertTrue(placements.stream().anyMatch(p -> p.ownLines() == 2 && p.receivedLines() == 0),
                "세로 I를 우물에 넣으면 내 줄 2줄");
    }

    @Test void prefersTwoLineClearOverSingle() {
        // 맨 아래 2줄이 오른쪽 끝만 비어 있다. I를 세로로 넣으면 2줄, 다른 블록이 없으니 비교 대상은 1줄·0줄 자리.
        Game game = game(wellBoard(2, 9), TetrominoType.I);
        game.start();
        playOnePiece(game);
        assertEquals(2, game.getClearedLines());
    }

    @Test void sameSeedGivesSameEasyMoves() {
        for (int round = 0; round < 2; round++) {
            assertEquals(playEasy(5), playEasy(5));
        }
    }

    private static List<GameAction> playEasy(long seed) {
        Random r = new Random(seed);
        TetrominoType[] types = TetrominoType.values();
        Game game = new Game(new Board(), () -> new Block(types[r.nextInt(types.length)]),
                GameSettings.DEFAULT, new DeletionScorePolicy(), new Random(seed));
        game.start();
        var easy = new ComputerPlayer(AiDifficulty.EASY, new Random(seed));
        var keys = new java.util.ArrayList<GameAction>();
        for (int i = 0; i < 200 && game.getState() == tetris.games.GameState.RUNNING; i++) {
            while (game.isClearingLines()) game.advanceTime(50);
            var action = easy.nextAction(AiInput.of(game));
            if (action.isEmpty()) break;
            keys.add(action.get());
            BattleMatch.apply(game, action.get());
        }
        return keys;
    }

    /** 자체 플레이 200블럭에서 2줄 이상 동시 삭제 비율(%). */
    private static double multiLineRatio(AiDifficulty difficulty, long seed) {
        Random r = new Random(seed);
        TetrominoType[] types = TetrominoType.values();
        Game game = new Game(new Board(), () -> new Block(types[r.nextInt(types.length)]),
                GameSettings.DEFAULT, new DeletionScorePolicy(), new Random(seed));
        game.start();
        var ai = new ComputerPlayer(difficulty, new Random(seed));
        int singles = 0, multis = 0, pieces = 0;
        while (game.getState() == tetris.games.GameState.RUNNING && pieces < 200) {
            while (game.isClearingLines()) game.advanceTime(50);
            var action = ai.nextAction(AiInput.of(game)).orElseThrow();
            int before = game.getClearedLines();
            BattleMatch.apply(game, action);
            if (action == GameAction.HARD_DROP) {
                pieces++;
                while (game.isClearingLines()) game.advanceTime(50);
                int cleared = game.getClearedLines() - before;
                if (cleared == 1) singles++;
                if (cleared >= 2) multis++;
            }
        }
        assertNotEquals(tetris.games.GameState.GAME_OVER, game.getState(), difficulty + " 200블럭 생존");
        return 100.0 * multis / Math.max(1, singles + multis);
    }

    @Test void harderDifficultiesClearMoreLinesAtOnce() {
        double normal = multiLineRatio(AiDifficulty.NORMAL, 1);
        double hard = multiLineRatio(AiDifficulty.HARD, 1);
        assertTrue(normal >= 15, "보통 2줄 이상 비율: " + normal); // 시드 4개 평균 약 40%, 이 시드는 약 23%
        assertTrue(hard >= 40, "어려움 2줄 이상 비율: " + hard);
    }

    @Test void hardPlanningStaysFast() {
        multiLineRatio(AiDifficulty.HARD, 2); // JIT 예열
        Board board = wellBoard(6, 9);
        Block t = new Block(TetrominoType.T);
        t.move(3, BlockSpawner.SPAWN_Y);
        var input = new AiInput(board, t, null, new Block(TetrominoType.L), true);
        long start = System.nanoTime();
        for (int i = 0; i < 20; i++) {
            new ComputerPlayer(AiDifficulty.HARD, new Random(1)).nextAction(input);
        }
        long averageMillis = (System.nanoTime() - start) / 20 / 1_000_000;
        assertTrue(averageMillis < 100, "어려움 블록당 계산 " + averageMillis + "ms (키 간격 200ms보다 충분히 짧아야 함)");
    }

    @Test void firstKeyFollowsRotateThenMoveThenDropOrder() {
        Game game = game(wellBoard(4, 9), TetrominoType.I);
        game.start();
        assertEquals(Optional.of(GameAction.ROTATE), player.nextAction(AiInput.of(game)));
    }

    @Test void holdsWhenTheHeldPieceIsMuchBetter() {
        Board board = wellBoard(4, 0);
        Block o = new Block(TetrominoType.O);
        o.move((board.getColumns() - o.getFrameSize()) / 2, BlockSpawner.SPAWN_Y);
        var input = new AiInput(board, o, new Block(TetrominoType.I), new Block(TetrominoType.O), true);
        assertEquals(Optional.of(GameAction.HOLD), player.nextAction(input));
    }

    @Test void doesNotHoldWhenHoldIsNotAllowed() {
        Board board = wellBoard(4, 0);
        Block o = new Block(TetrominoType.O);
        o.move((board.getColumns() - o.getFrameSize()) / 2, BlockSpawner.SPAWN_Y);
        var input = new AiInput(board, o, new Block(TetrominoType.I), null, false);
        assertNotEquals(Optional.of(GameAction.HOLD), player.nextAction(input));
    }

    @Test void usesNextWhenHoldIsEmpty() {
        Board board = wellBoard(4, 0);
        Block o = new Block(TetrominoType.O);
        o.move((board.getColumns() - o.getFrameSize()) / 2, BlockSpawner.SPAWN_Y);
        var input = new AiInput(board, o, null, new Block(TetrominoType.I), true);
        assertEquals(Optional.of(GameAction.HOLD), player.nextAction(input));
    }

    @Test void doesNothingWhenThereIsNoFallingBlock() {
        Game notStarted = game(new Board(), TetrominoType.T);
        assertEquals(Optional.empty(), player.nextAction(AiInput.of(notStarted)));
        assertThrows(NullPointerException.class, () -> player.nextAction(null));
    }

    @Test void dropsTheWeightRightAway() {
        Block weight = new ItemBlockFactory(new Random(1)).create(true, TetrominoType.T, ItemType.WEIGHT, 3, 0);
        var input = new AiInput(new Board(), weight, null, null, false);
        assertEquals(Optional.of(GameAction.HARD_DROP), player.nextAction(input));
    }

    @Test void inputExcludesTheFallingBlockAndKeepsLockedCells() {
        Game game = game(wellBoard(1, 4), TetrominoType.T);
        game.start();
        Board seen = AiInput.of(game).board();
        assertEquals(9, java.util.stream.IntStream.range(0, 10).filter(c -> !seen.isEmpty(21, c)).count());
        for (int r = 0; r < 21; r++) for (int c = 0; c < 10; c++) assertTrue(seen.isEmpty(r, c), "떨어지는 블록은 빠짐");
    }

    @Test void inputIsADefensiveCopy() {
        Board board = new Board();
        var input = new AiInput(board, new Block(TetrominoType.T), null, null, false);
        board.lock(List.of(new Position(21, 0)), Cell.J);
        input.board().lock(List.of(new Position(21, 1)), Cell.J);
        assertTrue(input.board().isEmpty(21, 0));
        assertTrue(input.board().isEmpty(21, 1));
        input.current().move(1, 0);
        assertEquals(0, input.current().getX());
    }

    @Test void evaluatorPrefersFewerHolesAndLowerStacks() {
        Board flat = wellBoard(1, 9);
        Board holey = wellBoard(1, 9);
        holey.lock(List.of(new Position(20, 3)), Cell.J);
        holey.removeCells(List.of(new Position(21, 3)));
        assertEquals(0, BoardEvaluator.holes(flat));
        assertEquals(1, BoardEvaluator.holes(holey));
        assertTrue(BoardEvaluator.score(flat, 0) > BoardEvaluator.score(holey, 0));
        assertEquals(1, BoardEvaluator.heights(flat)[0]);
        assertEquals(0, BoardEvaluator.heights(flat)[9]);
    }

    @Test void blockInTheBufferRowsIsTheWorstChoice() {
        Board low = new Board();
        Board top = new Board();
        top.lock(List.of(new Position(1, 0)), Cell.J);
        assertTrue(BoardEvaluator.score(top, 0) < BoardEvaluator.score(low, 0) + BoardEvaluator.TOP_OUT_PENALTY / 2);
    }
}
