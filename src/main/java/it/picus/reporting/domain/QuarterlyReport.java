
package it.picus.reporting.domain;

import it.picus.reporting.api.CorrectionReason;
import it.picus.reporting.api.ReportNote;
import it.picus.reporting.api.ReportStatus;

import java.time.Instant;
import java.time.LocalDate;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

public final class QuarterlyReport {

        private final UUID id;

        private final UUID operatorId;

        private final ReportingPeriod period;

        private final ReportStatus status;

        private final List<ReportActivity> activities;

        private final BeneficiaryStatistics statistics;

        private final boolean accuracyConfirmed;

        private final ReportNote note;

        private final List<ReportRevision> revisions;

        private final List<ReportReview> reviews;

        private final Instant createdAt;

        private final Instant updatedAt;

        private QuarterlyReport(

                        UUID id,
                        UUID operatorId,
                        ReportingPeriod period,
                        ReportStatus status,
                        List<ReportActivity> activities,
                        BeneficiaryStatistics statistics,
                        boolean accuracyConfirmed,
                        ReportNote note,
                        List<ReportRevision> revisions,
                        List<ReportReview> reviews,
                        Instant createdAt,
                        Instant updatedAt

        ) {

                this.id = Objects.requireNonNull(id, "id");

                this.operatorId = Objects.requireNonNull(
                                operatorId, "operatorId");

                this.period = Objects.requireNonNull(
                                period, "period");

                this.status = Objects.requireNonNull(
                                status, "status");

                this.activities = List.copyOf(activities);

                this.statistics = Objects.requireNonNull(
                                statistics, "statistics");

                this.accuracyConfirmed = accuracyConfirmed;

                this.note = note;

                this.revisions = List.copyOf(revisions);

                this.reviews = List.copyOf(reviews);

                this.createdAt = Objects.requireNonNull(
                                createdAt, "createdAt");

                this.updatedAt = Objects.requireNonNull(
                                updatedAt, "updatedAt");

                if (updatedAt.isBefore(createdAt)) {

                        throw new IllegalArgumentException(
                                        "Data di aggiornamento non valida");
                }
        }

        public static QuarterlyReport restore(
                        UUID id,
                        UUID operatorId,
                        ReportingPeriod period,
                        ReportStatus status,
                        List<ReportActivity> activities,
                        BeneficiaryStatistics statistics,
                        boolean accuracyConfirmed,
                        ReportNote note,
                        List<ReportRevision> revisions,
                        List<ReportReview> reviews,
                        Instant createdAt,
                        Instant updatedAt) {

                return new QuarterlyReport(
                                id,
                                operatorId,
                                period,
                                status,
                                activities,
                                statistics,
                                accuracyConfirmed,
                                note,
                                revisions,
                                reviews,
                                createdAt,
                                updatedAt);
        }

        // Creazione della scheda

        public static QuarterlyReport createDraft(

                        UUID id,
                        UUID operatorId,
                        ReportingPeriod period,
                        Instant now

        ) {

                return new QuarterlyReport(

                                id,
                                operatorId,
                                period,
                                ReportStatus.BOZZA,
                                List.of(),
                                BeneficiaryStatistics.empty(),
                                false,
                                null,
                                List.of(),
                                List.of(),
                                now,
                                now

                );
        }

        // Metodo compatibile con i test precedenti

        public QuarterlyReport saveDraft(

                        List<ReportActivity> newActivities,
                        BeneficiaryStatistics newStatistics,
                        LocalDate today,
                        Instant now

        ) {

                return saveDraft(
                                newActivities,
                                newStatistics,
                                note,
                                today,
                                now);
        }

        // Salvataggio con eventuale nota

        public QuarterlyReport saveDraft(

                        List<ReportActivity> newActivities,
                        BeneficiaryStatistics newStatistics,
                        ReportNote newNote,
                        LocalDate today,
                        Instant now

        ) {

                ensureEditable();

                ensureTimestamp(now);

                Objects.requireNonNull(
                                newStatistics,
                                "newStatistics");

                Objects.requireNonNull(today, "today");

                List<ReportActivity> validatedActivities = List.copyOf(newActivities);

                Set<UUID> activityIds = new HashSet<>();

                Set<UUID> appointmentIds = new HashSet<>();

                for (ReportActivity activity : validatedActivities) {

                        if (!id.equals(activity.reportId())) {

                                throw new IllegalArgumentException(
                                                "L'attivita' appartiene a un'altra scheda");
                        }

                        activity.validateFor(period, today);

                        if (!activityIds.add(activity.id())) {

                                throw new IllegalArgumentException(
                                                "Attivita' duplicata nella scheda");
                        }

                        if (activity.appointmentId() != null
                                        && !appointmentIds.add(
                                                        activity.appointmentId())) {

                                throw new IllegalArgumentException(
                                                "Appuntamento gia' importato nella scheda");
                        }
                }

                return evolve(

                                status,
                                validatedActivities,
                                newStatistics,
                                false,
                                newNote,
                                revisions,
                                reviews,
                                now

                );
        }

        // Invio o reinvio della scheda

