package it.picus.web;

import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

@ControllerAdvice
public class PicusUiAdvice {
    private final PicusUi presentation = new PicusUi();

    @ModelAttribute("picusUi")
    public PicusUi presentation() {
        return presentation;
    }
}
