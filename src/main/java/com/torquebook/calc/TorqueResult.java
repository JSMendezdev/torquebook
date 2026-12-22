package com.torquebook.calc;

import java.io.Serializable;
import java.util.List;

/**
 * The outcome of one workshop calculation, as text ready to show.
 *
 * @param section           which calculator made it: convert, extension, multiplier or lever
 * @param formula           the general formula, e.g. "setting = desired torque × L ÷ (L + E)"
 * @param working           the formula with the numbers filled in, one line per result
 * @param answer            the result to act on, e.g. "85.7 N·m"
 * @param historyExpression the line saved in the history ...
 * @param historyResult     ... and its result
 */
public record TorqueResult(String section, String formula, List<String> working, String answer,
                           String historyExpression, String historyResult) implements Serializable {
}
