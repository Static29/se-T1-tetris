package tetris.ai;

/**
 * 컴퓨터 상대의 난이도. 키를 누르는 간격과 판단 방식이 함께 달라진다.
 * 간격은 Req3 도전 과제의 "0.5~1초 간격" 범위 안에서 정한다.
 *
 * <ul>
 *   <li>쉬움: 1초 간격. 지금 블록만 보고 줄을 바로 지운다. Hold를 쓰지 않고, 가끔 최선이 아닌 자리에 놓는다.</li>
 *   <li>보통: 0.75초 간격. Hold까지 비교하고, 2줄 이상 한 번에 지워 공격하는 자리를 노린다.</li>
 *   <li>어려움: 0.5초 간격. 보통 + Next 블록까지 놓아 보고 두 수를 합쳐 판단한다.</li>
 * </ul>
 */
public enum AiDifficulty {
    EASY("쉬움", 1000, false, false, false, 0.25),
    NORMAL("보통", 750, true, true, false, 0),
    HARD("어려움", 500, true, true, true, 0);

    private final String label;
    private final long intervalMillis;
    private final boolean usesHold;
    private final boolean aimsForAttack;
    private final boolean looksAhead;
    private final double mistakeRate;

    AiDifficulty(String label, long intervalMillis, boolean usesHold, boolean aimsForAttack,
                 boolean looksAhead, double mistakeRate) {
        this.label = label;
        this.intervalMillis = intervalMillis;
        this.usesHold = usesHold;
        this.aimsForAttack = aimsForAttack;
        this.looksAhead = looksAhead;
        this.mistakeRate = mistakeRate;
    }

    /** 키 하나를 누른 뒤 다음 키까지 기다리는 시간(ms). */
    public long intervalMillis() { return intervalMillis; }

    /** Hold 블록(없으면 Next)과 비교해 더 좋으면 Hold를 누르는지. */
    boolean usesHold() { return usesHold; }

    /** 2줄 이상 한 번에 지우는 자리(공격)에 가산점을 주는지. */
    boolean aimsForAttack() { return aimsForAttack; }

    /** Next 블록까지 놓아 보고 판단하는지. */
    boolean looksAhead() { return looksAhead; }

    /** 블록마다 최선이 아닌 자리(2·3번째로 좋은 자리)를 고를 확률. */
    double mistakeRate() { return mistakeRate; }

    public String getLabel() { return label; }

    @Override
    public String toString() { return label; }
}
