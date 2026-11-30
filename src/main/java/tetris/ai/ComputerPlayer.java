package tetris.ai;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Random;
import java.util.Set;
import java.util.random.RandomGenerator;
import tetris.block.Block;
import tetris.block.ItemType;
import tetris.board.Board;
import tetris.board.BlockLocker;
import tetris.board.BlockRotation;
import tetris.board.BlockSpawner;
import tetris.board.Position;
import tetris.games.GameAction;

/**
 * 컴퓨터 플레이어의 판단 함수(Req3 도전 과제): 현재 보드 상태를 받아 다음에 누를 키 하나를 돌려준다.
 *
 * <p>방법: 현재 블록을 회전 0~3번, 왼쪽·오른쪽 끝까지 옮겨 놓을 수 있는 모든 자리에 떨어뜨려 보고
 * BoardEvaluator 점수가 가장 높은 자리(목표: 회전 상태 + x)를 고른다. 판단 방식은 AiDifficulty에 따라 다르다.
 * <ul>
 *   <li>쉬움: 기본(살아남기) 점수, Hold 없음, 가끔 2·3번째로 좋은 자리</li>
 *   <li>보통: 2줄 이상 공격 가산 점수 + Hold 비교</li>
 *   <li>어려움: 보통 + Next 블록까지 놓아 보고 두 수의 합으로 판단</li>
 * </ul>
 *
 * <p>목표는 블록이 나올 때 한 번 정하고, 그 블록을 놓을 때까지 회전 → 좌우 이동 → 즉시 낙하 순으로 키를 하나씩 돌려준다.
 * 블록이 내려오거나 공격 줄이 올라와 목표로 갈 수 없게 되면 지금 상태에서 다시 정한다.
 * 블록마다 목표를 한 번만 계산하므로 Next까지 보는 어려움도 키마다 다시 계산하지 않는다.
 *
 * <p>아이템 효과는 계산하지 않고 일반 블록처럼 놓는다. 무게추는 옮기지 않고 바로 떨어뜨린다.
 */
public final class ComputerPlayer {
    /** Hold로 바꾸려면 이만큼 더 좋아야 한다. 점수가 거의 같을 때 Hold를 반복해 시간을 버리지 않게 한다. */
    static final double HOLD_MARGIN = 0.5;
    /** 실수할 때 고르는 후보 범위(최선 제외 2·3번째). */
    private static final int MISTAKE_CHOICES = 2;
    private static final int MAX_ROTATIONS = 4;

    private final AiDifficulty difficulty;
    private final RandomGenerator random;
    private Target target;

    /** 보통 난이도. 테스트처럼 무작위가 필요 없는 곳에서 쓴다. */
    public ComputerPlayer() {
        this(AiDifficulty.NORMAL, new Random(0));
    }

    /** random: 쉬움의 실수 여부를 정한다. 테스트에서는 시드를 고정한다. */
    public ComputerPlayer(AiDifficulty difficulty, RandomGenerator random) {
        this.difficulty = Objects.requireNonNull(difficulty, "difficulty");
        this.random = Objects.requireNonNull(random, "random");
    }

    public AiDifficulty difficulty() { return difficulty; }

    /** 현재 보드 상태를 보고 다음에 누를 키. 지금 조작할 수 없으면 빈 값. */
    public Optional<GameAction> nextAction(AiInput input) {
        Objects.requireNonNull(input, "input");
        Block current = input.current();
        if (current == null) {
            target = null;
            return Optional.empty();
        }
        if (current.getItemType() == ItemType.WEIGHT) {
            target = null;
            return Optional.of(GameAction.HARD_DROP);
        }
        Board board = input.board();
        if (target == null || !target.isFor(current)) {
            if (difficulty.usesHold() && input.canHold() && shouldHold(board, input, current)) {
                target = null;
                return Optional.of(GameAction.HOLD);
            }
            target = plan(board, current, input.next());
        }
        Optional<GameAction> key = target == null ? Optional.empty() : target.nextKey(board, current);
        if (key.isEmpty()) {
            // 목표로 갈 수 없게 됐다(블록이 내려옴, 공격 줄 등). 지금 위치에서 다시 정한다.
            target = plan(board, current, input.next());
            key = target == null ? Optional.empty() : target.nextKey(board, current);
        }
        GameAction action = key.orElse(GameAction.HARD_DROP);
        if (action == GameAction.HARD_DROP) {
            target = null;
        } else {
            target.lastY = current.getY();
        }
        return Optional.of(action);
    }

