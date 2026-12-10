package com.torquebook;

import com.torquebook.accounts.AccountRuleException;
import com.torquebook.accounts.PasswordRules;
import com.torquebook.accounts.UserAccountService;
import com.torquebook.domain.AppUser;
import com.torquebook.domain.AppUserRepository;
import com.torquebook.domain.Business;
import com.torquebook.domain.BusinessRepository;
import com.torquebook.domain.Role;
import com.torquebook.org.InvalidNameException;
import com.torquebook.org.NameRules;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.core.annotation.Order;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Step 13: creates the business and its first Administrator on a real installation, where
 * there is no demo data and therefore nobody who could log in to create accounts.
 *
 * It runs once at startup (never with the "dev" demo profile) and does something only when
 * BOTH are true: the database has no accounts at all, and a username and password were given
 * through the environment (TORQUEBOOK_SETUP_ADMIN_USERNAME / TORQUEBOOK_SETUP_ADMIN_PASSWORD;
 * Spring reads those as the properties named below). The password is temporary: the
 * Administrator must replace it at first login, and only its BCrypt hash is stored.
 *
 * Why not a "create the first account" web page? Such a page would have to be open to
 * anybody who reaches the server before the owner does. Environment variables can only be set
 * by someone who already controls the computer the app runs on.
 *
 * Wrong settings stop the app at startup with a clear message instead of creating a weak or
 * half-made account. Once any account exists the settings are ignored.
 */
@Profile("!dev")
@Component
@Order(1)
public class FirstAdminSetup implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(FirstAdminSetup.class);

    private final BusinessRepository businesses;
    private final AppUserRepository users;
    private final PasswordEncoder encoder;
    private final String username;
    private final String password;
    private final String businessName;

    public FirstAdminSetup(BusinessRepository businesses, AppUserRepository users, PasswordEncoder encoder,
                           @Value("${torquebook.setup.admin-username:}") String username,
                           @Value("${torquebook.setup.admin-password:}") String password,
                           @Value("${torquebook.setup.business-name:}") String businessName) {
        this.businesses = businesses;
        this.users = users;
        this.encoder = encoder;
        this.username = username;
        this.password = password;
        this.businessName = businessName;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        boolean given = !username.isBlank() || !password.isBlank();
        if (users.count() > 0) {
            if (given) {
                log.info("First-administrator settings are ignored: the database already has accounts.");
            }
            return;
        }
        if (!given) {
            return; // NoDemoDataWarning explains what to set
        }
        String cleanName;
        String cleanBusiness;
        try {
            cleanName = UserAccountService.cleanUsername(username);
            PasswordRules.check(password, cleanName);
            cleanBusiness = NameRules.normalize(businessName.isBlank() ? "My Business" : businessName, "Business name");
        } catch (InvalidNameException | AccountRuleException e) {
            // The message never includes the password itself.
            throw new IllegalStateException("Cannot create the first Administrator: " + e.getMessage()
                    + " Fix TORQUEBOOK_SETUP_ADMIN_USERNAME / TORQUEBOOK_SETUP_ADMIN_PASSWORD"
                    + " / TORQUEBOOK_SETUP_BUSINESS_NAME and start again.", e);
        }
        Business business = businesses.save(new Business(cleanBusiness));
        AppUser admin = new AppUser(business, cleanName, encoder.encode(password), "Administrator", Role.ADMINISTRATOR);
        admin.changePassword(admin.getPasswordHash(), true); // temporary: must be changed at first login
        users.save(admin);
        log.warn("Created business '{}' and its first Administrator '{}'. The password is temporary and must be"
                + " changed at first login. You can now remove the TORQUEBOOK_SETUP_ADMIN_* settings.",
                cleanBusiness, cleanName);
    }
}
