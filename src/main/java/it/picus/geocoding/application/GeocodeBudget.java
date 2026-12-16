package it.picus.geocoding.application;

import java.time.LocalDate;

/** Daily count of provider calls. Persistent, so that restarting PICUS cannot reset the day's spending. */
public interface GeocodeBudget {
    /** Atomically reserves one call for {@code day}; false when {@code limit} calls were already used that day. */
    boolean tryConsume(LocalDate day, int limit);

    int used(LocalDate day);

    /** Process-local budget (tests, or when no store is wired). */
    final class InMemory implements GeocodeBudget {
        private LocalDate day;
        private int used;

        @Override
        public synchronized boolean tryConsume(LocalDate d, int limit) {
            if (!d.equals(day)) { day = d; used = 0; }
            if (used >= limit) return false;
            used++;
            return true;
        }

        @Override
        public synchronized int used(LocalDate d) { return d.equals(day) ? used : 0; }
    }
}
