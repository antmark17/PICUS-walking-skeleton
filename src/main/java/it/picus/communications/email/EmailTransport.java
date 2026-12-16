package it.picus.communications.email;

/** Consegna di un messaggio di solo testo. Un errore si riprova, non annulla mai l'operazione di dominio. */
public interface EmailTransport {
    void send(String to, String subject, String body) throws Exception;
}
