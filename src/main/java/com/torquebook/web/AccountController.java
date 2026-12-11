package com.torquebook.web;

import jakarta.servlet.http.HttpSession;
import com.torquebook.security.SessionKeys;
import com.torquebook.accounts.AccountRuleException;
import com.torquebook.accounts.PasswordRules;
import com.torquebook.accounts.UserAccountService;
import com.torquebook.domain.AppUser;
import java.security.Principal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/** "Change password" for the logged-in user. The account always comes from the login, never from the form. */
@Controller
public class AccountController {

    private final UserAccountService accounts;
    private final CurrentUser currentUser;

    public AccountController(UserAccountService accounts, CurrentUser currentUser) {
        this.accounts = accounts;
        this.currentUser = currentUser;
    }

    @GetMapping("/account/password")
    String form(Principal principal, Model model) {
        return page(model, currentUser.require(principal), null);
    }

    @PostMapping("/account/password")
    String change(@RequestParam(defaultValue = "") String currentPassword,
                  @RequestParam(defaultValue = "") String newPassword,
                  @RequestParam(defaultValue = "") String confirmPassword,
                  Principal principal, Model model, RedirectAttributes flash, HttpSession session) {
        AppUser me = currentUser.require(principal);
        try {
            accounts.changeOwnPassword(me, currentPassword, newPassword, confirmPassword);
            // This browser stays logged in; every OTHER session of this account is ended at its
            // next request, because it still carries the old number (AccountStateInterceptor).
            session.setAttribute(SessionKeys.CREDENTIALS_VERSION, me.getCredentialsVersion());
            flash.addFlashAttribute("message", "Password changed.");
            return "redirect:/dashboard";
        } catch (AccountRuleException e) {
            return page(model, me, e.getMessage());
        }
    }

    private String page(Model model, AppUser me, String error) {
        model.addAttribute("mustChange", me.isMustChangePassword());
        model.addAttribute("minPassword", PasswordRules.MIN_LENGTH);
        if (error != null) {
            model.addAttribute("error", error);
        }
        return "account-password";
    }
}
