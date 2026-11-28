package it.picus.requests.api;

import java.time.LocalDate;
import java.util.*;

/** Port di sola lettura per G1: autorizza Banco o operatore titolare tramite l'identita corrente.
 * Include incarichi PROGRAM_OPERATOR e PICUS_REMOTE dello stesso operatorId.
 * L'importazione, la conferma e il vincolo anti-doppione restano nel modulo reporting.
 */
public interface CompletedActivityLookup {
    List<CompletedActivityView> listForOperator(UUID operatorId, LocalDate fromInclusive, LocalDate toExclusive);
}
