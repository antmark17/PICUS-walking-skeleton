package it.picus.matching.api;

public enum RankingTier {
    LOCAL_OPT(1), LOCAL_PROGRAM_OPERATOR(2), OTHER_OPT(3), OTHER_PROGRAM_OPERATOR(4), PICUS_REMOTE(5);
    private final int priority;
    RankingTier(int priority) { this.priority = priority; }
    public int priority() { return priority; }
}