        public QuarterlyReport submit(

                        boolean confirmed,

                        Instant now

        ) {

                ensureEditable();

                ensureTimestamp(now);

                if (!confirmed) {

                        throw new IllegalArgumentException(
                                        "Confermare l'accuratezza dei dati prima dell'invio");
                }

                // Tutte le attivita' devono essere complete
                // prima di creare una revisione definitiva.

                for (ReportActivity activity : activities) {

                        activity.validateForSubmission();
                }

                ReportRevision revision = new ReportRevision(

                                id,
                                revisions.size() + 1,
                                operatorId,
                                now,
                                activities,
                                statistics,
                                true,
                                note);

                List<ReportRevision> updatedRevisions = new ArrayList<>(revisions);

                updatedRevisions.add(revision);

                return evolve(

                                ReportStatus.INVIATA,
                                activities,
                                statistics,
                                true,
                                note,
                                updatedRevisions,
                                reviews,
                                now);
        }
        // Presa in carico da parte del Banco

        public QuarterlyReport startReview(Instant now) {

                requireStatus(ReportStatus.INVIATA);

                ensureTimestamp(now);

                return evolve(

                                ReportStatus.IN_VERIFICA,
                                activities,
                                statistics,
                                accuracyConfirmed,
                                note,
                                revisions,
                                reviews,
                                now

                );
        }

        // Richiesta di correzione

        public QuarterlyReport returnForCorrection(

                        String reviewerUsername,
                        CorrectionReason reason,
                        Instant now

        ) {

                requireStatus(ReportStatus.IN_VERIFICA);

                ensureTimestamp(now);

                if (reason == null) {

                        throw new IllegalArgumentException(
                                        "La motivazione della correzione e' obbligatoria");
                }

                ReportReview review = new ReportReview(

                                id,
                                latestSubmittedRevision()
                                                .orElseThrow()
                                                .revisionNumber(),
                                reviewerUsername,
                                now,
                                ReportStatus.DA_CORREGGERE,
                                reason

                );

                List<ReportReview> updatedReviews = new ArrayList<>(reviews);

                updatedReviews.add(review);

                return evolve(

                                ReportStatus.DA_CORREGGERE,
                                activities,
                                statistics,
                                false,
                                note,
                                revisions,
                                updatedReviews,
                                now

                );
        }

        // Verifica definitiva

        public QuarterlyReport verify(

                        String reviewerUsername,
                        Instant now

        ) {

                requireStatus(ReportStatus.IN_VERIFICA);

                ensureTimestamp(now);

                ReportReview review = new ReportReview(

                                id,
                                latestSubmittedRevision()
                                                .orElseThrow()
                                                .revisionNumber(),
                                reviewerUsername,
                                now,
                                ReportStatus.VERIFICATA,
                                null

                );

                List<ReportReview> updatedReviews = new ArrayList<>(reviews);

                updatedReviews.add(review);

                return evolve(

                                ReportStatus.VERIFICATA,
                                activities,
                                statistics,
                                true,
                                note,
                                revisions,
                                updatedReviews,
                                now

                );
        }

        // Creazione di una nuova istanza immutabile

        private QuarterlyReport evolve(

                        ReportStatus newStatus,
                        List<ReportActivity> newActivities,
                        BeneficiaryStatistics newStatistics,
                        boolean newAccuracyConfirmed,
                        ReportNote newNote,
                        List<ReportRevision> newRevisions,
                        List<ReportReview> newReviews,
                        Instant now

        ) {

                return new QuarterlyReport(

                                id,
                                operatorId,
                                period,
                                newStatus,
                                newActivities,
                                newStatistics,
                                newAccuracyConfirmed,
                                newNote,
                                newRevisions,
                                newReviews,
                                createdAt,
                                now

                );
        }

        // Controlli delle regole di dominio

        private void ensureEditable() {

                if (status != ReportStatus.BOZZA
                                && status != ReportStatus.DA_CORREGGERE) {

                        throw new IllegalStateException(
                                        "La scheda non e' modificabile nello stato "
                                                        + status);
                }
        }

        private void requireStatus(
                        ReportStatus expectedStatus) {

                if (status != expectedStatus) {

                        throw new IllegalStateException(
                                        "Operazione non consentita nello stato "
                                                        + status
                                                        + ". Stato richiesto: "
                                                        + expectedStatus);
                }
        }

        private void ensureTimestamp(Instant now) {

                Objects.requireNonNull(now, "now");

                if (now.isBefore(updatedAt)) {

                        throw new IllegalArgumentException(
                                        "Data di aggiornamento precedente all'ultima modifica");
                }
        }

        // Ultima revisione trasmessa al Banco

        public Optional<ReportRevision> latestSubmittedRevision() {

                if (revisions.isEmpty()) {

                        return Optional.empty();
                }

                return Optional.of(
                                revisions.getLast());
        }

        // Accesso ai dati della scheda

        public UUID id() {
                return id;
        }

        public UUID operatorId() {
                return operatorId;
        }

        public ReportingPeriod period() {
                return period;
        }

        public ReportStatus status() {
                return status;
        }

        public List<ReportActivity> activities() {
                return activities;
        }

        public BeneficiaryStatistics statistics() {
                return statistics;
        }

        public boolean accuracyConfirmed() {
                return accuracyConfirmed;
        }

        public ReportNote note() {
                return note;
        }

        public List<ReportRevision> revisions() {
                return revisions;
        }

        public List<ReportReview> reviews() {
                return reviews;
        }

        public Instant createdAt() {
                return createdAt;
        }

        public Instant updatedAt() {
                return updatedAt;
        }
}
