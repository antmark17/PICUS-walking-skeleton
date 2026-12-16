package it.picus.web;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

@ControllerAdvice
public class PicusUiAdvice {
    private final PicusUi presentation = new PicusUi();
    private final boolean testMailbox;

    public PicusUiAdvice(@Value("${picus.mail.mode:disabled}") String mailMode) {
        this.testMailbox = "file".equalsIgnoreCase(mailMode);
    }

    /** La voce «Posta di prova» esiste solo quando le email restano sul computer. */
    @ModelAttribute("testMailbox")
    public boolean testMailbox() {
        return testMailbox;
    }

    @ModelAttribute("picusUi")
    public PicusUi presentation() {
        return presentation;
    }
}
