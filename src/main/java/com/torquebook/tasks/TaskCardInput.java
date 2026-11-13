package com.torquebook.tasks;

import com.torquebook.domain.Frequency;
import java.util.List;

/** The raw content of one task card, before any rule is applied. */
public record TaskCardInput(String cardCode, String title, String appliesTo, Frequency frequency,
                            int estimatedMinutes, String tools, String materials, String safety,
                            List<String> steps) {
}
