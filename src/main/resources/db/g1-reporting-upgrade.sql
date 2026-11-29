-- PICUS - Gruppo 1 - Iterazione 02
-- Consente attivita' PICUS incomplete nelle bozze.
-- Mantiene invariati i dati e le revisioni definitive.
-- Eseguito prima dell'inizializzazione Hibernate.

ALTER TABLE IF EXISTS report_activities
    ALTER COLUMN end_time DROP NOT NULL;