package com.torquebook.web;

import com.torquebook.calc.AngleMode;
import com.torquebook.calc.CalcException;
import com.torquebook.calc.CalcHistoryService;
import com.torquebook.calc.Calculator;
import com.torquebook.domain.AppUser;
import com.torquebook.domain.CalcEntry;
import java.security.Principal;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/**
 * The expression calculator page. Every logged-in user may use it, and each sees only their
 * own history: the person always comes from the login (Principal), never from the request.
 *
 * The terminal version remembered "rad" or "deg" in a variable. A web server keeps no such
 * variable between requests, so the mode travels with each request instead: it is a radio
 * button in the form and a ?mode= value in the address.
 */
@Controller
public class CalculatorController {

    private final CalcHistoryService calculator;
    private final CurrentUser currentUser;

    public CalculatorController(CalcHistoryService calculator, CurrentUser currentUser) {
        this.calculator = calculator;
        this.currentUser = currentUser;
    }

    @PreAuthorize("isAuthenticated()")
    @GetMapping("/calculator")
    String page(@RequestParam(defaultValue = "") String mode,
                @RequestParam(defaultValue = "0") int page,
                Principal principal, Model model) {
        return show(model, currentUser.require(principal), modeOf(mode), page);
    }

    /**
     * A good answer is saved and the browser is sent back to the page with a GET (so pressing
     * Reload does not calculate and save it a second time). An error is shown at once, with
     * the text still in the box to correct, and nothing is saved.
     */
    @PreAuthorize("isAuthenticated()")
    @PostMapping("/calculator")
    String calculate(@RequestParam(defaultValue = "") String expression,
                     @RequestParam(defaultValue = "") String mode,
                     Principal principal, Model model, RedirectAttributes flash) {
        AppUser me = currentUser.require(principal);
        AngleMode angleMode = modeOf(mode);
        try {
            CalcEntry entry = calculator.calculate(me, expression, angleMode);
            // Plain text is carried to the next page, not the database object itself.
            flash.addFlashAttribute("answerExpression", entry.getExpression());
            flash.addFlashAttribute("answerResult", entry.getResult());
            return "redirect:/calculator?mode=" + angleMode.name();
        } catch (CalcException e) {
            model.addAttribute("error", e.getMessage());
            model.addAttribute("expression", expression);
            return show(model, me, angleMode, 0);
        }
    }

    @PreAuthorize("isAuthenticated()")
    @PostMapping("/calculator/clear")
    String clear(@RequestParam(defaultValue = "") String mode, Principal principal, RedirectAttributes flash) {
        calculator.clear(currentUser.require(principal));
        flash.addFlashAttribute("message", "History cleared.");
        return "redirect:/calculator?mode=" + modeOf(mode).name();
    }

    private String show(Model model, AppUser me, AngleMode mode, int page) {
        model.addAttribute("mode", mode.name());
        model.addAttribute("history", calculator.history(me, page));
        model.addAttribute("maxLength", Calculator.MAX_LENGTH);
        return "calculator";
    }

    /** Anything that is not exactly DEGREES means radians, so a made-up value cannot cause an error. */
    private static AngleMode modeOf(String mode) {
        return "DEGREES".equals(mode) ? AngleMode.DEGREES : AngleMode.RADIANS;
    }
}
