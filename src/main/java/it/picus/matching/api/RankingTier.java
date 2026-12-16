package it.picus.matching.api;

public enum RankingTier {
    LOCAL_PROGRAM_OPERATOR(1), LOCAL_OPT(2), OTHER_PROGRAM_OPERATOR(3), OTHER_OPT(4), PICUS_REMOTE(5);
    private final int priority;
    RankingTier(int priority) { this.priority = priority; }
    public int priority() { return priority; }
}