    /** Hold하면 나올 블록(Hold가 비었으면 Next)을 생성 위치에 놓고 계산해 더 좋으면 true. 한 수만 비교한다. */
    private boolean shouldHold(Board board, AiInput input, Block current) {
        Block other = input.held() != null ? input.held() : input.next();
        if (other == null || other.getItemType() == ItemType.WEIGHT) {
            return false;
        }
        Block spawned = spawn(board, other);
        if (!board.canPlace(cells(spawned))) {
            return false;
        }
        boolean danger = BoardEvaluator.isDanger(board);
        double mine = best(placements(board, current), danger);
        double alternative = best(placements(board, spawned), danger);
        return alternative > mine + HOLD_MARGIN;
    }

    /** 현재 블록의 목표 자리. 놓을 자리가 없으면 null. */
    Target plan(Board board, Block current, Block next) {
        boolean danger = BoardEvaluator.isDanger(board);
        List<Placement> options = placements(board, current);
        if (options.isEmpty()) {
            return null;
        }
        Block nextSpawn = difficulty.looksAhead() && next != null && next.getItemType() != ItemType.WEIGHT
                ? spawn(board, next) : null;
        List<Scored> scored = new ArrayList<>();
        for (Placement p : options) {
            scored.add(new Scored(p, nextSpawn == null ? value(p, danger) : valueWithNext(p, nextSpawn, danger)));
        }
        scored.sort(Comparator.comparingDouble(Scored::score).reversed()
                .thenComparingInt(s -> s.placement().keyCount()));
        int pick = 0;
        if (difficulty.mistakeRate() > 0 && scored.size() > 1 && random.nextDouble() < difficulty.mistakeRate()) {
            pick = 1 + random.nextInt(Math.min(MISTAKE_CHOICES, scored.size() - 1));
            if (scored.get(pick).score() <= BoardEvaluator.TOP_OUT_PENALTY / 2) {
                pick = 0; // 실수라도 바로 지는 자리는 고르지 않는다.
            }
        }
        Placement chosen = scored.get(pick).placement();
        return new Target(current, chosen.rotationState(), chosen.x());
    }

    /** 한 수 점수. */
    private double value(Placement p, boolean danger) {
        boolean aim = difficulty.aimsForAttack();
        return BoardEvaluator.shapeScore(p.after(), aim, danger)
                + BoardEvaluator.lineScore(p.ownLines(), p.receivedLines(), aim, danger);
    }

    /** 이번 블록의 줄 점수 + Next 블록을 가장 좋게 놓았을 때의 점수. Next를 놓을 수 없으면 한 수 점수. */
    private double valueWithNext(Placement p, Block nextSpawn, boolean danger) {
        boolean aim = difficulty.aimsForAttack();
        double first = BoardEvaluator.lineScore(p.ownLines(), p.receivedLines(), aim, danger);
        if (BoardEvaluator.reachesTop(p.after())) {
            return first + BoardEvaluator.TOP_OUT_PENALTY;
        }
        Block spawned = nextSpawn.copy();
        if (!p.after().canPlace(cells(spawned))) {
            return value(p, danger);
        }
        return first + best(placements(p.after(), spawned), danger);
    }

    private double best(List<Placement> options, boolean danger) {
        double best = Double.NEGATIVE_INFINITY;
        for (Placement p : options) {
            best = Math.max(best, value(p, danger));
        }
        return best;
    }

