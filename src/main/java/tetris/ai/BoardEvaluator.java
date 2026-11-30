package tetris.ai;

import tetris.board.Board;
import tetris.board.Cell;

/**
 * 블록을 놓은 뒤의 보드가 얼마나 좋은지 점수로 매긴다. 클수록 좋다.
 * 널리 쓰이는 4가지 특징(높이 합, 지운 줄, 구멍, 울퉁불퉁함)에 가중치를 곱해 더한다.
 * 기본 가중치는 유전 알고리즘으로 찾은 공개된 값(Yiyuan Lee, 2013)이다. 오래 살아남는 데 맞춘 값이라 줄을 바로 지운다.
 *
 * <p>공격 노리기(보통·어려움): 대전에서는 내 줄을 2줄 이상 한 번에 지워야 공격이 나간다.
 * 보드가 낮을 때는 오른쪽 끝 열을 우물로 비워 두고, 높이 감점을 줄이고, 1줄 삭제는 감점, 2줄 이상 삭제에 큰 가산점을 준다.
 * 가중치는 자체 대전 측정(시드 4개 × 200블럭)으로 정했다. 2줄 이상 비율: 보통 약 40%, 어려움 약 57% (쉬움·기존 방식 약 7%).
 * 가장 높은 열이 DANGER_HEIGHT 이상이면 다시 기본 가중치로 돌아가 바로 지운다.
 * 받은 공격 줄을 지운 것은 공격이 나가지 않으므로 기본 줄 점수만 준다.
 */
final class BoardEvaluator {
    static final double HEIGHT_WEIGHT = -0.510066;
    static final double LINES_WEIGHT = 0.760666;
    static final double HOLES_WEIGHT = -0.35663;
    static final double BUMPINESS_WEIGHT = -0.184483;
    /** 버퍼 줄(화면 위)에 블록이 걸리면 곧 게임 오버이므로 다른 어떤 자리보다 나쁘게 만든다. */
    static final double TOP_OUT_PENALTY = -1000;

    /** 이 높이(칸) 이상 쌓이면 공격을 포기하고 살아남기를 우선한다. 보이는 20줄의 절반. */
    static final int DANGER_HEIGHT = 10;
    /** 공격 노리기에서 쓰는 약한 높이 감점. 낮을 때는 쌓아도 괜찮다. */
    static final double ATTACK_HEIGHT_WEIGHT = -0.2;
    /** 공격 노리기에서 내 줄 1줄만 지울 때의 점수. */
    static final double SINGLE_LINE_SCORE = -4.0;
    /** 공격 노리기에서 내 줄을 2줄 이상 지울 때 줄당 점수. */
    static final double ATTACK_LINE_SCORE = 8.0;
    /** 우물 열에 남은 칸 하나당 감점. */
    static final double WELL_PENALTY = -2.0;

    private BoardEvaluator() {
    }

    /** 기본(살아남기) 점수. linesCleared: 이번에 지운 줄 수. board: 줄을 지운 뒤의 보드. */
    static double score(Board board, int linesCleared) {
        return shape(board, HEIGHT_WEIGHT) + LINES_WEIGHT * linesCleared;
    }

    /** 줄 점수를 뺀 보드 모양 점수. aim이고 danger가 아니면 높이 감점을 줄인다. */
    static double shapeScore(Board board, boolean aim, boolean danger) {
        return aim && !danger ? wellShape(board) : shape(board, HEIGHT_WEIGHT);
    }

