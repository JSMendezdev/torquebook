package com.torquebook.web;

import com.torquebook.calc.CalcException;
import com.torquebook.calc.CalcHistoryService;
import com.torquebook.calc.ForceUnit;
import com.torquebook.calc.LengthUnit;
import com.torquebook.calc.TorqueCalculators;
import com.torquebook.calc.TorqueResult;
import com.torquebook.calc.TorqueUnit;
import java.security.Principal;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/**
 * The workshop torque calculators: four small forms on one page. Every logged-in user may use
 * them. Each result is saved in that person's calculator history.
 *
 * All four forms work the same way, so they share one method (run). "f" is the map of what was
 * typed: it goes back to the page so the fields keep their values, after a result and after an
 * error alike.
 */
@Controller
public class TorqueCalculatorController {

    /** The only form fields that are ever read or echoed back (never the CSRF token, never extras). */
    private static final List<String> FIELDS = List.of(
            "convertValue", "convertUnit",
            "extTorque", "extUnit", "extWrench", "extExtension", "extLengthUnit",
            "mulTorque", "mulUnit", "mulRatio", "mulEfficiency",
            "levForce", "levForceUnit", "levLength", "levLengthUnit");

    private final CalcHistoryService history;
    private final CurrentUser currentUser;

    public TorqueCalculatorController(CalcHistoryService history, CurrentUser currentUser) {
        this.history = history;
        this.currentUser = currentUser;
    }

    @PreAuthorize("isAuthenticated()")
    @GetMapping("/calculator/torque")
    String page(Model model) {
        if (!model.containsAttribute("f")) {   // after a redirect, "f" is already there (flash)
            model.addAttribute("f", new HashMap<String, String>());
        }
        model.addAttribute("torqueUnits", TorqueUnit.values());
        model.addAttribute("lengthUnits", LengthUnit.values());
        model.addAttribute("forceUnits", ForceUnit.values());
        model.addAttribute("notice", TorqueCalculators.NOTICE);
        return "calculator-torque";
    }

    @PreAuthorize("isAuthenticated()")
    @PostMapping("/calculator/torque/convert")
    String convert(@RequestParam Map<String, String> form, Principal principal, Model model, RedirectAttributes flash) {
        return run("convert", form, principal, model, flash,
                f -> TorqueCalculators.convert(f.get("convertValue"), f.get("convertUnit")));
    }

    @PreAuthorize("isAuthenticated()")
    @PostMapping("/calculator/torque/extension")
    String extension(@RequestParam Map<String, String> form, Principal principal, Model model, RedirectAttributes flash) {
        return run("extension", form, principal, model, flash,
                f -> TorqueCalculators.extension(f.get("extTorque"), f.get("extUnit"), f.get("extWrench"),
                        f.get("extExtension"), f.get("extLengthUnit")));
    }

    @PreAuthorize("isAuthenticated()")
    @PostMapping("/calculator/torque/multiplier")
    String multiplier(@RequestParam Map<String, String> form, Principal principal, Model model, RedirectAttributes flash) {
        return run("multiplier", form, principal, model, flash,
                f -> TorqueCalculators.multiplier(f.get("mulTorque"), f.get("mulUnit"), f.get("mulRatio"),
                        f.get("mulEfficiency")));
    }

    @PreAuthorize("isAuthenticated()")
    @PostMapping("/calculator/torque/lever")
    String lever(@RequestParam Map<String, String> form, Principal principal, Model model, RedirectAttributes flash) {
        return run("lever", form, principal, model, flash,
                f -> TorqueCalculators.lever(f.get("levForce"), f.get("levForceUnit"), f.get("levLength"),
                        f.get("levLengthUnit")));
    }

    /**
     * Calculate; if that worked, save the line and redirect (so Reload does not save it twice);
     * if not, show the message in that calculator's section and save nothing.
     * "calculation" is the one line that differs between the four forms, passed in as a function.
     */
    private String run(String section, Map<String, String> form, Principal principal, Model model,
                       RedirectAttributes flash, Function<Map<String, String>, TorqueResult> calculation) {
        Map<String, String> typed = new HashMap<>();
        for (String field : FIELDS) {
            if (form.containsKey(field)) {
                typed.put(field, form.get(field));
            }
        }
        try {
            TorqueResult result = calculation.apply(typed);
            history.saveTorque(currentUser.require(principal), result);
            flash.addFlashAttribute("f", typed);
            flash.addFlashAttribute("result", result);
            return "redirect:/calculator/torque#" + section;
        } catch (CalcException e) {
            model.addAttribute("f", typed);
            model.addAttribute("error", e.getMessage());
            model.addAttribute("errorSection", section);
            return page(model);
        }
    }
}
