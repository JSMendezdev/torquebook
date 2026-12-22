package com.torquebook.web;

import com.torquebook.calc.AngleMode;
import com.torquebook.calc.CalcException;
import com.torquebook.calc.Calculator;
import com.torquebook.calc.Expression;
import com.torquebook.calc.GraphPlot;
import com.torquebook.calc.GraphPlotter;
import com.torquebook.calc.GraphRange;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

/**
 * The graph page: a function of x drawn as a picture. Every logged-in user may use it.
 *
 * Only a GET route: drawing a graph changes nothing and saves nothing, so everything travels in
 * the address (?fn=x^2&from=-10&to=10). That also makes zooming simple: "Zoom in" is an
 * ordinary link to the same page with a narrower range, and the server samples the function
 * again for that range.
 */
@Controller
public class GraphController {

    static final String SYNTAX_ERROR = "Syntax Error (see help for info on syntax)";

    @PreAuthorize("isAuthenticated()")
    @GetMapping("/calculator/graph")
    String graph(@RequestParam(defaultValue = "") String fn,
                 @RequestParam(defaultValue = "") String mode,
                 @RequestParam(defaultValue = "") String from,
                 @RequestParam(defaultValue = "") String to,
                 Model model) {
        AngleMode angleMode = "DEGREES".equals(mode) ? AngleMode.DEGREES : AngleMode.RADIANS;
        String function = Calculator.clean(fn);
        model.addAttribute("fn", function);
        model.addAttribute("mode", angleMode.name());
        model.addAttribute("from", from);
        model.addAttribute("to", to);
        model.addAttribute("maxLength", Calculator.MAX_LENGTH);
        if (function.isEmpty()) {
            return "calculator-graph";   // first visit: just the form
        }

        Expression expression;
        try {
            expression = Calculator.parse(function, true);   // true: x is the variable
        } catch (CalcException e) {
            model.addAttribute("error", SYNTAX_ERROR + ": " + e.getMessage());
            return "calculator-graph";
        }
        try {
            GraphRange range = GraphRange.of(from, to);
            GraphPlot plot = GraphPlotter.plot(expression, angleMode, range.min().doubleValue(), range.max().doubleValue());
            model.addAttribute("plot", plot);
            model.addAttribute("range", range);
            model.addAttribute("from", range.minText());
            model.addAttribute("to", range.maxText());
        } catch (CalcException e) {
            model.addAttribute("error", e.getMessage());
        }
        return "calculator-graph";
    }
}
