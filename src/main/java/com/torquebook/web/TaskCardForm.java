package com.torquebook.web;

import com.torquebook.domain.Frequency;
import com.torquebook.domain.TaskCard;
import com.torquebook.domain.TaskCardStep;
import com.torquebook.org.InvalidNameException;
import com.torquebook.tasks.TaskCardInput;
import java.util.Arrays;
import java.util.List;

/**
 * What the task card form shows and sends back: raw text, exactly as typed. The steps are one
 * text box with one step per line (the app has no JavaScript to add and remove boxes).
 */
public record TaskCardForm(String cardCode, String title, String appliesTo, String frequency,
                           String estimatedMinutes, String tools, String materials, String safety,
                           String stepsText) {

    public static TaskCardForm blank() {
        return new TaskCardForm("", "", "", "MONTHLY", "30", "", "", "", "");
    }

    public static TaskCardForm of(TaskCard c) {
        return new TaskCardForm(c.getCardCode(), c.getTitle(), text(c.getAppliesTo()), c.getFrequency().name(),
                String.valueOf(c.getEstimatedMinutes()), text(c.getTools()), text(c.getMaterials()), text(c.getSafety()),
                String.join("\n", c.getSteps().stream().map(TaskCardStep::getInstruction).toList()));
    }

    /** Turns the typed text into values. The text rules themselves are applied by TaskCardService. */
    public TaskCardInput toInput() {
        Frequency f;
        try {
            f = Frequency.valueOf(frequency == null ? "" : frequency.strip());
        } catch (IllegalArgumentException e) {
            throw new InvalidNameException("Choose a frequency from the list.");
        }
        int minutes;
        try {
            minutes = Integer.parseInt(estimatedMinutes == null ? "" : estimatedMinutes.strip());
        } catch (NumberFormatException e) {
            throw new InvalidNameException("Estimated time must be a whole number of minutes.");
        }
        // A browser sends line breaks as \r\n; split on either form. Blank lines are dropped by the service.
        List<String> steps = Arrays.asList((stepsText == null ? "" : stepsText).split("\\R"));
        return new TaskCardInput(cardCode, title, appliesTo, f, minutes, tools, materials, safety, steps);
    }

    private static String text(String s) {
        return s == null ? "" : s;
    }
}