    /**
     * 공격 노리기의 모양 점수. 오른쪽 끝 열을 우물로 비워 두고 나머지 9열을 평평하게 쌓는다.
     * 우물 쪽 경계는 울퉁불퉁함에서 빼고, 우물에 남은 칸은 WELL_PENALTY만큼 감점한다.
     * 우물에 세로로 넣어 2~4줄을 한 번에 지우면 우물 칸이 함께 지워지므로 감점이 남지 않는다.
     */
    private static double wellShape(Board board) {
        int[] heights = heights(board);
        int well = heights.length - 1;
        int aggregateHeight = 0;
        int bumpiness = 0;
        for (int col = 0; col < well; col++) {
            aggregateHeight += heights[col];
            if (col > 0) {
                bumpiness += Math.abs(heights[col] - heights[col - 1]);
            }
        }
        double score = ATTACK_HEIGHT_WEIGHT * aggregateHeight + HOLES_WEIGHT * holes(board)
                + BUMPINESS_WEIGHT * bumpiness + WELL_PENALTY * heights[well];
        return reachesBuffer(board) ? score + TOP_OUT_PENALTY : score;
    }

    /** 이번에 지운 줄의 점수. aim이고 danger가 아니면 2줄 이상에 가산점, 1줄은 SINGLE_LINE_SCORE. */
    static double lineScore(int ownLines, int receivedLines, boolean aim, boolean danger) {
        if (!aim || danger) {
            return LINES_WEIGHT * (ownLines + receivedLines);
        }
        double own = ownLines >= 2 ? ATTACK_LINE_SCORE * ownLines : ownLines * SINGLE_LINE_SCORE;
        return own + LINES_WEIGHT * receivedLines;
    }

    static boolean reachesTop(Board board) {
        return reachesBuffer(board);
    }

    /** 줄 점수를 뺀 보드 모양 점수(높이·구멍·울퉁불퉁함·버퍼 침범). */
    private static double shape(Board board, double heightWeight) {
        int[] heights = heights(board);
        int aggregateHeight = 0;
        int bumpiness = 0;
        for (int col = 0; col < heights.length; col++) {
            aggregateHeight += heights[col];
            if (col > 0) {
                bumpiness += Math.abs(heights[col] - heights[col - 1]);
            }
        }
        double score = heightWeight * aggregateHeight + HOLES_WEIGHT * holes(board) + BUMPINESS_WEIGHT * bumpiness;
        return reachesBuffer(board) ? score + TOP_OUT_PENALTY : score;
    }

    /** 가장 높은 열이 DANGER_HEIGHT 이상인지. 블록을 놓기 전 보드로 판단한다. */
    static boolean isDanger(Board board) {
        for (int height : heights(board)) {
            if (height >= DANGER_HEIGHT) {
                return true;
            }
        }
        return false;
    }

    /** 꽉 찬 줄이 받은 공격 줄(GARBAGE 칸 포함)인지. 지우기 전에 확인한다. */
    static boolean isReceivedRow(Board board, int row) {
        for (int col = 0; col < board.getColumns(); col++) {
            if (board.getCell(row, col) == Cell.GARBAGE) {
                return true;
            }
        }
        return false;
    }

    /** 열마다 가장 위 블록의 높이(바닥 = 0). */
    static int[] heights(Board board) {
        int[] heights = new int[board.getColumns()];
        for (int col = 0; col < board.getColumns(); col++) {
            for (int row = 0; row < board.getTotalRows(); row++) {
                if (!board.isEmpty(row, col)) {
                    heights[col] = board.getTotalRows() - row;
                    break;
                }
            }
        }
        return heights;
    }

    /** 위가 막힌 빈칸 수. */
    static int holes(Board board) {
        int holes = 0;
        for (int col = 0; col < board.getColumns(); col++) {
            boolean covered = false;
            for (int row = 0; row < board.getTotalRows(); row++) {
                if (!board.isEmpty(row, col)) {
                    covered = true;
                } else if (covered) {
                    holes++;
                }
            }
        }
        return holes;
    }

    private static boolean reachesBuffer(Board board) {
        for (int row = 0; row < board.getBufferRows(); row++) {
            for (int col = 0; col < board.getColumns(); col++) {
                if (!board.isEmpty(row, col)) {
                    return true;
                }
            }
        }
        return false;
    }
}