    /** start에서 회전·좌우 이동으로 갈 수 있는 모든 자리에 떨어뜨린 결과. 같은 (회전 상태, x)는 한 번만. */
    static List<Placement> placements(Board board, Block start) {
        List<Placement> result = new ArrayList<>();
        Set<Long> seen = new HashSet<>();
        Block rotated = start.copy();
        for (int rotations = 0; rotations < MAX_ROTATIONS; rotations++) {
            if (rotations > 0 && !BlockRotation.tryRotate(board, rotated)) {
                break;
            }
            add(result, seen, board, rotated, rotations, rotated.getX());
            for (int direction : new int[] {-1, 1}) {
                Block moved = rotated.copy();
                while (board.canPlace(Position.fromXY(moved.previewMove(direction, 0)))) {
                    moved.move(direction, 0);
                    add(result, seen, board, moved, rotations, rotated.getX());
                }
            }
        }
        return result;
    }

    private static void add(List<Placement> result, Set<Long> seen, Board board, Block block, int rotations, int baseX) {
        long key = ((long) block.getRotationState() << 32) | (block.getX() & 0xffffffffL);
        if (!seen.add(key)) {
            return; // O처럼 회전해도 모양이 같으면 다시 계산하지 않는다.
        }
        Block dropped = block.copy();
        while (board.canPlace(Position.fromXY(dropped.previewMove(0, 1)))) {
            dropped.move(0, 1);
        }
        Board after = board.copy();
        after.lock(cells(dropped), BlockLocker.cellOf(dropped));
        int received = 0;
        List<Integer> full = after.findFullRows();
        for (int row : full) {
            if (BoardEvaluator.isReceivedRow(after, row)) {
                received++;
            }
        }
        after.clearFullRows();
        result.add(new Placement(block.getRotationState(), block.getX(), rotations + Math.abs(block.getX() - baseX),
                after, full.size() - received, received));
    }

    private static Block spawn(Board board, Block block) {
        return block.spawnCopy((board.getColumns() - block.getFrameSize()) / 2, BlockSpawner.SPAWN_Y);
    }

    private static List<Position> cells(Block block) {
        return Position.fromXY(block.getBoardCells());
    }

    /** 놓은 결과: 회전 상태, x, 필요한 키 수, 줄을 지운 뒤의 보드, 지운 내 줄 / 받은 줄 수. */
    record Placement(int rotationState, int x, int keyCount, Board after, int ownLines, int receivedLines) {
    }

    private record Scored(Placement placement, double score) {
    }

    /** 이번 블록의 목표. 블록이 바뀌면(종류·아이템이 다르거나 위로 다시 생성됨) 버린다. */
    static final class Target {
        private final Object type;
        private final ItemType item;
        final int rotationState;
        final int x;
        int lastY;

        Target(Block block, int rotationState, int x) {
            this.type = block.getType();
            this.item = block.getItemType();
            this.rotationState = rotationState;
            this.x = x;
            this.lastY = block.getY();
        }

        boolean isFor(Block block) {
            return Objects.equals(type, block.getType()) && item == block.getItemType() && block.getY() >= lastY;
        }

        /** 목표로 가는 다음 키. 회전이나 이동이 막혀 갈 수 없으면 빈 값. */
        Optional<GameAction> nextKey(Board board, Block block) {
            if (block.getRotationState() != rotationState) {
                return BlockRotation.findRotation(board, block).isPresent()
                        ? Optional.of(GameAction.ROTATE) : Optional.empty();
            }
            if (block.getX() != x) {
                int direction = x < block.getX() ? -1 : 1;
                if (!board.canPlace(Position.fromXY(block.previewMove(direction, 0)))) {
                    return Optional.empty();
                }
                return Optional.of(direction < 0 ? GameAction.LEFT : GameAction.RIGHT);
            }
            return Optional.of(GameAction.HARD_DROP);
        }
    }
}
